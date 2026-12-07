package com.aolo.trade.coupon.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 优惠券定义。
 */
@Data
@TableName("coupon")
public class Coupon {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String couponNo;

    private String name;

    /** FULL_REDUCTION 满减券。 */
    private String type;

    /** PLATFORM / STORE。 */
    private String scope;

    private Long storeId;

    private BigDecimal thresholdAmount;

    private BigDecimal discountAmount;

    private Integer totalQuantity;

    private Integer claimedQuantity;

    private Integer perMemberLimit;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    /** DRAFT / ACTIVE / DISABLED。 */
    private String status;

    private String description;

    private Long createBy;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
