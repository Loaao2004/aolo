package com.aolo.trade.fund.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 商家申请提现。
 */
@Data
public class WithdrawalApplyDTO {

    @NotNull(message = "提现金额不能为空")
    @DecimalMin(value = "1.00", message = "单笔提现不能低于 1 元")
    private BigDecimal amount;

    @NotBlank(message = "收款户名不能为空")
    @Size(max = 64, message = "收款户名不能超过 64 位")
    private String accountName;

    @NotBlank(message = "收款账号不能为空")
    @Size(max = 64, message = "收款账号不能超过 64 位")
    private String accountNo;

    @NotBlank(message = "开户行不能为空")
    @Size(max = 64, message = "开户行不能超过 64 位")
    private String bankName;
}
