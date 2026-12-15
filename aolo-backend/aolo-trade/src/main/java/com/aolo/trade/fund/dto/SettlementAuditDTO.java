package com.aolo.trade.fund.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 平台审核结算单。
 */
@Data
public class SettlementAuditDTO {

    @NotBlank(message = "审核动作不能为空")
    private String action;

    private String remark;
}
