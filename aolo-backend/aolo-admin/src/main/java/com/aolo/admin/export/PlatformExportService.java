package com.aolo.admin.export;

import com.aolo.account.merchant.entity.MerchantApply;
import com.aolo.account.merchant.mapper.MerchantApplyMapper;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.admin.dashboard.mapper.DashboardMapper;
import com.aolo.admin.dashboard.service.DashboardService;
import com.aolo.admin.dashboard.vo.CategoryShareItemVO;
import com.aolo.admin.dashboard.vo.CategoryShareVO;
import com.aolo.admin.dashboard.vo.DailyStatVO;
import com.aolo.trade.aftersale.entity.AfterSale;
import com.aolo.trade.aftersale.mapper.AfterSaleMapper;
import com.aolo.trade.order.entity.OrderMain;
import com.aolo.trade.order.mapper.OrderMainMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * 平台端看板导出（KPI / 趋势 / 类目占比三 Sheet）。
 */
@Service
public class PlatformExportService {

    private static final Set<String> AFTER_SALE_FINAL_STATUS =
            Set.of("COMPLETED", "CANCELLED", "MERCHANT_REJECTED");

    private final MerchantMapper merchantMapper;
    private final MerchantApplyMapper merchantApplyMapper;
    private final OrderMainMapper orderMainMapper;
    private final AfterSaleMapper afterSaleMapper;
    private final DashboardMapper dashboardMapper;
    private final DashboardService dashboardService;

    public PlatformExportService(MerchantMapper merchantMapper,
                                 MerchantApplyMapper merchantApplyMapper,
                                 OrderMainMapper orderMainMapper,
                                 AfterSaleMapper afterSaleMapper,
                                 DashboardMapper dashboardMapper,
                                 DashboardService dashboardService) {
        this.merchantMapper = merchantMapper;
        this.merchantApplyMapper = merchantApplyMapper;
        this.orderMainMapper = orderMainMapper;
        this.afterSaleMapper = afterSaleMapper;
        this.dashboardMapper = dashboardMapper;
        this.dashboardService = dashboardService;
    }

    public void exportDashboard(String range, String sections, HttpServletResponse response) throws IOException {
        String rangeKey = dashboardService.normalizeRange(range);
        LocalDateTime start = dashboardService.rangeStart(rangeKey);
        LocalDate today = LocalDate.now();
        int days = "month".equals(rangeKey) ? today.getDayOfMonth() : ("7d".equals(rangeKey) ? 7 : 30);
        Set<String> wanted = parseSections(sections);

        XSSFWorkbook workbook = ExcelSupport.createWorkbook();
        if (wanted.contains("kpi")) {
            writeKpiSheet(workbook, rangeKey, start, today);
        }
        if (wanted.contains("trend")) {
            List<DailyStatVO> trend = dashboardService.fillTrendDays(
                    dashboardMapper.platformTrend(start), today, days);
            List<Object[]> rows = new ArrayList<>();
            for (DailyStatVO item : trend) {
                rows.add(new Object[]{item.getStatDate(), item.getSalesAmount(), item.getOrderCount()});
            }
            ExcelSupport.writeSheet(workbook, "交易趋势", new String[]{"日期", "销售额(元)", "订单数"}, rows);
        }
        if (wanted.contains("category")) {
            CategoryShareVO share = dashboardService.platformCategoryShare(rangeKey);
            List<Object[]> rows = new ArrayList<>();
            for (CategoryShareItemVO item : share.getItems()) {
                rows.add(new Object[]{item.getName(), item.getAmount(), item.getPercent()});
            }
            ExcelSupport.writeSheet(workbook, "类目占比", new String[]{"一级类目", "销售额(元)", "占比(%)"}, rows);
        }
        if (workbook.getNumberOfSheets() == 0) {
            ExcelSupport.writeSheet(workbook, "说明", new String[]{"提示"},
                    List.<Object[]>of(new Object[]{"sections 参数无效，可选 kpi,trend,category"}));
        }
        ExcelSupport.write(response, workbook, "平台看板");
    }

    private void writeKpiSheet(XSSFWorkbook workbook, String rangeKey, LocalDateTime start, LocalDate today) {
        LocalDateTime tomorrowStart = today.plusDays(1).atStartOfDay();
        BigDecimal gmv = dashboardMapper.sumPlatformSalesBetween(start, tomorrowStart);
        long orderCount = count(orderMainMapper.selectCount(
                new LambdaQueryWrapper<OrderMain>().ge(OrderMain::getCreateTime, start)));
        long merchantApproved = count(merchantMapper.selectCount(
                new LambdaQueryWrapper<com.aolo.account.merchant.entity.Merchant>()
                        .eq(com.aolo.account.merchant.entity.Merchant::getStatus, "APPROVED")));
        long merchantPending = count(merchantApplyMapper.selectCount(
                new LambdaQueryWrapper<MerchantApply>().eq(MerchantApply::getStatus, "PENDING")));
        long afterSalePending = count(afterSaleMapper.selectCount(
                new LambdaQueryWrapper<AfterSale>().notIn(AfterSale::getStatus, AFTER_SALE_FINAL_STATUS)));

        String label = switch (rangeKey) {
            case "7d" -> "近 7 天";
            case "month" -> "本月";
            default -> "近 30 天";
        };

        List<Object[]> rows = new ArrayList<>();
        rows.add(new Object[]{"统计区间", label + "（" + start.toLocalDate() + " ~ " + today + "）"});
        rows.add(new Object[]{"支付金额(元)", gmv});
        rows.add(new Object[]{"订单数", orderCount});
        rows.add(new Object[]{"在营商家", merchantApproved});
        rows.add(new Object[]{"待审核商家", merchantPending});
        rows.add(new Object[]{"待处理售后", afterSalePending});
        ExcelSupport.writeSheet(workbook, "核心指标", new String[]{"指标", "数值"}, rows);
    }

    private Set<String> parseSections(String sections) {
        Set<String> wanted = new LinkedHashSet<>();
        if (sections == null || sections.isBlank()) {
            wanted.add("kpi");
            wanted.add("trend");
            wanted.add("category");
            return wanted;
        }
        for (String part : sections.split(",")) {
            String key = part.trim().toLowerCase();
            if ("kpi".equals(key) || "trend".equals(key) || "category".equals(key)) {
                wanted.add(key);
            }
        }
        if (wanted.isEmpty()) {
            wanted.add("kpi");
            wanted.add("trend");
            wanted.add("category");
        }
        return wanted;
    }

    private long count(Long value) {
        return value == null ? 0 : value;
    }
}
