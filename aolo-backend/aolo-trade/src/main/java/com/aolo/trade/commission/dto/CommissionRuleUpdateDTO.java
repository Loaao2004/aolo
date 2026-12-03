package com.aolo.trade.commission.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 佣金比例修改参数。
 */
@Data
public class CommissionRuleUpdateDTO {

    @NotNull(message = "佣金比例不能为空")
    @DecimalMin(value = "0.0000", message = "佣金比例不能小于 0")
    @DecimalMax(value = "1.0000", message = "佣金比例不能大于 1")
    @Digits(integer = 1, fraction = 4, message = "佣金比例最多 1 位整数和 4 位小数")
    private BigDecimal rate;
}
