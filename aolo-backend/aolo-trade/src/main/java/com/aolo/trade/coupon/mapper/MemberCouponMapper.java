package com.aolo.trade.coupon.mapper;

import com.aolo.trade.coupon.entity.MemberCoupon;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;

@Mapper
public interface MemberCouponMapper extends BaseMapper<MemberCoupon> {

    @Select("SELECT COALESCE(SUM(discount_amount), 0) FROM member_coupon "
            + "WHERE coupon_id = #{couponId} AND status = 'USED'")
    BigDecimal sumUsedDiscount(@Param("couponId") Long couponId);
}
