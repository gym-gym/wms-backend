package com.example.wms.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.wms.annotation.OperationLog;
import com.example.wms.common.Result;
import com.example.wms.dto.InboundOrderCreateDTO;
import com.example.wms.entity.InboundOrder;
import com.example.wms.service.InboundService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/inbound-orders")
@RequiredArgsConstructor
public class InboundController {

    private final InboundService inboundService;

    @PostMapping
    @OperationLog("新建入库单")
    public Result<Map<String, Object>> create(@Valid @RequestBody InboundOrderCreateDTO dto,
                                              @RequestHeader(value = "X-Operator", defaultValue = "system") String operator) {
        return Result.success(inboundService.create(dto, operator));
    }

    @GetMapping
    public Result<IPage<InboundOrder>> page(@RequestParam(defaultValue = "1") long page,
                                            @RequestParam(defaultValue = "10") long size,
                                            @RequestParam(required = false) Long warehouseId,
                                            @RequestParam(required = false) Integer status,
                                            @RequestParam(required = false) String keyword) {
        return Result.success(inboundService.page(page, size, warehouseId, status, keyword));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.success(inboundService.detail(id));
    }

    @PostMapping("/{id}/audit")
    @OperationLog("审核入库单")
    public Result<Map<String, Object>> audit(@PathVariable Long id,
                                             @RequestHeader(value = "X-Operator", defaultValue = "system") String operator) {
        return Result.success(inboundService.audit(id, operator));
    }

    @PostMapping("/{id}/cancel")
    @OperationLog("作废入库单")
    public Result<Void> cancel(@PathVariable Long id) {
        inboundService.cancel(id);
        return Result.success("作废成功", null);
    }
}
