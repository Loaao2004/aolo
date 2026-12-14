package com.aolo.admin.dashboard.mapper.row;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 分类维度销售金额聚合行。
 */
@Data
public class CategoryAmountRow {

    private Long categoryId;
    private BigDecimal amount;
}
