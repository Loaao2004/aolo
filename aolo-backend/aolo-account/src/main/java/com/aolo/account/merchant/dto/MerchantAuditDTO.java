package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商家审核参数。
 */
@Data
public class MerchantAuditDTO {

    @Size(max = 500, message = "审核备注不能超过 500 位")
    private String remark;
}
