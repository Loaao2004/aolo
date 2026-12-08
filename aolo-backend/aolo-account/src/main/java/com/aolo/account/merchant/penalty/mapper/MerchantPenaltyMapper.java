package com.aolo.account.merchant.penalty.mapper;

import com.aolo.account.merchant.penalty.entity.MerchantPenalty;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 商家违规处罚 Mapper。
 */
@Mapper
public interface MerchantPenaltyMapper extends BaseMapper<MerchantPenalty> {
}
