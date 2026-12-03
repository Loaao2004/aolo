package com.aolo.trade.order.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商家发货参数。
 */
@Data
public class OrderShipDTO {

    @NotBlank(message = "物流公司不能为空")
    @Size(max = 64, message = "物流公司不能超过 64 位")
    private String logisticsCompany;

    @NotBlank(message = "物流单号不能为空")
    @Size(max = 64, message = "物流单号不能超过 64 位")
    private String logisticsNo;
}
