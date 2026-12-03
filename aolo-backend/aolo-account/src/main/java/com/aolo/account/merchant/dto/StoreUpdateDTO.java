package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改店铺参数。
 */
@Data
public class StoreUpdateDTO {

    @Size(max = 100, message = "店铺名称不能超过 100 位")
    private String storeName;

    @Size(max = 500, message = "店铺Logo地址不能超过 500 位")
    private String logo;

    @Size(max = 500, message = "店铺简介不能超过 500 位")
    private String description;

    @Pattern(regexp = "OPEN|CLOSED", message = "店铺状态只能是 OPEN 或 CLOSED")
    private String status;
}
