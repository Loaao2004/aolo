package com.aolo.admin.dashboard.service;

import com.aolo.account.merchant.entity.MerchantApply;
import com.aolo.account.merchant.entity.MerchantUser;
import com.aolo.account.merchant.mapper.MerchantApplyMapper;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.admin.dashboard.mapper.DashboardMapper;
import com.aolo.admin.dashboard.vo.DailyStatVO;
import com.aolo.admin.dashboard.vo.MerchantDashboardVO;
import com.aolo.admin.dashboard.vo.PlatformDashboardVO;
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

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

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

    public DashboardService(MerchantMapper merchantMapper,
                            MerchantApplyMapper merchantApplyMapper,
                            ProductMapper productMapper,
                            OrderMainMapper orderMainMapper,
                            OrderSubMapper orderSubMapper,
                            AfterSaleMapper afterSaleMapper,
                            DashboardMapper dashboardMapper,
                            MerchantAccessService merchantAccessService) {
        this.merchantMapper = merchantMapper;
        this.merchantApplyMapper = merchantApplyMapper;
        this.productMapper = productMapper;
        this.orderMainMapper = orderMainMapper;
        this.orderSubMapper = orderSubMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.dashboardMapper = dashboardMapper;
        this.merchantAccessService = merchantAccessService;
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

    private long countBySubStatus(Long merchantId, String status) {
        return count(orderSubMapper.selectCount(new LambdaQueryWrapper<OrderSub>()
                .eq(OrderSub::getMerchantId, merchantId)
                .eq(OrderSub::getStatus, status)));
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }

    private List<DailyStatVO> fillTrend(List<DailyStatVO> raw, LocalDate today) {
        Map<String, DailyStatVO> mapping = new LinkedHashMap<>();
        for (int i = 6; i >= 0; i--) {
            String date = today.minusDays(i).toString();
            DailyStatVO item = new DailyStatVO();
            item.setStatDate(date);
            item.setOrderCount(0L);
            item.setSalesAmount(java.math.BigDecimal.ZERO);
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
}
