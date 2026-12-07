package com.aolo.trade.aftersale.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台仲裁。
 */
@Data
public class AfterSaleArbitrateDTO {

    /** APPROVE / REJECT */
    @NotBlank(message = "仲裁结果不能为空")
    private String action;

    @Size(max = 500, message = "仲裁备注不能超过 500 位")
    private String remark;
}
