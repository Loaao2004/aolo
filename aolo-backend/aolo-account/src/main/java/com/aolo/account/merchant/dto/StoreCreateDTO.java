package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建店铺参数。
 */
@Data
public class StoreCreateDTO {

    @NotBlank(message = "店铺名称不能为空")
    @Size(max = 100, message = "店铺名称不能超过 100 位")
    private String storeName;

    @Size(max = 500, message = "店铺Logo地址不能超过 500 位")
    private String logo;

    @Size(max = 500, message = "店铺简介不能超过 500 位")
    private String description;
}
