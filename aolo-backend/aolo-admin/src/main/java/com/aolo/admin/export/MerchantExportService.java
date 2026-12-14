package com.aolo.admin.export;

import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.admin.dashboard.mapper.DashboardMapper;
import com.aolo.admin.dashboard.service.DashboardService;
import com.aolo.admin.dashboard.vo.DailyStatVO;
import com.aolo.admin.export.mapper.ExportMapper;
import com.aolo.admin.export.mapper.row.SkuSummaryRow;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.category.entity.Category;
import com.aolo.product.category.mapper.CategoryMapper;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.trade.aftersale.constant.AfterSaleStatus;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.order.entity.OrderItem;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderItemMapper;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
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
 */
@Service
public class MerchantExportService {

    private static final int MAX_ROWS = 10000;
    private static final DateTimeFormatter TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    private final MerchantAccessService merchantAccessService;
    private final OrderSubMapper orderSubMapper;
    private final OrderMainMapper orderMainMapper;
    private final OrderItemMapper orderItemMapper;
    private final AfterSaleMapper afterSaleMapper;
    private final ProductMapper productMapper;
    private final CategoryMapper categoryMapper;
    private final ExportMapper exportMapper;
    private final DashboardMapper dashboardMapper;
    private final DashboardService dashboardService;

    public MerchantExportService(MerchantAccessService merchantAccessService,
                                 OrderSubMapper orderSubMapper,
                                 OrderMainMapper orderMainMapper,
                                 OrderItemMapper orderItemMapper,
                                 AfterSaleMapper afterSaleMapper,
                                 ProductMapper productMapper,
                                 CategoryMapper categoryMapper,
                                 ExportMapper exportMapper,
                                 DashboardMapper dashboardMapper,
                                 DashboardService dashboardService) {
        this.merchantAccessService = merchantAccessService;
        this.orderSubMapper = orderSubMapper;
        this.orderMainMapper = orderMainMapper;
        this.orderItemMapper = orderItemMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.productMapper = productMapper;
        this.categoryMapper = categoryMapper;
        this.exportMapper = exportMapper;
        this.dashboardMapper = dashboardMapper;
        this.dashboardService = dashboardService;
    }

    public void exportOrders(Long merchantUserId, String status, String keyword,
                             String startTime, String endTime, HttpServletResponse response) throws IOException {
        Long merchantId = merchantId(merchantUserId);
        LambdaQueryWrapper<OrderSub> wrapper = new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMerchantId, merchantId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(OrderSub::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(OrderSub::getSubOrderNo, keyword);
        }
        LocalDateTime start = TimeParams.parse(startTime, false);
        LocalDateTime end = TimeParams.parse(endTime, true);
        if (start != null) {
            wrapper.ge(OrderSub::getCreateTime, start);
        }
        if (end != null) {
            wrapper.lt(OrderSub::getCreateTime, end);
        }
        wrapper.orderByDesc(OrderSub::getCreateTime);

        Page<OrderSub> page = orderSubMapper.selectPage(new Page<>(1, MAX_ROWS + 1L), wrapper);
        List<OrderSub> subs = page.getRecords();
        checkLimit(subs.size());

        Map<Long, OrderMain> mains = subs.isEmpty() ? Map.of()
                : orderMainMapper.selectBatchIds(subs.stream().map(OrderSub::getMainOrderId).collect(Collectors.toSet()))
                .stream().collect(Collectors.toMap(OrderMain::getId, Function.identity()));
        Set<Long> subIds = subs.stream().map(OrderSub::getId).collect(Collectors.toSet());
        Map<Long, List<OrderItem>> itemsBySub = subIds.isEmpty() ? Map.of()
                : orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .in(OrderItem::getOrderSubId, subIds).orderByAsc(OrderItem::getId))
                .stream().collect(Collectors.groupingBy(OrderItem::getOrderSubId));
        Map<Long, AfterSale> afterSales = latestAfterSales(subIds);

        List<Object[]> rows = new ArrayList<>();
        for (OrderSub sub : subs) {
            OrderMain main = mains.get(sub.getMainOrderId());
            AfterSale afterSale = afterSales.get(sub.getId());
            String buyer = main == null ? "" : nullToEmpty(main.getReceiverName());
            List<OrderItem> items = itemsBySub.getOrDefault(sub.getId(), List.of());
            if (items.isEmpty()) {
                rows.add(new Object[]{sub.getSubOrderNo(), main == null ? "" : main.getOrderNo(),
                        "", "", 0, buyer, sub.getPayAmount(), orderStatusLabel(sub.getStatus()),
                        format(sub.getCreateTime()), afterSale == null ? "无" : afterSaleStatusLabel(afterSale.getStatus())});
                continue;
            }
            for (OrderItem item : items) {
                rows.add(new Object[]{sub.getSubOrderNo(), main == null ? "" : main.getOrderNo(),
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
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<Product>()
                .eq(Product::getMerchantId, merchantId);
        if (StringUtils.hasText(saleStatus)) {
            wrapper.eq(Product::getSaleStatus, saleStatus);
        }
        if (StringUtils.hasText(auditStatus)) {
            wrapper.eq(Product::getAuditStatus, auditStatus);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(Product::getName, keyword);
        }
        wrapper.orderByDesc(Product::getUpdateTime);

        Page<Product> page = productMapper.selectPage(new Page<>(1, MAX_ROWS + 1L), wrapper);
        List<Product> products = page.getRecords();
        checkLimit(products.size());

        Map<Long, Category> categories = loadCategories();
        Map<Long, SkuSummaryRow> skuMap = exportMapper.merchantSkuSummary(merchantId).stream()
                .collect(Collectors.toMap(SkuSummaryRow::getProductId, Function.identity(), (a, b) -> a));

        List<Object[]> rows = new ArrayList<>();
        for (Product product : products) {
            SkuSummaryRow sku = skuMap.get(product.getId());
            rows.add(new Object[]{product.getId(), product.getName(), topCategoryName(product.getCategoryId(), categories),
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
        LambdaQueryWrapper<AfterSale> wrapper = new LambdaQueryWrapper<AfterSale>()
                .eq(AfterSale::getMerchantId, merchantId);
        if (StringUtils.hasText(status)) {
            wrapper.eq(AfterSale::getStatus, status);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(AfterSale::getAfterSaleNo, keyword)
                    .or().like(AfterSale::getSubOrderNo, keyword)
                    .or().like(AfterSale::getOrderNo, keyword));
        }
        wrapper.orderByDesc(AfterSale::getCreateTime);

        Page<AfterSale> page = afterSaleMapper.selectPage(new Page<>(1, MAX_ROWS + 1L), wrapper);
        List<AfterSale> afterSales = page.getRecords();
        checkLimit(afterSales.size());

        Set<Long> subIds = afterSales.stream().map(AfterSale::getSubOrderId)
                .filter(java.util.Objects::nonNull).collect(Collectors.toSet());
        Map<Long, List<OrderItem>> itemsBySub = subIds.isEmpty() ? Map.of()
                : orderItemMapper.selectList(new LambdaQueryWrapper<OrderItem>()
                .in(OrderItem::getOrderSubId, subIds).orderByAsc(OrderItem::getId))
                .stream().collect(Collectors.groupingBy(OrderItem::getOrderSubId));

        List<Object[]> rows = new ArrayList<>();
        for (AfterSale afterSale : afterSales) {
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

    private Map<Long, AfterSale> latestAfterSales(Set<Long> subIds) {
        if (subIds.isEmpty()) {
            return Map.of();
        }
        List<AfterSale> list = afterSaleMapper.selectList(new LambdaQueryWrapper<AfterSale>()
                .in(AfterSale::getSubOrderId, subIds)
                .orderByDesc(AfterSale::getId));
        Map<Long, AfterSale> latest = new HashMap<>();
        for (AfterSale afterSale : list) {
            latest.putIfAbsent(afterSale.getSubOrderId(), afterSale);
        }
        return latest;
    }

    private Map<Long, Category> loadCategories() {
        Map<Long, Category> categories = new LinkedHashMap<>();
        for (Category category : categoryMapper.selectList(null)) {
            categories.put(category.getId(), category);
        }
        return categories;
    }

    private String topCategoryName(Long categoryId, Map<Long, Category> categories) {
        Category current = categories.get(categoryId);
        int guard = 0;
        while (current != null && current.getParentId() != null && current.getParentId() != 0 && guard++ < 10) {
            Category parent = categories.get(current.getParentId());
            if (parent == null) {
                break;
            }
            current = parent;
        }
        return current == null || current.getName() == null ? "未分类" : current.getName();
    }

    private String productSummary(List<OrderItem> items) {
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
        return merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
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
            case AfterSaleStatus.PENDING_MERCHANT -> "待商家处理";
            case AfterSaleStatus.WAIT_BUYER_RETURN -> "待买家退货";
            case AfterSaleStatus.BUYER_RETURNED -> "买家已退货";
            case AfterSaleStatus.MERCHANT_RECEIVED -> "商家已收货";
            case AfterSaleStatus.REFUNDING -> "退款中";
            case AfterSaleStatus.REFUND_FAILED -> "退款失败";
            case AfterSaleStatus.COMPLETED -> "已完成";
            case AfterSaleStatus.MERCHANT_REJECTED -> "商家已拒绝";
            case AfterSaleStatus.PLATFORM_PENDING -> "平台介入中";
            case AfterSaleStatus.PLATFORM_REJECTED -> "平台已驳回";
            case AfterSaleStatus.CANCELLED -> "已取消";
            default -> status;
        };
    }

    private String afterSaleTypeLabel(String type) {
        if (type == null) {
            return "";
        }
        return switch (type) {
            case AfterSaleStatus.TYPE_REFUND_ONLY -> "仅退款";
            case AfterSaleStatus.TYPE_RETURN_REFUND -> "退货退款";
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
