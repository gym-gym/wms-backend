package com.example.wms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.wms.entity.Inventory;
import com.example.wms.entity.InventoryTxn;
import com.example.wms.entity.Material;
import com.example.wms.mapper.doc.MaterialMapper;
import com.example.wms.mapper.inv.InventoryMapper;
import com.example.wms.mapper.inv.InventoryTxnMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class InventoryService {

    private final InventoryMapper inventoryMapper;
    private final InventoryTxnMapper txnMapper;
    private final MaterialMapper materialMapper;

    public IPage<Inventory> page(long page, long size, Long warehouseId, Long materialId) {
        LambdaQueryWrapper<Inventory> wrapper = new LambdaQueryWrapper<Inventory>()
                .eq(warehouseId != null, Inventory::getWarehouseId, warehouseId)
                .eq(materialId != null, Inventory::getMaterialId, materialId)
                .orderByAsc(Inventory::getId);
        return inventoryMapper.selectPage(new Page<>(page, size), wrapper);
    }

    public IPage<InventoryTxn> txnPage(long page, long size, Long materialId, String bizNo) {
        LambdaQueryWrapper<InventoryTxn> wrapper = new LambdaQueryWrapper<InventoryTxn>()
                .eq(materialId != null, InventoryTxn::getMaterialId, materialId)
                .like(bizNo != null && !bizNo.isBlank(), InventoryTxn::getBizNo, bizNo)
                .orderByDesc(InventoryTxn::getId);
        return txnMapper.selectPage(new Page<>(page, size), wrapper);
    }

    /**
     * 安全库存预警：库存数量 < 物料 safety_stock。
     * 库存与物料分库，故先批量取物料再在内存过滤（演示规模足够）。
     */
    public List<Map<String, Object>> alerts() {
        List<Inventory> inventories = inventoryMapper.selectList(null);
        if (inventories.isEmpty()) {
            return Collections.emptyList();
        }
        Set<Long> materialIds = inventories.stream().map(Inventory::getMaterialId).collect(Collectors.toSet());
        Map<Long, Material> materialMap = new HashMap<>();
        for (Material material : materialMapper.selectBatchIds(materialIds)) {
            materialMap.put(material.getId(), material);
        }
        List<Map<String, Object>> result = new ArrayList<>();
        for (Inventory inventory : inventories) {
            Material material = materialMap.get(inventory.getMaterialId());
            if (material == null) {
                continue;
            }
            int safetyStock = material.getSafetyStock() == null ? 0 : material.getSafetyStock();
            if (safetyStock > 0 && inventory.getQuantity() < safetyStock) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("materialId", material.getId());
                row.put("materialCode", material.getCode());
                row.put("materialName", material.getName());
                row.put("warehouseId", inventory.getWarehouseId());
                row.put("locationId", inventory.getLocationId());
                row.put("batchNo", inventory.getBatchNo());
                row.put("quantity", inventory.getQuantity());
                row.put("safetyStock", safetyStock);
                result.add(row);
            }
        }
        return result;
    }
}
