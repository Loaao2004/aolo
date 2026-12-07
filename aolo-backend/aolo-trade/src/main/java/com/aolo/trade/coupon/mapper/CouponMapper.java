package com.aolo.trade.coupon.mapper;

import com.aolo.trade.coupon.entity.Coupon;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface CouponMapper extends BaseMapper<Coupon> {

    /**
     * 原子领取：校验状态、有效期和剩余数量。
     */
    @Update("UPDATE coupon SET claimed_quantity = claimed_quantity + 1 "
            + "WHERE id = #{id} AND status = 'ACTIVE' "
            + "AND start_time <= NOW() AND end_time >= NOW() "
            + "AND claimed_quantity < total_quantity")
    int claimOne(@Param("id") Long id);
}
