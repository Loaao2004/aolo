package com.aolo.trade.fund.vo;

import com.aolo.trade.fund.entity.SettlementItem;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.util.List;

/**
 * 结算单详情（含明细）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SettlementDetailVO extends com.aolo.trade.fund.entity.SettlementBill {

    private String merchantName;

    private List<SettlementItem> items;
}
