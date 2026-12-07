package com.aolo.trade.aftersale.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 渠道退款记录。
 */
@Data
@TableName("refund_record")
public class RefundRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String refundNo;

    private Long afterSaleId;

    private String paymentNo;

    private String channel;

    private BigDecimal amount;

    /** PENDING / SUCCESS / FAILED */
    private String status;

    private String requestNo;

    private String externalRefundNo;

    private String reason;

    private String errorMsg;

    private LocalDateTime refundTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
