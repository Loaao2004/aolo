package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 平台启用/禁用商家参数。
 */
@Data
public class MerchantStatusDTO {

    @NotBlank(message = "商家状态不能为空")
    @Pattern(regexp = "APPROVED|DISABLED", message = "商家状态只能是 APPROVED 或 DISABLED")
    private String status;
}
