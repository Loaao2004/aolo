package com.aolo.trade.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 支付记录。
 */
@Data
@TableName("payment")
public class Payment {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String paymentNo;

    private Long mainOrderId;

    private BigDecimal amount;

    private String channel;

    /** 渠道交易号（支付宝 trade_no）。 */
    private String externalTradeNo;

    private String status;

    private LocalDateTime payTime;

    private LocalDateTime callbackTime;

    /** 渠道异步通知时间。 */
    private LocalDateTime notifyTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
