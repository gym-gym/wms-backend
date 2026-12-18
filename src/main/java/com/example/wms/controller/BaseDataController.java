package com.example.wms.controller;

import com.baomidou.mybatisplus.core.metadata.IPage;
import com.example.wms.annotation.OperationLog;
import com.example.wms.common.Result;
import com.example.wms.entity.Location;
import com.example.wms.entity.Material;
import com.example.wms.entity.Warehouse;
import com.example.wms.service.BaseDataService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class BaseDataController {

    private final BaseDataService baseDataService;

    @GetMapping("/warehouses")
    public Result<IPage<Warehouse>> warehouses(@RequestParam(defaultValue = "1") long page,
                                               @RequestParam(defaultValue = "10") long size) {
        return Result.success(baseDataService.pageWarehouses(page, size));
    }

    @PostMapping("/warehouses")
    @OperationLog("新增仓库")
    public Result<Warehouse> createWarehouse(@Valid @RequestBody Warehouse warehouse) {
        return Result.success(baseDataService.createWarehouse(warehouse));
    }

    @PutMapping("/warehouses/{id}")
    @OperationLog("修改仓库")
    public Result<Warehouse> updateWarehouse(@PathVariable Long id, @Valid @RequestBody Warehouse warehouse) {
        return Result.success(baseDataService.updateWarehouse(id, warehouse));
    }

    @DeleteMapping("/warehouses/{id}")
    @OperationLog("删除仓库")
    public Result<Void> deleteWarehouse(@PathVariable Long id) {
        baseDataService.deleteWarehouse(id);
        return Result.success("删除成功", null);
    }

    @GetMapping("/locations")
    public Result<IPage<Location>> locations(@RequestParam(defaultValue = "1") long page,
                                             @RequestParam(defaultValue = "10") long size,
                                             @RequestParam(required = false) Long warehouseId) {
        return Result.success(baseDataService.pageLocations(page, size, warehouseId));
    }

    @PostMapping("/locations")
    @OperationLog("新增库位")
    public Result<Location> createLocation(@Valid @RequestBody Location location) {
        return Result.success(baseDataService.createLocation(location));
    }

    @PutMapping("/locations/{id}")
    @OperationLog("修改库位")
    public Result<Location> updateLocation(@PathVariable Long id, @Valid @RequestBody Location location) {
        return Result.success(baseDataService.updateLocation(id, location));
    }

    @DeleteMapping("/locations/{id}")
    @OperationLog("删除库位")
    public Result<Void> deleteLocation(@PathVariable Long id) {
        baseDataService.deleteLocation(id);
        return Result.success("删除成功", null);
    }

    @GetMapping("/materials")
    public Result<IPage<Material>> materials(@RequestParam(defaultValue = "1") long page,
                                             @RequestParam(defaultValue = "10") long size,
                                             @RequestParam(required = false) String keyword) {
        return Result.success(baseDataService.pageMaterials(page, size, keyword));
    }

    @PostMapping("/materials")
    @OperationLog("新增物料")
    public Result<Material> createMaterial(@Valid @RequestBody Material material) {
        return Result.success(baseDataService.createMaterial(material));
    }

    @PutMapping("/materials/{id}")
    @OperationLog("修改物料")
    public Result<Material> updateMaterial(@PathVariable Long id, @Valid @RequestBody Material material) {
        return Result.success(baseDataService.updateMaterial(id, material));
    }

    @DeleteMapping("/materials/{id}")
    @OperationLog("删除物料")
    public Result<Void> deleteMaterial(@PathVariable Long id) {
        baseDataService.deleteMaterial(id);
        return Result.success("删除成功", null);
    }
}
