package com.aolo.trade.aftersale.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 售后操作日志。
 */
@Data
public class AfterSaleLogVO {

    private String operatorType;

    private Long operatorId;

    private String action;

    private String fromStatus;

    private String toStatus;

    private String remark;

    private LocalDateTime createTime;
}
