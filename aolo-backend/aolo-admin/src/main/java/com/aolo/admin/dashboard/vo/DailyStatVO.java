package com.aolo.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 按日统计。
 */
@Data
public class DailyStatVO {

    private String statDate;

    private Long orderCount;

    private BigDecimal salesAmount;
}
