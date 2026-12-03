package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商家入驻申请参数。
 */
@Data
public class MerchantApplyDTO {

    @NotBlank(message = "商家名称不能为空")
    @Size(max = 100, message = "商家名称不能超过 100 位")
    private String merchantName;

    @NotBlank(message = "联系人不能为空")
    @Size(max = 64, message = "联系人不能超过 64 位")
    private String contactName;

    @NotBlank(message = "联系电话不能为空")
    @Size(max = 20, message = "联系电话不能超过 20 位")
    private String contactPhone;

    @NotBlank(message = "登录账号不能为空")
    @Size(min = 4, max = 64, message = "登录账号长度需在 4-64 位之间")
    private String username;

    @NotBlank(message = "登录密码不能为空")
    @Size(min = 6, max = 32, message = "登录密码长度需在 6-32 位之间")
    private String password;

    @Size(max = 64, message = "营业执照号不能超过 64 位")
    private String licenseNo;

    @Size(max = 500, message = "营业执照图片地址不能超过 500 位")
    private String licenseImage;
}
