package com.aolo.trade.fund.mapper;

import com.aolo.trade.fund.entity.MerchantAccount;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;

@Mapper
public interface MerchantAccountMapper extends BaseMapper<MerchantAccount> {

    @Update("UPDATE merchant_account SET available_amount = available_amount - #{amount}, "
            + "frozen_amount = frozen_amount + #{amount}, version = version + 1 "
            + "WHERE merchant_id = #{merchantId} AND available_amount >= #{amount}")
    int freezeForWithdraw(@Param("merchantId") Long merchantId, @Param("amount") BigDecimal amount);

    @Update("UPDATE merchant_account SET frozen_amount = frozen_amount - #{amount}, "
            + "available_amount = available_amount + #{amount}, version = version + 1 "
            + "WHERE merchant_id = #{merchantId} AND frozen_amount >= #{amount}")
    int unfreezeToAvailable(@Param("merchantId") Long merchantId, @Param("amount") BigDecimal amount);

    @Update("UPDATE merchant_account SET frozen_amount = frozen_amount - #{amount}, "
            + "total_withdrawn = total_withdrawn + #{amount}, version = version + 1 "
            + "WHERE merchant_id = #{merchantId} AND frozen_amount >= #{amount}")
    int settleWithdrawPaid(@Param("merchantId") Long merchantId, @Param("amount") BigDecimal amount);

    @Update("UPDATE merchant_account SET available_amount = available_amount + #{amount}, "
            + "total_income = total_income + #{amount}, version = version + 1 "
            + "WHERE merchant_id = #{merchantId}")
    int creditIncome(@Param("merchantId") Long merchantId, @Param("amount") BigDecimal amount);

    @Update("UPDATE merchant_account SET available_amount = available_amount - #{amount}, version = version + 1 "
            + "WHERE merchant_id = #{merchantId}")
    int debitAvailable(@Param("merchantId") Long merchantId, @Param("amount") BigDecimal amount);
}
