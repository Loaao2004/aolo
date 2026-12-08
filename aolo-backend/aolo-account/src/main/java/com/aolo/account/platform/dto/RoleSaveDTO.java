package com.aolo.account.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台角色新增/修改参数。
 */
@Data
public class RoleSaveDTO {

    /**
     * 创建时必填；修改时忽略。
     */
    @Pattern(regexp = "^[A-Z][A-Z0-9_]{1,63}$", message = "角色标识需为大写字母、数字或下划线")
    private String roleKey;

    @NotBlank(message = "角色名称不能为空")
    @Size(max = 64, message = "角色名称不能超过 64 个字符")
    private String roleName;

    @Size(max = 255, message = "角色说明不能超过 255 个字符")
    private String description;

    @Pattern(regexp = "ENABLED|DISABLED", message = "状态只能为 ENABLED 或 DISABLED")
    private String status;
}
