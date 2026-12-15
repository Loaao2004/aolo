package com.aolo.trade.fund.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/**
 * 平台生成结算单（账期）。
 */
@Data
public class SettlementGenerateDTO {

    @NotNull(message = "账期开始日期不能为空")
    private LocalDate periodStart;

    @NotNull(message = "账期结束日期不能为空")
    private LocalDate periodEnd;
}
