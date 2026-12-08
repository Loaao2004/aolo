package com.aolo.trade.seckill.vo;

import lombok.Data;

import java.math.BigDecimal;

/**
 * 秒杀商品视图。
 */
@Data
public class SeckillItemVO {

    private Long id;

    private Long activityId;

    private Long productId;

    private Long skuId;

    private String productName;

    private String productImage;

    private String skuSpec;

    private BigDecimal originalPrice;

    private BigDecimal seckillPrice;

    private Integer seckillStock;

    private Integer soldCount;

    private Integer remainingStock;

    private Integer perMemberLimit;

    private Integer sortOrder;

    private String status;
}
