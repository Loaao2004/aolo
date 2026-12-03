package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 商家子账号状态修改参数。
 */
@Data
public class SubAccountStatusDTO {

    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "NORMAL|DISABLED", message = "状态只能是 NORMAL 或 DISABLED")
    private String status;
}
