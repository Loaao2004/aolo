package com.aolo.admin.export.mapper;

import com.aolo.admin.export.mapper.row.SkuSummaryRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * 导出所需的聚合查询。
 */
@Mapper
public interface ExportMapper {

    @Select("SELECT s.product_id AS productId, COUNT(*) AS skuCount, COALESCE(SUM(s.stock), 0) AS stock "
            + "FROM product_sku s JOIN product p ON p.id = s.product_id "
            + "WHERE p.merchant_id = #{merchantId} AND p.deleted = 0 "
            + "GROUP BY s.product_id")
    List<SkuSummaryRow> merchantSkuSummary(@Param("merchantId") Long merchantId);
}
