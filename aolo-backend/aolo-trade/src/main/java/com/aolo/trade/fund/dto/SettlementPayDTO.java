package com.aolo.trade.fund.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台确认结算单打款。
 */
@Data
public class SettlementPayDTO {

    @NotBlank(message = "打款凭证号不能为空")
    @Size(max = 100, message = "打款凭证号不能超过 100 位")
    private String voucherNo;

    @Size(max = 200, message = "备注不能超过 200 位")
    private String remark;
}
