package com.example.wms.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("wms_location")
public class Location {
    @TableId(type = IdType.AUTO)
    private Long id;
    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;
    @NotBlank(message = "库位编码不能为空")
    private String code;
    private String area;
    private Integer type;
    private Integer status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
