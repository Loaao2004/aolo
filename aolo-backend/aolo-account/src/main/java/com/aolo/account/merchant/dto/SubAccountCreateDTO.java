package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商家子账号创建参数。
 */
@Data
public class SubAccountCreateDTO {

    @NotBlank(message = "登录账号不能为空")
    @Size(min = 4, max = 64, message = "登录账号长度需在 4-64 位之间")
    private String username;

    @NotBlank(message = "登录密码不能为空")
    @Size(min = 6, max = 32, message = "登录密码长度需在 6-32 位之间")
    private String password;

    @NotBlank(message = "请选择角色")
    @Pattern(regexp = "MERCHANT_MANAGER|MERCHANT_STAFF", message = "角色只能是 MERCHANT_MANAGER 或 MERCHANT_STAFF")
    private String roleKey;
}
