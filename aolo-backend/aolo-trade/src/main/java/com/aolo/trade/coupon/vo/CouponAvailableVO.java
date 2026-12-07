package com.aolo.trade.coupon.vo;

import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 买家可见的优惠券（含领取状态）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class CouponAvailableVO extends CouponVO {

    private Boolean claimed;

    private Boolean canClaim;
}
