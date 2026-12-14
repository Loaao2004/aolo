package com.aolo.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 平台看板一级类目占比项。
 */
@Data
public class CategoryShareItemVO {

    private Long categoryId;
    private String name;
    private BigDecimal amount;
    private BigDecimal percent;
}
