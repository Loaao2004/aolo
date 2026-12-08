package com.aolo.trade.seckill.mapper;

import com.aolo.trade.seckill.entity.SeckillRecord;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface SeckillRecordMapper extends BaseMapper<SeckillRecord> {

    /**
     * 买家在某个秒杀商品上的有效购买数量。
     */
    @Select("SELECT COALESCE(SUM(quantity), 0) FROM seckill_record "
            + "WHERE item_id = #{itemId} AND member_id = #{memberId} AND status = 'VALID'")
    int sumValidQuantity(@Param("itemId") Long itemId, @Param("memberId") Long memberId);
}
