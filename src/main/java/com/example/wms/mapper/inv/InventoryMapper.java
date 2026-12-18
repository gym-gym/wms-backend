package com.example.wms.mapper.inv;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.example.wms.entity.Inventory;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface InventoryMapper extends BaseMapper<Inventory> {

    /**
     * 出库：带条件的原子扣减，quantity >= qty 才更新，避免并发超卖。
     */
    @Update("UPDATE wms_inventory SET quantity = quantity - #{qty}, updated_at = NOW() " +
            "WHERE warehouse_id = #{warehouseId} AND location_id = #{locationId} " +
            "AND material_id = #{materialId} AND batch_no = #{batchNo} AND quantity >= #{qty}")
    int deduct(@Param("warehouseId") Long warehouseId,
               @Param("locationId") Long locationId,
               @Param("materialId") Long materialId,
               @Param("batchNo") String batchNo,
               @Param("qty") Integer qty);

    /**
     * 入库：原子累加。
     */
    @Update("UPDATE wms_inventory SET quantity = quantity + #{qty}, updated_at = NOW() " +
            "WHERE warehouse_id = #{warehouseId} AND location_id = #{locationId} " +
            "AND material_id = #{materialId} AND batch_no = #{batchNo}")
    int increase(@Param("warehouseId") Long warehouseId,
                 @Param("locationId") Long locationId,
                 @Param("materialId") Long materialId,
                 @Param("batchNo") String batchNo,
                 @Param("qty") Integer qty);
}
