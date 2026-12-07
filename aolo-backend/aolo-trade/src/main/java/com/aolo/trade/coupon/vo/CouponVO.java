package com.aolo.trade.coupon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 平台优惠券视图。
 */
@Data
public class CouponVO {

    private String couponNo;

    private String name;

    private String type;

    private String scope;

    private Long storeId;

    private BigDecimal thresholdAmount;

    private BigDecimal discountAmount;

    private Integer totalQuantity;

    private Integer claimedQuantity;

    private Long usedCount;

    private BigDecimal discountTotal;

    private Integer perMemberLimit;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String status;

    private String description;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
