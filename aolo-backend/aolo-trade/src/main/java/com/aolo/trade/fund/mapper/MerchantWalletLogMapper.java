package com.aolo.trade.fund.mapper;

import com.aolo.trade.fund.entity.MerchantWalletLog;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;

@Mapper
public interface MerchantWalletLogMapper extends BaseMapper<MerchantWalletLog> {

    @Select("SELECT COALESCE(SUM(amount), 0) FROM merchant_wallet_log "
            + "WHERE merchant_id = #{merchantId} AND type = 'SETTLEMENT_IN' AND create_time >= #{start}")
    BigDecimal sumIncomeSince(@Param("merchantId") Long merchantId, @Param("start") LocalDateTime start);

    @Select("SELECT COALESCE(-SUM(amount), 0) FROM merchant_wallet_log WHERE type = 'WITHDRAW_PAID'")
    BigDecimal sumPaidWithdraw();
}
