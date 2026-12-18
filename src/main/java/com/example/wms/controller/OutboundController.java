package com.example.wms.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.wms.annotation.OperationLog;
import com.example.wms.common.Result;
import com.example.wms.dto.OutboundOrderCreateDTO;
import com.example.wms.entity.OutboundOrder;
import com.example.wms.service.OutboundService;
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
@RequestMapping("/api/outbound-orders")
@RequiredArgsConstructor
public class OutboundController {

    private final OutboundService outboundService;

    @PostMapping
    @OperationLog("新建出库单")
    public Result<Map<String, Object>> create(@Valid @RequestBody OutboundOrderCreateDTO dto,
                                              @RequestHeader(value = "X-Operator", defaultValue = "system") String operator) {
        return Result.success(outboundService.create(dto, operator));
    }

    @GetMapping
    public Result<IPage<OutboundOrder>> page(@RequestParam(defaultValue = "1") long page,
                                             @RequestParam(defaultValue = "10") long size,
                                             @RequestParam(required = false) Long warehouseId,
                                             @RequestParam(required = false) Integer status,
                                             @RequestParam(required = false) String keyword) {
        return Result.success(outboundService.page(page, size, warehouseId, status, keyword));
    }

    @GetMapping("/{id}")
    public Result<Map<String, Object>> detail(@PathVariable Long id) {
        return Result.success(outboundService.detail(id));
    }

    @PostMapping("/{id}/audit")
    @OperationLog("审核出库单")
    public Result<Map<String, Object>> audit(@PathVariable Long id,
                                             @RequestHeader(value = "X-Operator", defaultValue = "system") String operator) {
        return Result.success(outboundService.audit(id, operator));
    }

    @PostMapping("/{id}/cancel")
    @OperationLog("作废出库单")
    public Result<Void> cancel(@PathVariable Long id) {
        outboundService.cancel(id);
        return Result.success("作废成功", null);
    }
}
