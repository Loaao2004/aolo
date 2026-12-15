package com.aolo.admin.export;

import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.trade.fund.entity.SettlementBill;
import com.aolo.trade.fund.entity.SettlementItem;
import com.aolo.trade.fund.mapper.SettlementBillMapper;
import com.aolo.trade.fund.mapper.SettlementItemMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 商家对账单导出（按结算单明细）。
 */
@Service
public class SettlementExportService {

    private final SettlementBillMapper billMapper;
    private final SettlementItemMapper itemMapper;
    private final MerchantAccessService merchantAccessService;

    public SettlementExportService(SettlementBillMapper billMapper,
                                   SettlementItemMapper itemMapper,
                                   MerchantAccessService merchantAccessService) {
        this.billMapper = billMapper;
        this.itemMapper = itemMapper;
        this.merchantAccessService = merchantAccessService;
    }

    public void exportStatement(Long merchantUserId, LocalDate periodStart, LocalDate periodEnd,
                                HttpServletResponse response) throws IOException {
        Long merchantId = merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
        LambdaQueryWrapper<SettlementBill> wrapper = new LambdaQueryWrapper<SettlementBill>()
                .eq(SettlementBill::getMerchantId, merchantId);
        if (periodStart != null) {
            wrapper.ge(SettlementBill::getPeriodStart, periodStart);
        }
        if (periodEnd != null) {
            wrapper.le(SettlementBill::getPeriodEnd, periodEnd);
        }
        wrapper.orderByAsc(SettlementBill::getId);
        List<SettlementBill> bills = billMapper.selectList(wrapper);
        List<Object[]> rows = new ArrayList<>();
        if (!bills.isEmpty()) {
            Map<Long, SettlementBill> billMap = bills.stream()
                    .collect(Collectors.toMap(SettlementBill::getId, Function.identity()));
            List<SettlementItem> items = itemMapper.selectList(new LambdaQueryWrapper<SettlementItem>()
                    .in(SettlementItem::getBillId, billMap.keySet())
                    .orderByAsc(SettlementItem::getBillId).orderByAsc(SettlementItem::getId));
            for (SettlementItem item : items) {
                SettlementBill bill = billMap.get(item.getBillId());
                rows.add(new Object[]{
                        bill == null ? "" : bill.getBillNo(),
                        bill == null ? "" : bill.getPeriodStart() + " ~ " + bill.getPeriodEnd(),
                        bill == null ? "" : statusLabel(bill.getStatus()),
                        item.getOrderSubNo(),
                        item.getOrderAmount(),
                        item.getCommissionAmount(),
                        item.getSettlementAmount()
                });
            }
        }
        if (rows.isEmpty()) {
            rows.add(new Object[]{"（该账期暂无结算明细）", "", "", "", null, null, null});
        }
        XSSFWorkbook workbook = ExcelSupport.createWorkbook();
        ExcelSupport.writeSheet(workbook, "对账单明细",
                new String[]{"结算单号", "账期", "结算单状态", "子订单号", "订单金额", "平台佣金", "商家应结"},
                rows);
        ExcelSupport.write(response, workbook, "aolo-statement");
    }

    private String statusLabel(String status) {
        if (status == null) {
            return "";
        }
        return switch (status) {
            case "PENDING_AUDIT" -> "待审核";
            case "APPROVED" -> "待打款";
            case "REJECTED" -> "已驳回";
            case "PAID" -> "已打款";
            default -> status;
        };
    }
}
