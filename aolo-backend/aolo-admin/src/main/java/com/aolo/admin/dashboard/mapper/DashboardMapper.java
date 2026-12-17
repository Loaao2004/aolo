package com.aolo.admin.dashboard.mapper;

import com.aolo.admin.dashboard.mapper.row.CategoryAmountRow;
import com.aolo.admin.dashboard.mapper.row.CategoryNode;
import com.aolo.admin.dashboard.mapper.row.StatusCountRow;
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

    @Select("SELECT p.category_id AS categoryId, COALESCE(SUM(oi.total_amount), 0) AS amount "
            + "FROM order_item oi "
            + "JOIN order_sub os ON os.id = oi.order_sub_id "
            + "JOIN product p ON p.id = oi.product_id "
            + "WHERE os.merchant_id = #{merchantId} "
            + "AND os.status IN ('TO_SHIP', 'SHIPPED', 'COMPLETED') "
            + "AND os.create_time >= #{start} "
            + "GROUP BY p.category_id")
    List<CategoryAmountRow> merchantCategoryAmount(@Param("merchantId") Long merchantId,
                                                   @Param("start") LocalDateTime start);

    @Select("SELECT p.category_id AS categoryId, COALESCE(SUM(oi.total_amount), 0) AS amount "
            + "FROM order_item oi "
            + "JOIN order_sub os ON os.id = oi.order_sub_id "
            + "JOIN product p ON p.id = oi.product_id "
            + "WHERE os.status IN ('TO_SHIP', 'SHIPPED', 'COMPLETED') "
            + "AND os.create_time >= #{start} "
            + "GROUP BY p.category_id")
    List<CategoryAmountRow> platformCategoryAmount(@Param("start") LocalDateTime start);

    @Select("SELECT status, COUNT(*) AS cnt, COALESCE(SUM(pay_amount), 0) AS amount "
            + "FROM order_sub WHERE merchant_id = #{merchantId} AND create_time >= #{start} "
            + "GROUP BY status")
    List<StatusCountRow> merchantStatusCount(@Param("merchantId") Long merchantId,
                                             @Param("start") LocalDateTime start);

    // Phase 3.3：admin-bff 看板/导出对账户域表的只读统计（设计 §3.3：BFF 短期保留只读聚合查询，不经账户服务写入）

    @Select("SELECT COUNT(*) FROM merchant")
    long countMerchants();

    @Select("SELECT COUNT(*) FROM merchant WHERE status = #{status}")
    long countMerchantsByStatus(@Param("status") String status);

    @Select("SELECT COUNT(*) FROM merchant_apply WHERE status = #{status}")
    long countMerchantAppliesByStatus(@Param("status") String status);

    // Phase 3.4：admin-bff 看板对商品域表的只读统计/分类读取（商品域服务化后 BFF 只读聚合，设计 §3.3/3.4）

    @Select("SELECT id, parent_id AS parentId, name FROM category WHERE deleted = 0")
    List<CategoryNode> listCategories();

    @Select("SELECT COUNT(*) FROM product WHERE deleted = 0")
    long countProducts();

    @Select("SELECT COUNT(*) FROM product WHERE deleted = 0 AND sale_status = #{status}")
    long countProductsBySaleStatus(@Param("status") String status);

    @Select("SELECT COUNT(*) FROM product WHERE deleted = 0 AND audit_status = #{status}")
    long countProductsByAuditStatus(@Param("status") String status);

    @Select("SELECT COUNT(*) FROM product WHERE deleted = 0 AND merchant_id = #{merchantId}")
    long countMerchantProducts(@Param("merchantId") Long merchantId);

    @Select("SELECT COUNT(*) FROM product WHERE deleted = 0 AND merchant_id = #{merchantId} AND sale_status = #{status}")
    long countMerchantProductsBySaleStatus(@Param("merchantId") Long merchantId, @Param("status") String status);

    @Select("SELECT COUNT(*) FROM product WHERE deleted = 0 AND merchant_id = #{merchantId} AND audit_status = #{status}")
    long countMerchantProductsByAuditStatus(@Param("merchantId") Long merchantId, @Param("status") String status);

    // Phase 3.5：admin-bff 看板对交易域表的只读统计（交易域已独立为 aolo-trade-service，BFF 只读聚合，设计 §3.3/3.5）

    @Select("SELECT COUNT(*) FROM order_main")
    long countOrders();

    @Select("SELECT COUNT(*) FROM order_main WHERE create_time >= #{start}")
    long countOrdersSince(@Param("start") LocalDateTime start);

    @Select("SELECT COUNT(*) FROM after_sale WHERE status NOT IN ('COMPLETED', 'CANCELLED', 'MERCHANT_REJECTED')")
    long countPendingAfterSales();

    @Select("SELECT COUNT(*) FROM after_sale WHERE merchant_id = #{merchantId} "
            + "AND status NOT IN ('COMPLETED', 'CANCELLED', 'MERCHANT_REJECTED')")
    long countMerchantPendingAfterSales(@Param("merchantId") Long merchantId);

    @Select("SELECT COUNT(*) FROM order_sub WHERE merchant_id = #{merchantId} AND create_time >= #{start}")
    long countMerchantOrdersSince(@Param("merchantId") Long merchantId, @Param("start") LocalDateTime start);

    @Select("SELECT COUNT(*) FROM order_sub WHERE merchant_id = #{merchantId} AND status = #{status}")
    long countMerchantSubOrdersByStatus(@Param("merchantId") Long merchantId, @Param("status") String status);
}
