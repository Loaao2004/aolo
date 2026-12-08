package com.aolo.admin.dashboard.mapper;

import com.aolo.admin.dashboard.vo.DailyStatVO;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 看板聚合查询。
 */
@Mapper
public interface DashboardMapper {

    @Select("SELECT COALESCE(SUM(pay_amount), 0) FROM order_main WHERE status IN ('PAID', 'COMPLETED')")
    BigDecimal sumPlatformSales();

    @Select("SELECT COALESCE(SUM(pay_amount), 0) FROM order_main "
            + "WHERE status IN ('PAID', 'COMPLETED') AND create_time >= #{start} AND create_time < #{end}")
    BigDecimal sumPlatformSalesBetween(@Param("start") LocalDateTime start, @Param("end") LocalDateTime end);

    @Select("SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS statDate, COUNT(*) AS orderCount, "
            + "COALESCE(SUM(CASE WHEN status IN ('PAID', 'COMPLETED') THEN pay_amount ELSE 0 END), 0) AS salesAmount "
            + "FROM order_main WHERE create_time >= #{start} "
            + "GROUP BY DATE_FORMAT(create_time, '%Y-%m-%d') ORDER BY statDate ASC")
    List<DailyStatVO> platformTrend(@Param("start") LocalDateTime start);

    @Select("SELECT COALESCE(SUM(pay_amount), 0) FROM order_sub "
            + "WHERE merchant_id = #{merchantId} AND status IN ('TO_SHIP', 'SHIPPED', 'COMPLETED')")
    BigDecimal sumMerchantSales(@Param("merchantId") Long merchantId);

    @Select("SELECT COALESCE(SUM(pay_amount), 0) FROM order_sub "
            + "WHERE merchant_id = #{merchantId} AND status IN ('TO_SHIP', 'SHIPPED', 'COMPLETED') "
            + "AND create_time >= #{start} AND create_time < #{end}")
    BigDecimal sumMerchantSalesBetween(@Param("merchantId") Long merchantId,
                                       @Param("start") LocalDateTime start,
                                       @Param("end") LocalDateTime end);

    @Select("SELECT DATE_FORMAT(create_time, '%Y-%m-%d') AS statDate, COUNT(*) AS orderCount, "
            + "COALESCE(SUM(CASE WHEN status IN ('TO_SHIP', 'SHIPPED', 'COMPLETED') THEN pay_amount ELSE 0 END), 0) AS salesAmount "
            + "FROM order_sub WHERE merchant_id = #{merchantId} AND create_time >= #{start} "
            + "GROUP BY DATE_FORMAT(create_time, '%Y-%m-%d') ORDER BY statDate ASC")
    List<DailyStatVO> merchantTrend(@Param("merchantId") Long merchantId, @Param("start") LocalDateTime start);

    @Select("SELECT COALESCE(SUM(commission_amount), 0) FROM commission_record WHERE merchant_id = #{merchantId}")
    BigDecimal sumMerchantCommission(@Param("merchantId") Long merchantId);

    @Select("SELECT COALESCE(SUM(commission_amount), 0) FROM commission_record "
            + "WHERE merchant_id = #{merchantId} AND status = 'SETTLED'")
    BigDecimal sumMerchantSettledCommission(@Param("merchantId") Long merchantId);
}
