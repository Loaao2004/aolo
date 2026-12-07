package com.aolo.trade.coupon.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 会员领取的优惠券。
 */
@Data
@TableName("member_coupon")
public class MemberCoupon {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String memberCouponNo;

    private Long couponId;

    private Long memberId;

    /** UNUSED / USED / EXPIRED。 */
    private String status;

    private LocalDateTime receiveTime;

    private LocalDateTime useTime;

    private Long orderMainId;

    private BigDecimal discountAmount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
