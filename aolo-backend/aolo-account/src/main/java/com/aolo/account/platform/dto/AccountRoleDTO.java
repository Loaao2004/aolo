package com.aolo.account.platform.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 平台账号角色调整参数。
 */
@Data
public class AccountRoleDTO {

    @NotBlank(message = "角色不能为空")
    private String roleKey;
}
