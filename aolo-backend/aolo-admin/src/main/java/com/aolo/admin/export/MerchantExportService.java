package com.aolo.admin.export;

import com.aolo.admin.dashboard.mapper.DashboardMapper;
import com.aolo.admin.dashboard.mapper.row.CategoryNode;
import com.aolo.admin.dashboard.service.DashboardService;
import com.aolo.admin.dashboard.vo.DailyStatVO;
import com.aolo.admin.export.mapper.ExportMapper;
import com.aolo.admin.export.mapper.row.AfterSaleBriefRow;
import com.aolo.admin.export.mapper.row.AfterSaleExportRow;
import com.aolo.admin.export.mapper.row.OrderItemBriefRow;
import com.aolo.admin.export.mapper.row.OrderSubExportRow;
import com.aolo.admin.export.mapper.row.ProductExportRow;
import com.aolo.admin.export.mapper.row.SkuSummaryRow;
import com.aolo.client.account.AccountInternalClient;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商家端 Excel 导出（订单 / 商品 / 售后 / 看板）。
 * Phase 3.5：交易域/商品域迁出后，订单、售后、商品等导出数据均由 BFF 只读 SQL 聚合（ExportMapper），
 * 商家身份校验经账户服务内部 API，导出字段与口径与拆分前保持一致。
 */
@Service
public class MerchantExportService {

    private static final int MAX_ROWS = 10000;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final AccountInternalClient accountInternalClient;
    private final ExportMapper exportMapper;
    private final DashboardMapper dashboardMapper;
    private final DashboardService dashboardService;

    public MerchantExportService(AccountInternalClient accountInternalClient,
                                 ExportMapper exportMapper,
                                 DashboardMapper dashboardMapper,
                                 DashboardService dashboardService) {
        this.accountInternalClient = accountInternalClient;
        this.exportMapper = exportMapper;
        this.dashboardMapper = dashboardMapper;
        this.dashboardService = dashboardService;
    }

    public void exportOrders(Long merchantUserId, String status, String keyword,
                             String startTime, String endTime, HttpServletResponse response) throws IOException {
        Long merchantId = merchantId(merchantUserId);
        LocalDateTime start = TimeParams.parse(startTime, false);
        LocalDateTime end = TimeParams.parse(endTime, true);

        List<OrderSubExportRow> subs = exportMapper.merchantOrderSubs(merchantId,
                StringUtils.hasText(status) ? status : null,
                StringUtils.hasText(keyword) ? keyword : null,
                start, end, MAX_ROWS + 1);
        checkLimit(subs.size());

        Set<Long> subIds = subs.stream().map(OrderSubExportRow::getId).collect(Collectors.toSet());
        Map<Long, List<OrderItemBriefRow>> itemsBySub = loadOrderItems(subIds);
        Map<Long, AfterSaleBriefRow> afterSales = latestAfterSales(subIds);

        List<Object[]> rows = new ArrayList<>();
        for (OrderSubExportRow sub : subs) {
            String buyer = nullToEmpty(sub.getReceiverName());
            AfterSaleBriefRow afterSale = afterSales.get(sub.getId());
            List<OrderItemBriefRow> items = itemsBySub.getOrDefault(sub.getId(), List.of());
            if (items.isEmpty()) {
                rows.add(new Object[]{sub.getSubOrderNo(), nullToEmpty(sub.getOrderNo()),
                        "", "", 0, buyer, sub.getPayAmount(), orderStatusLabel(sub.getStatus()),
                        format(sub.getCreateTime()), afterSale == null ? "无" : afterSaleStatusLabel(afterSale.getStatus())});
                continue;
            }
            for (OrderItemBriefRow item : items) {
                rows.add(new Object[]{sub.getSubOrderNo(), nullToEmpty(sub.getOrderNo()),
                        item.getProductName(), nullToEmpty(item.getSkuSpec()), item.getQuantity(), buyer,
                        sub.getPayAmount(), orderStatusLabel(sub.getStatus()), format(sub.getCreateTime()),
                        afterSale == null ? "无" : afterSaleStatusLabel(afterSale.getStatus())});
            }
        }

        String[] headers = {"子订单号", "主订单号", "商品", "规格", "数量", "买家", "实付金额(元)", "子订单状态", "下单时间", "售后状态"};
        XSSFWorkbook workbook = ExcelSupport.createWorkbook();
        ExcelSupport.writeSheet(workbook, "订单明细", headers, rows);
        ExcelSupport.write(response, workbook, "商家订单");
    }

    public void exportProducts(Long merchantUserId, String saleStatus, String auditStatus, String keyword,
                               HttpServletResponse response) throws IOException {
        Long merchantId = merchantId(merchantUserId);
        List<ProductExportRow> products = exportMapper.merchantProducts(merchantId,
                StringUtils.hasText(saleStatus) ? saleStatus : null,
                StringUtils.hasText(auditStatus) ? auditStatus : null,
                StringUtils.hasText(keyword) ? keyword : null,
                MAX_ROWS + 1);
        checkLimit(products.size());

        Map<Long, CategoryNode> categories = loadCategories();
        Map<Long, SkuSummaryRow> skuMap = exportMapper.merchantSkuSummary(merchantId).stream()
                .collect(Collectors.toMap(SkuSummaryRow::getProductId, Function.identity(), (a, b) -> a));

        List<Object[]> rows = new ArrayList<>();
        for (ProductExportRow product : products) {
            SkuSummaryRow sku = skuMap.get(product.getProductId());
            rows.add(new Object[]{product.getProductId(), product.getName(),
                    topCategoryName(product.getCategoryId(), categories),
                    product.getMinPrice(), sku == null ? 0L : sku.getSkuCount(), sku == null ? 0L : sku.getStock(),
                    saleStatusLabel(product.getSaleStatus()), auditStatusLabel(product.getAuditStatus()),
                    format(product.getUpdateTime())});
        }

        String[] headers = {"商品ID", "商品名称", "一级分类", "价格(元)", "SKU数", "库存", "销售状态", "审核状态", "更新时间"};
        XSSFWorkbook workbook = ExcelSupport.createWorkbook();
        ExcelSupport.writeSheet(workbook, "商品列表", headers, rows);
        ExcelSupport.write(response, workbook, "商家商品");
    }

    public void exportAfterSales(Long merchantUserId, String status, String keyword,
                                 HttpServletResponse response) throws IOException {
        Long merchantId = merchantId(merchantUserId);
        List<AfterSaleExportRow> afterSales = exportMapper.merchantAfterSales(merchantId,
                StringUtils.hasText(status) ? status : null,
                StringUtils.hasText(keyword) ? keyword : null,
                MAX_ROWS + 1);
        checkLimit(afterSales.size());

        Set<Long> subIds = afterSales.stream().map(AfterSaleExportRow::getSubOrderId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, List<OrderItemBriefRow>> itemsBySub = loadOrderItems(subIds);

        List<Object[]> rows = new ArrayList<>();
        for (AfterSaleExportRow afterSale : afterSales) {
            rows.add(new Object[]{afterSale.getAfterSaleNo(), afterSaleTypeLabel(afterSale.getType()),
                    afterSaleStatusLabel(afterSale.getStatus()), afterSale.getOrderNo(), afterSale.getSubOrderNo(),
                    productSummary(itemsBySub.get(afterSale.getSubOrderId())), afterSale.getRefundAmount(),
                    nullToEmpty(afterSale.getReason()), format(afterSale.getCreateTime())});
        }

        String[] headers = {"售后单号", "售后类型", "售后状态", "主订单号", "子订单号", "商品", "退款金额(元)", "售后原因", "申请时间"};
        XSSFWorkbook workbook = ExcelSupport.createWorkbook();
        ExcelSupport.writeSheet(workbook, "售后列表", headers, rows);
        ExcelSupport.write(response, workbook, "商家售后");
    }

    public void exportDashboard(Long merchantUserId, Integer days, HttpServletResponse response) throws IOException {
        Long merchantId = merchantId(merchantUserId);
        int range = dashboardService.normalizeDays(days);
        LocalDateTime start = LocalDate.now().minusDays(range - 1L).atStartOfDay();
        List<DailyStatVO> trend = dashboardService.fillTrendDays(
                dashboardMapper.merchantTrend(merchantId, start), LocalDate.now(), range);

        List<Object[]> rows = new ArrayList<>();
        for (DailyStatVO item : trend) {
            rows.add(new Object[]{item.getStatDate(), item.getSalesAmount(), item.getOrderCount()});
        }

        String[] headers = {"日期", "销售额(元)", "订单数"};
        XSSFWorkbook workbook = ExcelSupport.createWorkbook();
        ExcelSupport.writeSheet(workbook, "经营日报", headers, rows);
        ExcelSupport.write(response, workbook, "商家经营日报");
    }

    private Map<Long, List<OrderItemBriefRow>> loadOrderItems(Set<Long> subIds) {
        if (subIds.isEmpty()) {
            return Map.of();
        }
        return exportMapper.orderItemsBySubIds(subIds).stream()
                .collect(Collectors.groupingBy(OrderItemBriefRow::getOrderSubId));
    }

    private Map<Long, AfterSaleBriefRow> latestAfterSales(Set<Long> subIds) {
        if (subIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AfterSaleBriefRow> latest = new HashMap<>();
        for (AfterSaleBriefRow row : exportMapper.afterSalesBySubIds(subIds)) {
            latest.putIfAbsent(row.getOrderSubId(), row);
        }
        return latest;
    }

    private Map<Long, CategoryNode> loadCategories() {
        Map<Long, CategoryNode> categories = new LinkedHashMap<>();
        for (CategoryNode category : exportMapper.listCategories()) {
            categories.put(category.getId(), category);
        }
        return categories;
    }

    private String topCategoryName(Long categoryId, Map<Long, CategoryNode> categories) {
        CategoryNode current = categories.get(categoryId);
        int guard = 0;
        while (current != null && current.getParentId() != null && current.getParentId() != 0 && guard++ < 10) {
            CategoryNode parent = categories.get(current.getParentId());
            if (parent == null) {
                break;
            }
            current = parent;
        }
        return current == null || current.getName() == null ? "未分类" : current.getName();
    }

    private String productSummary(List<OrderItemBriefRow> items) {
        if (items == null || items.isEmpty()) {
            return "";
        }
        String first = nullToEmpty(items.get(0).getProductName());
        return items.size() == 1 ? first : first + " 等" + items.size() + "件";
    }

    private void checkLimit(int size) {
        if (size > MAX_ROWS) {
            throw new BizException(ErrorCode.BAD_REQUEST, "导出数据超过 1 万行，请缩小筛选范围");
        }
    }

    private Long merchantId(Long merchantUserId) {
        return accountInternalClient.requireActiveMerchantUser(merchantUserId).getMerchantId();
    }

    private String format(LocalDateTime time) {
        return time == null ? "" : time.format(TIME_FORMAT);
    }

    private String nullToEmpty(String value) {
        return value == null ? "" : value;
    }

    private String orderStatusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PENDING_PAY" -> "待付款";
            case "TO_SHIP" -> "待发货";
            case "SHIPPED" -> "已发货";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    private String afterSaleStatusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PENDING_MERCHANT" -> "待商家处理";
            case "WAIT_BUYER_RETURN" -> "待买家退货";
            case "BUYER_RETURNED" -> "买家已退货";
            case "MERCHANT_RECEIVED" -> "商家已收货";
            case "REFUNDING" -> "退款中";
            case "REFUND_FAILED" -> "退款失败";
            case "COMPLETED" -> "已完成";
            case "MERCHANT_REJECTED" -> "商家已拒绝";
            case "PLATFORM_PENDING" -> "平台介入中";
            case "PLATFORM_REJECTED" -> "平台已驳回";
            case "CANCELLED" -> "已取消";
            default -> status;
        };
    }

    private String afterSaleTypeLabel(String type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case "REFUND_ONLY" -> "仅退款";
            case "RETURN_REFUND" -> "退货退款";
            default -> type;
        };
    }

    private String saleStatusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "ON_SALE" -> "在售";
            case "OFF_SHELF" -> "已下架";
            default -> status;
        };
    }

    private String auditStatusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "DRAFT" -> "草稿";
            case "PENDING" -> "待审核";
            case "APPROVED" -> "已通过";
            case "REJECTED" -> "已驳回";
            default -> status;
        };
    }
}
