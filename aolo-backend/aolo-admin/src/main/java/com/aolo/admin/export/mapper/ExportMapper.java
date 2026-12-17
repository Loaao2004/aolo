package com.aolo.admin.export.mapper;

import com.aolo.admin.dashboard.mapper.row.CategoryNode;
import com.aolo.admin.export.mapper.row.ProductExportRow;
import com.aolo.admin.export.mapper.row.SkuSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 导出所需的聚合/只读查询（Phase 3.4：商品域迁出后对 product/product_sku/category 的只读聚合由 BFF 承担）。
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
}
