package com.aolo.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 平台登录参数。
 */
@Data
public class PlatformLoginDTO {

    @NotBlank(message = "用户名不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}
