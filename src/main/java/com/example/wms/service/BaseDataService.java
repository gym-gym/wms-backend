package com.example.wms.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.example.wms.common.BusinessException;
import com.example.wms.entity.Location;
import com.example.wms.entity.Material;
import com.example.wms.entity.Warehouse;
import com.example.wms.mapper.doc.LocationMapper;
import com.example.wms.mapper.doc.MaterialMapper;
import com.example.wms.mapper.doc.WarehouseMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class BaseDataService {

    private final WarehouseMapper warehouseMapper;
    private final LocationMapper locationMapper;
    private final MaterialMapper materialMapper;

    public IPage<Warehouse> pageWarehouses(long page, long size) {
        return warehouseMapper.selectPage(new Page<>(page, size),
                new LambdaQueryWrapper<Warehouse>().orderByAsc(Warehouse::getId));
    }

    public Warehouse createWarehouse(Warehouse warehouse) {
        if (warehouse.getStatus() == null) {
            warehouse.setStatus(1);
        }
        warehouseMapper.insert(warehouse);
        return warehouse;
    }

    public Warehouse updateWarehouse(Long id, Warehouse warehouse) {
        Warehouse exists = warehouseMapper.selectById(id);
        if (exists == null) {
            throw new BusinessException(404, "仓库不存在");
        }
        warehouse.setId(id);
        warehouseMapper.updateById(warehouse);
        return warehouseMapper.selectById(id);
    }

    public void deleteWarehouse(Long id) {
        if (warehouseMapper.deleteById(id) == 0) {
            throw new BusinessException(404, "仓库不存在");
        }
    }

    public IPage<Location> pageLocations(long page, long size, Long warehouseId) {
        LambdaQueryWrapper<Location> wrapper = new LambdaQueryWrapper<Location>()
                .eq(warehouseId != null, Location::getWarehouseId, warehouseId)
                .orderByAsc(Location::getId);
        return locationMapper.selectPage(new Page<>(page, size), wrapper);
    }

    public Location createLocation(Location location) {
        if (warehouseMapper.selectById(location.getWarehouseId()) == null) {
            throw new BusinessException(400, "所属仓库不存在");
        }
        if (location.getType() == null) {
            location.setType(1);
        }
        if (location.getStatus() == null) {
            location.setStatus(1);
        }
        locationMapper.insert(location);
        return location;
    }

    public Location updateLocation(Long id, Location location) {
        Location exists = locationMapper.selectById(id);
        if (exists == null) {
            throw new BusinessException(404, "库位不存在");
        }
        if (location.getWarehouseId() != null && warehouseMapper.selectById(location.getWarehouseId()) == null) {
            throw new BusinessException(400, "所属仓库不存在");
        }
        location.setId(id);
        locationMapper.updateById(location);
        return locationMapper.selectById(id);
    }

    public void deleteLocation(Long id) {
        if (locationMapper.deleteById(id) == 0) {
            throw new BusinessException(404, "库位不存在");
        }
    }

    public IPage<Material> pageMaterials(long page, long size, String keyword) {
        LambdaQueryWrapper<Material> wrapper = new LambdaQueryWrapper<>();
        if (keyword != null && !keyword.isBlank()) {
            wrapper.and(w -> w.like(Material::getCode, keyword).or().like(Material::getName, keyword));
        }
        wrapper.orderByAsc(Material::getId);
        return materialMapper.selectPage(new Page<>(page, size), wrapper);
    }

    public Material createMaterial(Material material) {
        if (material.getStatus() == null) {
            material.setStatus(1);
        }
        if (material.getSafetyStock() == null) {
            material.setSafetyStock(0);
        }
        if (material.getUnit() == null || material.getUnit().isBlank()) {
            material.setUnit("个");
        }
        materialMapper.insert(material);
        return material;
    }

    public Material updateMaterial(Long id, Material material) {
        Material exists = materialMapper.selectById(id);
        if (exists == null) {
            throw new BusinessException(404, "物料不存在");
        }
        material.setId(id);
        materialMapper.updateById(material);
        return materialMapper.selectById(id);
    }

    public void deleteMaterial(Long id) {
        if (materialMapper.deleteById(id) == 0) {
            throw new BusinessException(404, "物料不存在");
        }
    }
}
