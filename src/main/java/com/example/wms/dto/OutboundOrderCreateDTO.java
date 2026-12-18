package com.example.wms.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.util.List;

@Data
public class OutboundOrderCreateDTO {
    @NotNull(message = "仓库ID不能为空")
    private Long warehouseId;

    private String receiver;

    private String remark;

    @NotEmpty(message = "出库明细不能为空")
    @Valid
    private List<OrderItemDTO> items;
}
