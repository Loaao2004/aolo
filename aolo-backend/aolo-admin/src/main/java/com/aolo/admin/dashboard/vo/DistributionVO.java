package com.aolo.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 商家看板构成（扇形图）。
 */
@Data
public class DistributionVO {

    private String dimension;
    private int days;
    private BigDecimal totalAmount;
    private List<DistributionItemVO> items;
}
