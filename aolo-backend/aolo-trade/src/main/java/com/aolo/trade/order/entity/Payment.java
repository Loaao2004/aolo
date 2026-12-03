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

    private String status;

    private LocalDateTime payTime;

    private LocalDateTime callbackTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
