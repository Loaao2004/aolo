package com.aolo.admin.dashboard.service;

import com.aolo.account.merchant.entity.MerchantApply;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantApplyMapper;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.admin.dashboard.mapper.DashboardMapper;
import com.aolo.admin.dashboard.mapper.row.CategoryAmountRow;
import com.aolo.admin.dashboard.mapper.row.StatusCountRow;
import com.aolo.admin.dashboard.vo.CategoryShareItemVO;
import com.aolo.admin.dashboard.vo.CategoryShareVO;
import com.aolo.admin.dashboard.vo.DailyStatVO;
import com.aolo.admin.dashboard.vo.DistributionItemVO;
import com.aolo.admin.dashboard.vo.DistributionVO;
import com.aolo.admin.dashboard.vo.MerchantDashboardVO;
import com.aolo.admin.dashboard.vo.PlatformDashboardVO;
import com.aolo.product.category.entity.Category;
import com.aolo.product.category.mapper.CategoryMapper;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/**
 * 平台/商家数据看板。
 */
@Service
public class DashboardService {

    private static final Set<String> AFTER_SALE_FINAL_STATUS =
            Set.of("COMPLETED", "CANCELLED", "MERCHANT_REJECTED");

    private final MerchantMapper merchantMapper;
    private final MerchantApplyMapper merchantApplyMapper;
    private final ProductMapper productMapper;
    private final OrderMainMapper orderMainMapper;
    private final OrderSubMapper orderSubMapper;
    private final AfterSaleMapper afterSaleMapper;
    private final DashboardMapper dashboardMapper;
    private final MerchantAccessService merchantAccessService;
    private final CategoryMapper categoryMapper;

    public DashboardService(MerchantMapper merchantMapper,
                            MerchantApplyMapper merchantApplyMapper,
                            ProductMapper productMapper,
                            OrderMainMapper orderMainMapper,
                            OrderSubMapper orderSubMapper,
                            AfterSaleMapper afterSaleMapper,
                            DashboardMapper dashboardMapper,
                            MerchantAccessService merchantAccessService,
                            CategoryMapper categoryMapper) {
        this.merchantMapper = merchantMapper;
        this.merchantApplyMapper = merchantApplyMapper;
        this.productMapper = productMapper;
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.dashboardMapper = dashboardMapper;
        this.merchantAccessService = merchantAccessService;
        this.categoryMapper = categoryMapper;
    }

    public PlatformDashboardVO platformOverview() {
        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        LocalDateTime trendStart = today.minusDays(6).atStartOfDay();

        PlatformDashboardVO vo = new PlatformDashboardVO();
        vo.setMerchantTotal(count(merchantMapper.selectCount(null)));
        vo.setMerchantApproved(count(merchantMapper.selectCount(
                new LambdaQueryWrapper<com.aolo.account.merchant.entity.Merchant>()
                        .eq(com.aolo.account.merchant.entity.Merchant::getStatus, "APPROVED"))));
        vo.setMerchantDisabled(count(merchantMapper.selectCount(
                new LambdaQueryWrapper<com.aolo.account.merchant.entity.Merchant>()
                        .eq(com.aolo.account.merchant.entity.Merchant::getStatus, "DISABLED"))));
        vo.setMerchantPending(count(merchantApplyMapper.selectCount(
                new LambdaQueryWrapper<MerchantApply>().eq(MerchantApply::getStatus, "PENDING"))));

        vo.setProductTotal(count(productMapper.selectCount(null)));
        vo.setProductOnSale(count(productMapper.selectCount(
                new LambdaQueryWrapper<Product>().eq(Product::getSaleStatus, "ON_SALE"))));
        vo.setProductPendingAudit(count(productMapper.selectCount(
                new LambdaQueryWrapper<Product>().eq(Product::getAuditStatus, "PENDING"))));

        vo.setOrderTotal(count(orderMainMapper.selectCount(null)));
        vo.setOrderToday(count(orderMainMapper.selectCount(
                new LambdaQueryWrapper<OrderMain>().ge(OrderMain::getCreateTime, todayStart))));
        vo.setSalesTotal(dashboardMapper.sumPlatformSales());
        vo.setSalesToday(dashboardMapper.sumPlatformSalesBetween(todayStart, tomorrowStart));

        vo.setAfterSalePending(count(afterSaleMapper.selectCount(
                new LambdaQueryWrapper<AfterSale>().notIn(AfterSale::getStatus, AFTER_SALE_FINAL_STATUS))));
        vo.setTrend(fillTrend(dashboardMapper.platformTrend(trendStart), today));
        return vo;
    }

    public MerchantDashboardVO merchantOverview(Long merchantUserId) {
        MerchantUser user = merchantAccessService.requireActiveUser(merchantUserId);
        Long merchantId = user.getMerchantId();

        LocalDate today = LocalDate.now();
        LocalDateTime todayStart = today.atStartOfDay();
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        LocalDateTime trendStart = today.minusDays(6).atStartOfDay();

        MerchantDashboardVO vo = new MerchantDashboardVO();
        vo.setProductTotal(count(productMapper.selectCount(
                new LambdaQueryWrapper<Product>().eq(Product::getMerchantId, merchantId))));
        vo.setProductOnSale(count(productMapper.selectCount(
                new LambdaQueryWrapper<Product>()
                        .eq(Product::getMerchantId, merchantId)
                        .eq(Product::getSaleStatus, "ON_SALE"))));
        vo.setProductPendingAudit(count(productMapper.selectCount(
                new LambdaQueryWrapper<Product>()
                        .eq(Product::getMerchantId, merchantId)
                        .eq(Product::getAuditStatus, "PENDING"))));

        vo.setOrderToday(count(orderSubMapper.selectCount(
                new LambdaQueryWrapper<OrderSub>()
                        .eq(OrderSub::getMerchantId, merchantId)
                        .ge(OrderSub::getCreateTime, todayStart))));
        vo.setOrderToShip(countBySubStatus(merchantId, "TO_SHIP"));
        vo.setOrderShipped(countBySubStatus(merchantId, "SHIPPED"));
        vo.setOrderCompleted(countBySubStatus(merchantId, "COMPLETED"));
        vo.setSalesTotal(dashboardMapper.sumMerchantSales(merchantId));
        vo.setSalesToday(dashboardMapper.sumMerchantSalesBetween(merchantId, todayStart, tomorrowStart));

        vo.setAfterSalePending(count(afterSaleMapper.selectCount(
                new LambdaQueryWrapper<AfterSale>()
                        .eq(AfterSale::getMerchantId, merchantId)
                        .notIn(AfterSale::getStatus, AFTER_SALE_FINAL_STATUS))));

        vo.setCommissionTotal(dashboardMapper.sumMerchantCommission(merchantId));
        vo.setCommissionSettled(dashboardMapper.sumMerchantSettledCommission(merchantId));
        vo.setTrend(fillTrend(dashboardMapper.merchantTrend(merchantId, trendStart), today));
        return vo;
    }

    /**
     * 商家看板构成：一级分类销售占比 / 订单状态分布。
     */
    public DistributionVO merchantDistribution(Long merchantUserId, Integer days, String dimension) {
        Long merchantId = merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
        int range = normalizeDays(days);
        String dim = StringUtils.hasText(dimension) ? dimension.trim().toUpperCase() : "CATEGORY";
        if (!"CATEGORY".equals(dim) && !"ORDER_STATUS".equals(dim)) {
            dim = "CATEGORY";
        }
        LocalDateTime start = LocalDate.now().minusDays(range - 1L).atStartOfDay();
        DistributionVO vo = new DistributionVO();
        vo.setDimension(dim);
        vo.setDays(range);

        if ("ORDER_STATUS".equals(dim)) {
            List<StatusCountRow> rows = dashboardMapper.merchantStatusCount(merchantId, start);
            BigDecimal total = BigDecimal.ZERO;
            for (StatusCountRow row : rows) {
                total = total.add(BigDecimal.valueOf(row.getCnt() == null ? 0 : row.getCnt()));
            }
            List<DistributionItemVO> items = new ArrayList<>();
            for (StatusCountRow row : rows) {
                BigDecimal cnt = BigDecimal.valueOf(row.getCnt() == null ? 0 : row.getCnt());
                DistributionItemVO item = new DistributionItemVO();
                item.setKey(row.getStatus());
                item.setName(orderStatusLabel(row.getStatus()));
                item.setAmount(cnt);
                item.setRatio(percent(cnt, total));
                items.add(item);
            }
            items.sort(Comparator.comparing(DistributionItemVO::getAmount).reversed());
            vo.setTotalAmount(total);
            vo.setItems(items);
            return vo;
        }

        Map<Long, Category> categories = loadCategories();
        Map<Long, BigDecimal> sums = aggregateTopCategory(
                dashboardMapper.merchantCategoryAmount(merchantId, start), categories);
        BigDecimal total = sums.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        List<DistributionItemVO> items = new ArrayList<>();
        for (Map.Entry<Long, BigDecimal> entry : sums.entrySet()) {
            DistributionItemVO item = new DistributionItemVO();
            item.setKey(entry.getKey());
            item.setName(categoryName(entry.getKey(), categories));
            item.setAmount(entry.getValue().setScale(2, RoundingMode.HALF_UP));
            item.setRatio(percent(entry.getValue(), total));
            items.add(item);
        }
        items.sort(Comparator.comparing(DistributionItemVO::getAmount).reversed());
        vo.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
        vo.setItems(items);
        return vo;
    }

    /**
     * 平台看板一级类目销售占比（近 7 天 / 近 30 天 / 本月）。
     */
    public CategoryShareVO platformCategoryShare(String range) {
        String key = normalizeRange(range);
        LocalDateTime start = rangeStart(key);
        Map<Long, Category> categories = loadCategories();
        Map<Long, BigDecimal> sums = aggregateTopCategory(
                dashboardMapper.platformCategoryAmount(start), categories);
        BigDecimal total = sums.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);

        List<CategoryShareItemVO> items = new ArrayList<>();
        BigDecimal percentSum = BigDecimal.ZERO;
        for (Map.Entry<Long, BigDecimal> entry : sums.entrySet()) {
            CategoryShareItemVO item = new CategoryShareItemVO();
            item.setCategoryId(entry.getKey());
            item.setName(categoryName(entry.getKey(), categories));
            item.setAmount(entry.getValue().setScale(2, RoundingMode.HALF_UP));
            item.setPercent(percent(entry.getValue(), total));
            percentSum = percentSum.add(item.getPercent());
            items.add(item);
        }
        items.sort(Comparator.comparing(CategoryShareItemVO::getAmount).reversed());
        if (!items.isEmpty()) {
            BigDecimal diff = BigDecimal.valueOf(100).subtract(percentSum);
            if (diff.compareTo(BigDecimal.ZERO) != 0) {
                CategoryShareItemVO first = items.get(0);
                first.setPercent(first.getPercent().add(diff));
            }
        }
        CategoryShareVO vo = new CategoryShareVO();
        vo.setRange(key);
        vo.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
        vo.setItems(items);
        return vo;
    }

    public int normalizeDays(Integer days) {
        if (days == null) {
            return 30;
        }
        return Math.max(1, Math.min(90, days));
    }

    public String normalizeRange(String range) {
        String key = StringUtils.hasText(range) ? range.trim().toLowerCase() : "30d";
        if (!"7d".equals(key) && !"30d".equals(key) && !"month".equals(key)) {
            key = "30d";
        }
        return key;
    }

    public LocalDateTime rangeStart(String range) {
        String key = normalizeRange(range);
        if ("month".equals(key)) {
            return LocalDate.now().withDayOfMonth(1).atStartOfDay();
        }
        int days = "7d".equals(key) ? 7 : 30;
        return LocalDate.now().minusDays(days - 1L).atStartOfDay();
    }

    public List<DailyStatVO> fillTrendDays(List<DailyStatVO> raw, LocalDate today, int days) {
        Map<String, DailyStatVO> mapping = new LinkedHashMap<>();
        for (int i = days - 1; i >= 0; i--) {
            String date = today.minusDays(i).toString();
            DailyStatVO item = new DailyStatVO();
            item.setStatDate(date);
            item.setOrderCount(0L);
            item.setSalesAmount(BigDecimal.ZERO);
            mapping.put(date, item);
        }
        if (raw != null) {
            for (DailyStatVO item : raw) {
                if (item.getStatDate() != null && mapping.containsKey(item.getStatDate())) {
                    mapping.put(item.getStatDate(), item);
                }
            }
        }
        return new ArrayList<>(mapping.values());
    }

    private BigDecimal percent(BigDecimal part, BigDecimal total) {
        if (total == null || total.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        return part.multiply(BigDecimal.valueOf(100)).divide(total, 2, RoundingMode.HALF_UP);
    }

    private Map<Long, Category> loadCategories() {
        Map<Long, Category> categories = new HashMap<>();
        for (Category category : categoryMapper.selectList(null)) {
            if (category.getDeleted() != null && category.getDeleted() != 0) {
                continue;
            }
            categories.put(category.getId(), category);
        }
        return categories;
    }

    private Map<Long, BigDecimal> aggregateTopCategory(List<CategoryAmountRow> rows,
                                                       Map<Long, Category> categories) {
        Map<Long, BigDecimal> sums = new LinkedHashMap<>();
        for (CategoryAmountRow row : rows) {
            if (row.getCategoryId() == null) {
                continue;
            }
            Long topId = topCategoryId(row.getCategoryId(), categories);
            BigDecimal amount = row.getAmount() == null ? BigDecimal.ZERO : row.getAmount();
            sums.merge(topId, amount, BigDecimal::add);
        }
        return sums;
    }

    private Long topCategoryId(Long categoryId, Map<Long, Category> categories) {
        Category current = categories.get(categoryId);
        int guard = 0;
        while (current != null && current.getParentId() != null && current.getParentId() != 0 && guard++ < 10) {
            Category parent = categories.get(current.getParentId());
            if (parent == null) {
                break;
            }
            current = parent;
        }
        return current == null ? 0L : current.getId();
    }

    private String categoryName(Long categoryId, Map<Long, Category> categories) {
        Category category = categories.get(categoryId);
        return category == null || category.getName() == null ? "未分类" : category.getName();
    }

    private String orderStatusLabel(String status) {
        if (status == null) {
            return "未知";
        }
        return switch (status) {
            case "TO_SHIP" -> "待发货";
            case "SHIPPED" -> "已发货";
            case "COMPLETED" -> "已完成";
            case "CANCELLED" -> "已取消";
            case "CLOSED" -> "已关闭";
            default -> status;
        };
    }

    private long countBySubStatus(Long merchantId, String status) {
        return count(orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMerchantId, merchantId)
                .eq(OrderSub::getStatus, status)));
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }

    private List<DailyStatVO> fillTrend(List<DailyStatVO> raw, LocalDate today) {
        return fillTrendDays(raw, today, 7);
    }
}
