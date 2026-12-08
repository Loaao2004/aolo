package com.aolo.account.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 平台账号状态参数。
 */
@Data
public class AccountStatusDTO {

    @NotBlank(message = "状态不能为空")
    @Pattern(regexp = "NORMAL|DISABLED", message = "状态只能为 NORMAL 或 DISABLED")
    private String status;
}
