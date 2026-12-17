package com.aolo.admin.export;

import com.aolo.admin.export.mapper.ExportMapper;
import com.aolo.admin.export.mapper.row.SettlementExportRow;
import com.aolo.client.account.AccountInternalClient;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

/**
 * 商家对账单导出（按结算单明细）。
 * Phase 3.5：交易/资金域迁出后，结算单与明细由 BFF 只读 SQL（ExportMapper）聚合，口径与拆分前一致。
 */
@Service
public class SettlementExportService {

    private final ExportMapper exportMapper;
    private final AccountInternalClient accountInternalClient;

    public SettlementExportService(ExportMapper exportMapper,
                                   AccountInternalClient accountInternalClient) {
        this.exportMapper = exportMapper;
        this.accountInternalClient = accountInternalClient;
    }

    public void exportStatement(Long merchantUserId, LocalDate periodStart, LocalDate periodEnd,
                                HttpServletResponse response) throws IOException {
        Long merchantId = accountInternalClient.requireActiveMerchantUser(merchantUserId).getMerchantId();
        List<SettlementExportRow> items = exportMapper.merchantSettlementRows(merchantId, periodStart, periodEnd);
        List<Object[]> rows = new ArrayList<>();
        for (SettlementExportRow item : items) {
            rows.add(new Object[]{
                    item.getBillNo() == null ? "" : item.getBillNo(),
                    item.getPeriodStart() == null || item.getPeriodEnd() == null
                            ? "" : item.getPeriodStart() + " ~ " + item.getPeriodEnd(),
                    statusLabel(item.getBillStatus()),
                    item.getOrderSubNo(),
                    item.getOrderAmount(),
                    item.getCommissionAmount(),
                    item.getSettlementAmount()
            });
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
