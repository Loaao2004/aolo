package com.aolo.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 看板构成项（一级分类或订单状态）。
 */
@Data
public class DistributionItemVO {

    private Object key;
    private String name;
    private BigDecimal amount;
    private BigDecimal ratio;
}
