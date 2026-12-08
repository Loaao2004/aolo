package com.aolo.trade.seckill.mapper;

import com.aolo.trade.seckill.entity.SeckillItem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface SeckillItemMapper extends BaseMapper<SeckillItem> {

    /**
     * 原子扣减秒杀库存：只有剩余秒杀库存足够时才成功。
     */
    @Update("UPDATE seckill_item SET sold_count = sold_count + #{quantity} "
            + "WHERE id = #{itemId} AND status = 'ENABLED' AND seckill_stock - sold_count >= #{quantity}")
    int increaseSold(@Param("itemId") Long itemId, @Param("quantity") int quantity);

    /**
     * 订单取消时回补已售数量。
     */
    @Update("UPDATE seckill_item SET sold_count = GREATEST(sold_count - #{quantity}, 0) WHERE id = #{itemId}")
    int decreaseSold(@Param("itemId") Long itemId, @Param("quantity") int quantity);

    /**
     * 活动下所有秒杀商品已售总量。
     */
    @Select("SELECT COALESCE(SUM(sold_count), 0) FROM seckill_item WHERE activity_id = #{activityId}")
    int sumSoldByActivity(@Param("activityId") Long activityId);
}
