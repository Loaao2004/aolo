package com.aolo.account.platform.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台账号创建参数。
 */
@Data
public class PlatformAccountCreateDTO {

    @NotBlank(message = "登录账号不能为空")
    @Size(min = 3, max = 64, message = "登录账号长度需为 3-64 个字符")
    private String username;

    @NotBlank(message = "密码不能为空")
    @Size(min = 6, max = 64, message = "密码长度需为 6-64 个字符")
    private String password;

    @NotBlank(message = "角色不能为空")
    private String roleKey;
}
