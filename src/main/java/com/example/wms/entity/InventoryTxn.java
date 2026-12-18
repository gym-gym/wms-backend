package com.example.wms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wms_inventory_txn")
public class InventoryTxn {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String bizType;
    private String bizNo;
    private Long warehouseId;
    private Long locationId;
    private Long materialId;
    private String batchNo;
    private Integer changeQty;
    private Integer balanceQty;
    private String operator;
    private LocalDateTime createdAt;
}
