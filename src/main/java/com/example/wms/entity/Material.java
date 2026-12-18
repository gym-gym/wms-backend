package com.example.wms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wms_material")
public class Material {
    @TableId(type = IdType.AUTO)
    private Long id;
    @NotBlank(message = "物料编码不能为空")
    private String code;
    @NotBlank(message = "物料名称不能为空")
    private String name;
    private String spec;
    private String unit;
    private String category;
    private Integer safetyStock;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
