package com.aolo.admin.dashboard.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.util.List;

/**
 * 平台看板一级类目销售占比。
 */
@Data
public class CategoryShareVO {

    private String range;
    private BigDecimal totalAmount;
    private List<CategoryShareItemVO> items;
}
