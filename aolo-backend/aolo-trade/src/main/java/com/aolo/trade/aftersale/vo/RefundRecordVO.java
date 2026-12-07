package com.aolo.trade.aftersale.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 退款记录。
 */
@Data
public class RefundRecordVO {

    private String refundNo;

    private String channel;

    private BigDecimal amount;

    private String status;

    private String externalRefundNo;

    private String errorMsg;

    private LocalDateTime refundTime;

    private LocalDateTime createTime;
}
