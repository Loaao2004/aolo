package com.aolo.trade.fund.vo;

import com.aolo.trade.fund.entity.SettlementBill;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 结算单列表项（补充商家名）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SettlementBillVO extends SettlementBill {

    private String merchantName;
}
