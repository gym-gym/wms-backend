package com.example.wms.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.wms.common.Result;
import com.example.wms.entity.Inventory;
import com.example.wms.entity.InventoryTxn;
import com.example.wms.service.InventoryService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/inventory")
@RequiredArgsConstructor
public class InventoryController {

    private final InventoryService inventoryService;

    @GetMapping
    public Result<IPage<Inventory>> page(@RequestParam(defaultValue = "1") long page,
                                         @RequestParam(defaultValue = "10") long size,
                                         @RequestParam(required = false) Long warehouseId,
                                         @RequestParam(required = false) Long materialId) {
        return Result.success(inventoryService.page(page, size, warehouseId, materialId));
    }

    @GetMapping("/transactions")
    public Result<IPage<InventoryTxn>> transactions(@RequestParam(defaultValue = "1") long page,
                                                    @RequestParam(defaultValue = "10") long size,
                                                    @RequestParam(required = false) Long materialId,
                                                    @RequestParam(required = false) String bizNo) {
        return Result.success(inventoryService.txnPage(page, size, materialId, bizNo));
    }

    @GetMapping("/alerts")
    public Result<List<Map<String, Object>>> alerts() {
        return Result.success(inventoryService.alerts());
    }
}
