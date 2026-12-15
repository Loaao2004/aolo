package com.aolo.trade.fund.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 平台审核提现。
 */
@Data
public class WithdrawalAuditDTO {

    @NotBlank(message = "审核动作不能为空")
    private String action;

    private String remark;
}
