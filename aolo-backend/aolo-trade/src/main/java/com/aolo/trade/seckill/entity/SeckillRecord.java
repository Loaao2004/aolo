package com.aolo.trade.seckill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 秒杀成交记录。
 */
@Data
@TableName("seckill_record")
public class SeckillRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long activityId;

    private Long itemId;

    private Long memberId;

    private String orderNo;

    private String requestId;

    private Integer quantity;

    private BigDecimal unitPrice;

    private BigDecimal totalAmount;

    /** VALID / CANCELLED。 */
    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
