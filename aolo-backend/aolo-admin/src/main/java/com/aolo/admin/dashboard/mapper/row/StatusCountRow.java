package com.aolo.admin.dashboard.mapper.row;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 订单状态聚合行。
 */
@Data
public class StatusCountRow {

    private String status;
    private Long cnt;
    private BigDecimal amount;
}
