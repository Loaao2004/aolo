package com.aolo.account.member.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 收货地址保存参数。
 */
@Data
public class AddressSaveDTO {

    @NotBlank(message = "收货人不能为空")
    @Size(max = 64, message = "收货人不能超过 64 位")
    private String receiverName;

    @NotBlank(message = "联系电话不能为空")
    @Size(max = 20, message = "联系电话不能超过 20 位")
    private String receiverPhone;

    @NotBlank(message = "省份不能为空")
    @Size(max = 64, message = "省份不能超过 64 位")
    private String province;

    @NotBlank(message = "城市不能为空")
    @Size(max = 64, message = "城市不能超过 64 位")
    private String city;

    @NotBlank(message = "区县不能为空")
    @Size(max = 64, message = "区县不能超过 64 位")
    private String district;

    @NotBlank(message = "详细地址不能为空")
    @Size(max = 255, message = "详细地址不能超过 255 位")
    private String detailAddress;

    private Boolean isDefault;
}
