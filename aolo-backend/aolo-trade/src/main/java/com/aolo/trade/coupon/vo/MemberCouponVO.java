package com.aolo.trade.coupon.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 我的优惠券。
 */
@Data
public class MemberCouponVO {

    private Long memberCouponId;

    private String memberCouponNo;

    private String couponNo;

    private String name;

    private String type;

    private String scope;

    private Long storeId;

    private BigDecimal thresholdAmount;

    private BigDecimal discountAmount;

    private String status;

    private Boolean usable;

    private LocalDateTime receiveTime;

    private LocalDateTime useTime;

    private Long orderMainId;

    private BigDecimal actualDiscountAmount;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String description;
}
