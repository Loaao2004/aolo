package com.aolo.trade.payment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 支付回调日志。
 */
@Data
@TableName("payment_notify_log")
public class PaymentNotifyLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String channel;

    private String paymentNo;

    private String externalTradeNo;

    /** RECEIVED / PROCESSED / IGNORED / FAILED */
    private String notifyStatus;

    private String rawBody;

    private String errorMsg;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
