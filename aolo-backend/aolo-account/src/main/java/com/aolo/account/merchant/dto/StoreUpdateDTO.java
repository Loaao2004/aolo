package com.aolo.account.merchant.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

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

    @DecimalMin(value = "0.00", message = "运费不能小于 0")
    @Digits(integer = 10, fraction = 2, message = "运费最多两位小数")
    private BigDecimal shippingFee;

    @DecimalMin(value = "0.00", message = "包邮门槛不能小于 0")
    @Digits(integer = 10, fraction = 2, message = "包邮门槛最多两位小数")
    private BigDecimal freeShippingThreshold;
}
