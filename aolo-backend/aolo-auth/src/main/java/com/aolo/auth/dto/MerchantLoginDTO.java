package com.aolo.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 商家登录参数。
 */
@Data
public class MerchantLoginDTO {

    @NotBlank(message = "账号不能为空")
    private String username;

    @NotBlank(message = "密码不能为空")
    private String password;
}
