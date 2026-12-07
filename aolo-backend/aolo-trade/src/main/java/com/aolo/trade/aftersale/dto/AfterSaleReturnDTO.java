package com.aolo.trade.aftersale.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 买家填写退货物流。
 */
@Data
public class AfterSaleReturnDTO {

    @NotBlank(message = "物流公司不能为空")
    @Size(max = 64, message = "物流公司不能超过 64 位")
    private String logisticsCompany;

    @NotBlank(message = "物流单号不能为空")
    @Size(max = 64, message = "物流单号不能超过 64 位")
    private String logisticsNo;
}
