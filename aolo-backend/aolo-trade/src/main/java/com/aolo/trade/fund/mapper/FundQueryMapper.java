package com.aolo.trade.fund.mapper;

import com.aolo.trade.commission.entity.CommissionRecord;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 资金域跨表查询。
 */
@Mapper
public interface FundQueryMapper {

    /**
     * 可结算佣金：子订单已完成、收款时间在账期内、无进行中售后、未被其他结算单占用。
     */
    @Select("SELECT cr.* FROM commission_record cr "
            + "JOIN order_sub os ON os.id = cr.order_sub_id "
            + "WHERE cr.status = 'PENDING' AND cr.settlement_id IS NULL "
            + "AND os.status = 'COMPLETED' "
            + "AND COALESCE(os.receive_time, os.update_time) >= #{start} "
            + "AND COALESCE(os.receive_time, os.update_time) < #{end} "
            + "AND NOT EXISTS (SELECT 1 FROM after_sale a WHERE a.sub_order_id = cr.order_sub_id "
            + "AND a.status IN ('PENDING_MERCHANT','WAIT_BUYER_RETURN','BUYER_RETURNED','MERCHANT_RECEIVED','REFUNDING','REFUND_FAILED','PLATFORM_PENDING')) "
            + "ORDER BY cr.merchant_id, cr.id")
    List<CommissionRecord> selectSettleable(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT COALESCE(SUM(order_amount - commission_amount), 0) FROM commission_record "
            + "WHERE merchant_id = #{merchantId} AND status IN ('PENDING', 'SETTLING')")
    BigDecimal sumPendingSettlement(@Param("merchantId") Long merchantId);

    @Select("SELECT COALESCE(SUM(commission_amount), 0) FROM commission_record WHERE status IN ('PENDING', 'SETTLING')")
    BigDecimal sumPendingCommission();

    @Select("SELECT COALESCE(SUM(commission_amount), 0) FROM commission_record "
            + "WHERE status = 'SETTLED' AND settle_time >= #{start}")
    BigDecimal sumSettledCommissionSince(@Param("start") LocalDateTime start);

    @Select("SELECT id FROM platform_user WHERE status = 'NORMAL'")
    List<Long> selectActivePlatformUserIds();
}
