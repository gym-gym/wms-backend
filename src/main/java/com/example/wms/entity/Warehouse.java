package com.example.wms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wms_warehouse")
public class Warehouse {
    @TableId(type = IdType.AUTO)
    private Long id;
    @NotBlank(message = "仓库编码不能为空")
    private String code;
    @NotBlank(message = "仓库名称不能为空")
    private String name;
    private String address;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
