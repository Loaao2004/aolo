package com.aolo.trade.seckill.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 买家秒杀记录视图。
 */
@Data
public class SeckillRecordVO {

    private Long id;

    private Long activityId;

    private String activityName;

    private Long itemId;

    private String orderNo;

    private Long productId;

    private Long skuId;

    private String productName;

    private String productImage;

    private String skuSpec;

    private Integer quantity;

    private BigDecimal unitPrice;

    private BigDecimal totalAmount;

    /** VALID / CANCELLED。 */
    private String status;

    /** 订单状态：UNPAID / PAID / CLOSED / COMPLETED。 */
    private String orderStatus;

    private LocalDateTime createTime;
}
