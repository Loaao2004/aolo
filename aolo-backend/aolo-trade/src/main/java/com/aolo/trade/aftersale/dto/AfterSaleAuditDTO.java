package com.aolo.trade.aftersale.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商家审核/确认收货备注。
 */
@Data
public class AfterSaleAuditDTO {

    @Size(max = 500, message = "备注不能超过 500 位")
    private String remark;
}
