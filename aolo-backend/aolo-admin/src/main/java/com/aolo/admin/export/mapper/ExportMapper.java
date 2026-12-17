package com.aolo.admin.export.mapper;

import com.aolo.admin.dashboard.mapper.row.CategoryNode;
import com.aolo.admin.export.mapper.row.AfterSaleBriefRow;
import com.aolo.admin.export.mapper.row.AfterSaleExportRow;
import com.aolo.admin.export.mapper.row.OrderItemBriefRow;
import com.aolo.admin.export.mapper.row.OrderSubExportRow;
import com.aolo.admin.export.mapper.row.ProductExportRow;
import com.aolo.admin.export.mapper.row.SettlementExportRow;
import com.aolo.admin.export.mapper.row.SkuSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;

/**
 * 导出所需的聚合/只读查询：
 * - Phase 3.4：商品域迁出后对 product/product_sku/category 的只读聚合由 BFF 承担；
 * - Phase 3.5：交易域迁出后对 order_sub/order_main/order_item/after_sale/settlement_bill/settlement_item 的导出查询
 *   同样为 BFF 只读聚合（交易域写操作归 aolo-trade-service，口径与拆分前 MyBatis-Plus 查询保持一致）。
 */
@Mapper
public interface ExportMapper {

    @Select("SELECT s.product_id AS productId, COUNT(*) AS skuCount, COALESCE(SUM(s.stock), 0) AS stock "
            + "FROM product_sku s JOIN product p ON p.id = s.product_id "
            + "WHERE p.merchant_id = #{merchantId} AND p.deleted = 0 "
            + "GROUP BY s.product_id")
    List<SkuSummaryRow> merchantSkuSummary(@Param("merchantId") Long merchantId);

    @Select("<script>"
            + "SELECT id AS productId, name, category_id AS categoryId, min_price AS minPrice, "
            + "sale_status AS saleStatus, audit_status AS auditStatus, update_time AS updateTime "
            + "FROM product WHERE deleted = 0 AND merchant_id = #{merchantId} "
            + "<if test=\"saleStatus != null and saleStatus != ''\"> AND sale_status = #{saleStatus}</if> "
            + "<if test=\"auditStatus != null and auditStatus != ''\"> AND audit_status = #{auditStatus}</if> "
            + "<if test=\"keyword != null and keyword != ''\"> AND name LIKE CONCAT('%', #{keyword}, '%')</if> "
            + "ORDER BY update_time DESC LIMIT #{limit}"
            + "</script>")
    List<ProductExportRow> merchantProducts(@Param("merchantId") Long merchantId,
                                            @Param("saleStatus") String saleStatus,
                                            @Param("auditStatus") String auditStatus,
                                            @Param("keyword") String keyword,
                                            @Param("limit") int limit);

    @Select("SELECT id, parent_id AS parentId, name FROM category WHERE deleted = 0")
    List<CategoryNode> listCategories();

    // Phase 3.5：交易域导出只读查询（订单 / 订单项 / 售后 / 对账单）

    @Select("<script>"
            + "SELECT os.id AS id, os.sub_order_no AS subOrderNo, om.order_no AS orderNo, "
            + "om.receiver_name AS receiverName, os.pay_amount AS payAmount, os.status AS status, "
            + "os.create_time AS createTime "
            + "FROM order_sub os LEFT JOIN order_main om ON om.id = os.main_order_id "
            + "WHERE os.merchant_id = #{merchantId} "
            + "<if test=\"status != null and status != ''\"> AND os.status = #{status}</if> "
            + "<if test=\"keyword != null and keyword != ''\"> AND os.sub_order_no LIKE CONCAT('%', #{keyword}, '%')</if> "
            + "<if test=\"start != null\"> AND os.create_time &gt;= #{start}</if> "
            + "<if test=\"end != null\"> AND os.create_time &lt; #{end}</if> "
            + "ORDER BY os.create_time DESC LIMIT #{limit}"
            + "</script>")
    List<OrderSubExportRow> merchantOrderSubs(@Param("merchantId") Long merchantId,
                                              @Param("status") String status,
                                              @Param("keyword") String keyword,
                                              @Param("start") LocalDateTime start,
                                              @Param("end") LocalDateTime end,
                                              @Param("limit") int limit);

    @Select("<script>"
            + "SELECT order_sub_id AS orderSubId, product_name AS productName, sku_spec AS skuSpec, "
            + "quantity AS quantity FROM order_item WHERE order_sub_id IN "
            + "<foreach collection=\"subIds\" item=\"subId\" open=\"(\" separator=\",\" close=\")\">#{subId}</foreach> "
            + "ORDER BY id ASC"
            + "</script>")
    List<OrderItemBriefRow> orderItemsBySubIds(@Param("subIds") Collection<Long> subIds);

    @Select("<script>"
            + "SELECT sub_order_id AS orderSubId, status AS status FROM after_sale WHERE sub_order_id IN "
            + "<foreach collection=\"subIds\" item=\"subId\" open=\"(\" separator=\",\" close=\")\">#{subId}</foreach> "
            + "ORDER BY id DESC"
            + "</script>")
    List<AfterSaleBriefRow> afterSalesBySubIds(@Param("subIds") Collection<Long> subIds);

    @Select("<script>"
            + "SELECT after_sale_no AS afterSaleNo, type AS type, status AS status, order_no AS orderNo, "
            + "sub_order_no AS subOrderNo, sub_order_id AS subOrderId, refund_amount AS refundAmount, "
            + "reason AS reason, create_time AS createTime FROM after_sale WHERE merchant_id = #{merchantId} "
            + "<if test=\"status != null and status != ''\"> AND status = #{status}</if> "
            + "<if test=\"keyword != null and keyword != ''\"> AND (after_sale_no LIKE CONCAT('%', #{keyword}, '%') "
            + "OR sub_order_no LIKE CONCAT('%', #{keyword}, '%') OR order_no LIKE CONCAT('%', #{keyword}, '%'))</if> "
            + "ORDER BY create_time DESC LIMIT #{limit}"
            + "</script>")
    List<AfterSaleExportRow> merchantAfterSales(@Param("merchantId") Long merchantId,
                                                @Param("status") String status,
                                                @Param("keyword") String keyword,
                                                @Param("limit") int limit);

    @Select("<script>"
            + "SELECT b.bill_no AS billNo, b.period_start AS periodStart, b.period_end AS periodEnd, "
            + "b.status AS billStatus, i.order_sub_no AS orderSubNo, i.order_amount AS orderAmount, "
            + "i.commission_amount AS commissionAmount, i.settlement_amount AS settlementAmount "
            + "FROM settlement_bill b JOIN settlement_item i ON i.bill_id = b.id "
            + "WHERE b.merchant_id = #{merchantId} "
            + "<if test=\"periodStart != null\"> AND b.period_start &gt;= #{periodStart}</if> "
            + "<if test=\"periodEnd != null\"> AND b.period_end &lt;= #{periodEnd}</if> "
            + "ORDER BY b.id ASC, i.id ASC"
            + "</script>")
    List<SettlementExportRow> merchantSettlementRows(@Param("merchantId") Long merchantId,
                                                     @Param("periodStart") LocalDate periodStart,
                                                     @Param("periodEnd") LocalDate periodEnd);
}
