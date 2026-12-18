# WMS smoke test (Windows PowerShell 5.1 compatible; ASCII only).
# Prerequisite: Seata TC (8091), WMS app (8081), MySQL and Redis are running; wms databases initialized.
$ErrorActionPreference = 'Stop'
$script:Failed = 0

function Invoke-Json {
    param([string]$Method, [string]$Path, $Body = $null, [hashtable]$Headers = @{})
    $params = @{ Uri = $script:Base + $Path; Method = $Method; UseBasicParsing = $true }
    if ($null -ne $Body) {
        $params.ContentType = 'application/json; charset=utf-8'
        $params.Body = [Text.Encoding]::UTF8.GetBytes(($Body | ConvertTo-Json -Depth 10))
    }
    if ($Headers.Count -gt 0) { $params.Headers = $Headers }
    $r = Invoke-WebRequest @params
    $text = [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
    return ($text | ConvertFrom-Json)
}

function Invoke-Soap {
    param([string]$Path, [string]$Xml)
    $r = Invoke-WebRequest -Uri ($script:Base + $Path) -Method Post -UseBasicParsing `
        -ContentType 'text/xml; charset=utf-8' -Body ([Text.Encoding]::UTF8.GetBytes($Xml))
    return [Text.Encoding]::UTF8.GetString($r.RawContentStream.ToArray())
}

function Check {
    param([string]$Name, [bool]$Ok, [string]$Detail = '')
    if ($Ok) {
        Write-Host ("[PASS] {0} {1}" -f $Name, $Detail)
    } else {
        $script:Failed++
        Write-Host ("[FAIL] {0} {1}" -f $Name, $Detail)
    }
}

function Read-XmlValue {
    param([string]$Xml, [string]$Tag)
    $m = [regex]::Match($Xml, "<$Tag>(.*?)</$Tag>")
    if (-not $m.Success) { return '' }
    return [System.Net.WebUtility]::HtmlDecode($m.Groups[1].Value)
}

function Get-MaterialQuantity {
    param([long]$WarehouseId, [long]$MaterialId)
    $inv = Invoke-Json 'GET' ("/api/inventory?warehouseId={0}&materialId={1}&size=100" -f $WarehouseId, $MaterialId)
    $row = $inv.data.records | Where-Object { $_.warehouseId -eq $WarehouseId -and $_.materialId -eq $MaterialId -and $_.batchNo -eq 'DEFAULT' } | Select-Object -First 1
    if ($row) { return [int]$row.quantity }
    return 0
}

$script:Base = 'http://127.0.0.1:8081'
$h = @{ 'X-Operator' = 'smoke-test' }
$ts = [DateTimeOffset]::UtcNow.ToUnixTimeSeconds()

# 1. base data
$wh = Invoke-Json 'GET' '/api/warehouses'
Check 'warehouses' ($wh.code -eq 200 -and $wh.data.total -ge 2) ("total={0}" -f $wh.data.total)
$mats = Invoke-Json 'GET' '/api/materials'
Check 'materials' ($mats.code -eq 200 -and $mats.data.total -ge 3) ("total={0}" -f $mats.data.total)
$locs = Invoke-Json 'GET' '/api/locations?warehouseId=1'
Check 'locations' ($locs.code -eq 200 -and $locs.data.total -ge 1) ("total={0}" -f $locs.data.total)

# 2. inbound audit + idempotency
$before = Get-MaterialQuantity 1 1
$inBody = @{ warehouseId = 1; remark = "smoke-$ts"; items = @(@{ materialId = 1; locationId = 1; quantity = 100; batchNo = 'DEFAULT' }) }
$inCreate = Invoke-Json 'POST' '/api/inbound-orders' $inBody $h
$inId = $inCreate.data.id
$inNo = $inCreate.data.orderNo
Check 'create inbound order' ($inCreate.code -eq 200 -and $inId -gt 0) ("id={0} orderNo={1}" -f $inId, $inNo)
$inAudit = Invoke-Json 'POST' ("/api/inbound-orders/{0}/audit" -f $inId) $null $h
Check 'audit inbound order' ($inAudit.code -eq 200 -and $inAudit.data.status -eq 1) ("code={0}" -f $inAudit.code)
$after = Get-MaterialQuantity 1 1
Check 'inbound increases inventory by 100' ($after -eq $before + 100) ("before={0} after={1}" -f $before, $after)
$dup = Invoke-Json 'POST' ("/api/inbound-orders/{0}/audit" -f $inId) $null $h
Check 'duplicate audit blocked' ($dup.code -eq 409) ("code={0}" -f $dup.code)
$afterDup = Get-MaterialQuantity 1 1
Check 'duplicate audit does not change inventory' ($afterDup -eq $after) ("after={0}" -f $afterDup)

# 3. outbound success
$outBody = @{ warehouseId = 1; receiver = 'smoke-test'; remark = "smoke-$ts"; items = @(@{ materialId = 3; locationId = 2; quantity = 5; batchNo = 'DEFAULT' }) }
$outCreate = Invoke-Json 'POST' '/api/outbound-orders' $outBody $h
$outId = $outCreate.data.id
$outNo = $outCreate.data.orderNo
$outAudit = Invoke-Json 'POST' ("/api/outbound-orders/{0}/audit" -f $outId) $null $h
Check 'audit outbound order' ($outAudit.code -eq 200 -and $outAudit.data.status -eq 1) ("code={0}" -f $outAudit.code)
$txnOut = Invoke-Json 'GET' ("/api/inventory/transactions?bizNo={0}" -f $outNo)
Check 'outbound creates one txn' ($txnOut.code -eq 200 -and $txnOut.data.total -eq 1) ("total={0}" -f $txnOut.data.total)

# 4. Seata rollback: first item is OK, second item has insufficient stock
$qtyBefore = Get-MaterialQuantity 1 1
$rollbackBody = @{ warehouseId = 1; receiver = 'smoke-test'; remark = 'seata-rollback'; items = @(
    @{ materialId = 1; locationId = 1; quantity = 10; batchNo = 'DEFAULT' },
    @{ materialId = 2; locationId = 1; quantity = 1000; batchNo = 'DEFAULT' }
) }
$rbCreate = Invoke-Json 'POST' '/api/outbound-orders' $rollbackBody $h
$rbId = $rbCreate.data.id
$rbNo = $rbCreate.data.orderNo
$rbAudit = Invoke-Json 'POST' ("/api/outbound-orders/{0}/audit" -f $rbId) $null $h
Check 'outbound fails on insufficient stock' ($rbAudit.code -eq 400) ("code={0}" -f $rbAudit.code)
$rbDetail = Invoke-Json 'GET' ("/api/outbound-orders/{0}" -f $rbId)
Check 'Seata rollback keeps order draft' ($rbDetail.data.order.status -eq 0) ("status={0}" -f $rbDetail.data.order.status)
$qtyAfter = Get-MaterialQuantity 1 1
Check 'Seata rollback restores inventory' ($qtyAfter -eq $qtyBefore) ("before={0} after={1}" -f $qtyBefore, $qtyAfter)
$rbTxn = Invoke-Json 'GET' ("/api/inventory/transactions?bizNo={0}" -f $rbNo)
Check 'failed order has no inventory txn' ($rbTxn.code -eq 200 -and $rbTxn.data.total -eq 0) ("total={0}" -f $rbTxn.data.total)
$rbRetry = Invoke-Json 'POST' ("/api/outbound-orders/{0}/audit" -f $rbId) $null $h
Check 'failed audit is retryable (idempotency key released)' ($rbRetry.code -eq 400) ("code={0}" -f $rbRetry.code)

# 5. cancel a draft
$cCreate = Invoke-Json 'POST' '/api/inbound-orders' @{ warehouseId = 1; remark = "cancel-$ts"; items = @(@{ materialId = 1; locationId = 1; quantity = 1; batchNo = 'DEFAULT' }) } $h
$cId = $cCreate.data.id
$cCancel = Invoke-Json 'POST' ("/api/inbound-orders/{0}/cancel" -f $cId) $null $h
Check 'cancel draft inbound order' ($cCancel.code -eq 200) ("code={0}" -f $cCancel.code)
$cDetail = Invoke-Json 'GET' ("/api/inbound-orders/{0}" -f $cId)
Check 'cancel sets status to 2' ($cDetail.data.order.status -eq 2) ("status={0}" -f $cDetail.data.order.status)

# 6. SOAP
$wsdl = Invoke-WebRequest ($script:Base + '/ws/material?wsdl') -UseBasicParsing
Check 'material WSDL' ($wsdl.StatusCode -eq 200)
$materialCode = "M99-$ts"
$envelope = @"
<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:wms="http://wms.example.com/ws">
  <soapenv:Header/>
  <soapenv:Body><wms:syncMaterial><code>$materialCode</code><name>SoapTest</name><spec>spec</spec><unit>pcs</unit></wms:syncMaterial></soapenv:Body>
</soapenv:Envelope>
"@
$soapMsg = Invoke-Soap '/ws/material' $envelope
$s = Read-XmlValue $soapMsg 'return'
Check 'SOAP syncMaterial' ($s -eq ("OK:" + $materialCode)) ("return={0}" -f $s)
$envelope2 = @"
<?xml version="1.0" encoding="UTF-8"?>
<soapenv:Envelope xmlns:soapenv="http://schemas.xmlsoap.org/soap/envelope/" xmlns:wms="http://wms.example.com/ws">
  <soapenv:Header/>
  <soapenv:Body><wms:listMaterials/></soapenv:Body>
</soapenv:Envelope>
"@
$soapMsg2 = Invoke-Soap '/ws/material' $envelope2
$list = Read-XmlValue $soapMsg2 'return'
Check 'SOAP listMaterials contains synced material' ($list -match [regex]::Escape($materialCode)) ("length={0}" -f $list.Length)

# 7. inventory endpoints
$invPage = Invoke-Json 'GET' '/api/inventory?size=100'
Check 'inventory page' ($invPage.code -eq 200 -and $invPage.data.total -ge 3) ("total={0}" -f $invPage.data.total)
$txnPage = Invoke-Json 'GET' '/api/inventory/transactions?size=100'
Check 'inventory txn page' ($txnPage.code -eq 200 -and $txnPage.data.total -ge 2) ("total={0}" -f $txnPage.data.total)
$alerts = Invoke-Json 'GET' '/api/inventory/alerts'
Check 'inventory alerts' ($alerts.code -eq 200) ("count={0}" -f $alerts.data.Count)

if ($script:Failed -gt 0) {
    Write-Host ("SMOKE TEST FAILED: {0} failure(s)" -f $script:Failed)
    exit 1
}
Write-Host 'SMOKE TEST PASSED'
exit 0
