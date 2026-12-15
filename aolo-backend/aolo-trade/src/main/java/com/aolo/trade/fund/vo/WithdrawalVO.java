package com.aolo.trade.fund.vo;

import com.aolo.trade.fund.entity.WithdrawalApply;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 提现申请列表项（补充商家名）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class WithdrawalVO extends WithdrawalApply {

    private String merchantName;
}
