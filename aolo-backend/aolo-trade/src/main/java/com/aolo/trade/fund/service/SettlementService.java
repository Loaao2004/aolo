package com.aolo.trade.fund.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.commission.entity.CommissionRecord;
import com.aolo.trade.commission.mapper.CommissionRecordMapper;
import com.aolo.trade.common.TradeNoGenerator;
import com.aolo.trade.fund.dto.SettlementAuditDTO;
import com.aolo.trade.fund.dto.SettlementPayDTO;
import com.aolo.trade.fund.entity.SettlementBill;
import com.aolo.trade.fund.entity.SettlementItem;
import com.aolo.trade.fund.mapper.FundQueryMapper;
import com.aolo.trade.fund.mapper.SettlementBillMapper;
import com.aolo.trade.fund.mapper.SettlementItemMapper;
import com.aolo.trade.fund.vo.SettlementBillVO;
import com.aolo.trade.fund.vo.SettlementDetailVO;
import com.aolo.trade.notification.service.NotificationService;
import com.aolo.trade.order.entity.OrderSub;
import com.aolo.trade.order.mapper.OrderSubMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 结算单：按账期批量生成 → 平台审核 → 确认打款入账。
 */
@Service
public class SettlementService {

    private final SettlementBillMapper billMapper;
    private final SettlementItemMapper itemMapper;
    private final CommissionRecordMapper commissionRecordMapper;
    private final OrderSubMapper orderSubMapper;
    private final FundQueryMapper fundQueryMapper;
    private final FundAccountService fundAccountService;
    private final NotificationService notificationService;
    private final MerchantAccessService merchantAccessService;
    private final MerchantMapper merchantMapper;

    public SettlementService(SettlementBillMapper billMapper,
                             SettlementItemMapper itemMapper,
                             CommissionRecordMapper commissionRecordMapper,
                             OrderSubMapper orderSubMapper,
                             FundQueryMapper fundQueryMapper,
                             FundAccountService fundAccountService,
                             NotificationService notificationService,
                             MerchantAccessService merchantAccessService,
                             MerchantMapper merchantMapper) {
        this.billMapper = billMapper;
        this.itemMapper = itemMapper;
        this.commissionRecordMapper = commissionRecordMapper;
        this.orderSubMapper = orderSubMapper;
        this.fundQueryMapper = fundQueryMapper;
        this.fundAccountService = fundAccountService;
        this.notificationService = notificationService;
        this.merchantAccessService = merchantAccessService;
        this.merchantMapper = merchantMapper;
    }

    /**
     * 按账期生成结算单：取账期内已确认收货、无进行中售后、未占用的 PENDING 佣金；同商家同账期幂等跳过。
     *
     * @return 新生成的结算单数量
     */
    @Transactional
    public int generate(LocalDate periodStart, LocalDate periodEnd) {
        if (periodStart == null || periodEnd == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "账期不能为空");
        }
        if (periodEnd.isBefore(periodStart)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "账期结束日期不能早于开始日期");
        }
        LocalDateTime start = periodStart.atStartOfDay();
        LocalDateTime end = periodEnd.plusDays(1).atStartOfDay();
        List<CommissionRecord> records = fundQueryMapper.selectSettleable(start, end);
        if (records.isEmpty()) {
            return 0;
        }
        Map<Long, List<CommissionRecord>> byMerchant = records.stream()
                .collect(Collectors.groupingBy(CommissionRecord::getMerchantId, LinkedHashMap::new, Collectors.toList()));
        Set<Long> subIds = records.stream().map(CommissionRecord::getOrderSubId).collect(Collectors.toSet());
        Map<Long, OrderSub> subMap = orderSubMapper.selectBatchIds(subIds).stream()
                .collect(Collectors.toMap(OrderSub::getId, Function.identity()));

        int created = 0;
        for (Map.Entry<Long, List<CommissionRecord>> entry : byMerchant.entrySet()) {
            Long merchantId = entry.getKey();
            List<CommissionRecord> merchantRecords = entry.getValue();
            SettlementBill existing = billMapper.selectOne(new LambdaQueryWrapper<SettlementBill>()
                    .eq(SettlementBill::getMerchantId, merchantId)
                    .eq(SettlementBill::getPeriodStart, periodStart)
                    .eq(SettlementBill::getPeriodEnd, periodEnd)
                    .last("LIMIT 1"));
            if (existing != null) {
                if (!"REJECTED".equals(existing.getStatus())) {
                    continue;
                }
                // 驳回后的结算单允许同账期重新生成：先移除旧单释放唯一键
                billMapper.deleteById(existing.getId());
            }
            BigDecimal orderAmount = BigDecimal.ZERO;
            BigDecimal commissionAmount = BigDecimal.ZERO;
            for (CommissionRecord record : merchantRecords) {
                orderAmount = orderAmount.add(nvl(record.getOrderAmount()));
                commissionAmount = commissionAmount.add(nvl(record.getCommissionAmount()));
            }
            BigDecimal settlementAmount = orderAmount.subtract(commissionAmount).setScale(2, RoundingMode.HALF_UP);

            SettlementBill bill = new SettlementBill();
            bill.setBillNo(TradeNoGenerator.generate("BILL"));
            bill.setMerchantId(merchantId);
            bill.setPeriodStart(periodStart);
            bill.setPeriodEnd(periodEnd);
            bill.setOrderCount(merchantRecords.size());
            bill.setOrderAmount(orderAmount.setScale(2, RoundingMode.HALF_UP));
            bill.setCommissionAmount(commissionAmount.setScale(2, RoundingMode.HALF_UP));
            bill.setSettlementAmount(settlementAmount);
            bill.setAdjustmentAmount(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
            bill.setPayableAmount(settlementAmount);
            bill.setStatus("PENDING_AUDIT");
            bill.setCreateTime(LocalDateTime.now());
            bill.setUpdateTime(LocalDateTime.now());
            billMapper.insert(bill);

            for (CommissionRecord record : merchantRecords) {
                int updated = commissionRecordMapper.update(null, new LambdaUpdateWrapper<CommissionRecord>()
                        .eq(CommissionRecord::getId, record.getId())
                        .eq(CommissionRecord::getStatus, "PENDING")
                        .isNull(CommissionRecord::getSettlementId)
                        .set(CommissionRecord::getStatus, "SETTLING")
                        .set(CommissionRecord::getSettlementId, bill.getId()));
                if (updated == 0) {
                    throw new BizException(ErrorCode.CONFLICT, "佣金记录状态已变化，请重新生成");
                }
                OrderSub sub = subMap.get(record.getOrderSubId());
                SettlementItem item = new SettlementItem();
                item.setBillId(bill.getId());
                item.setCommissionRecordId(record.getId());
                item.setOrderSubId(record.getOrderSubId());
                item.setOrderSubNo(sub == null ? null : sub.getSubOrderNo());
                item.setOrderAmount(nvl(record.getOrderAmount()));
                item.setCommissionAmount(nvl(record.getCommissionAmount()));
                item.setSettlementAmount(nvl(record.getOrderAmount()).subtract(nvl(record.getCommissionAmount()))
                        .setScale(2, RoundingMode.HALF_UP));
                item.setCreateTime(LocalDateTime.now());
                itemMapper.insert(item);
            }
            notificationService.notifyMerchant(merchantId, "SETTLEMENT_CREATED", "新结算单已生成",
                    "账期 " + periodStart + " ~ " + periodEnd + " 的结算单已生成，应结金额 ¥" + settlementAmount + "，等待平台审核。",
                    "SETTLEMENT", bill.getBillNo(), "created:" + bill.getBillNo());
            created++;
        }
        return created;
    }

    public PageResult<SettlementBillVO> pageForMerchant(Long merchantUserId, String status,
                                                        LocalDate periodStart, LocalDate periodEnd,
                                                        PageQuery pageQuery) {
        Long merchantId = resolveMerchantId(merchantUserId);
        return page(status, merchantId, null, periodStart, periodEnd, pageQuery);
    }

    public PageResult<SettlementBillVO> pageForPlatform(String status, Long merchantId, String keyword,
                                                        LocalDate periodStart, LocalDate periodEnd,
                                                        PageQuery pageQuery) {
        return page(status, merchantId, keyword, periodStart, periodEnd, pageQuery);
    }

    private PageResult<SettlementBillVO> page(String status, Long merchantId, String keyword,
                                              LocalDate periodStart, LocalDate periodEnd, PageQuery pageQuery) {
        Page<SettlementBill> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<SettlementBill> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(SettlementBill::getStatus, status);
        }
        if (merchantId != null) {
            wrapper.eq(SettlementBill::getMerchantId, merchantId);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(SettlementBill::getBillNo, keyword.trim());
        }
        if (periodStart != null) {
            wrapper.ge(SettlementBill::getPeriodStart, periodStart);
        }
        if (periodEnd != null) {
            wrapper.le(SettlementBill::getPeriodEnd, periodEnd);
        }
        wrapper.orderByDesc(SettlementBill::getCreateTime).orderByDesc(SettlementBill::getId);
        Page<SettlementBill> result = billMapper.selectPage(page, wrapper);
        Map<Long, String> merchantNames = merchantNames(result.getRecords().stream()
                .map(SettlementBill::getMerchantId).collect(Collectors.toSet()));
        List<SettlementBillVO> list = result.getRecords().stream().map(bill -> {
            SettlementBillVO vo = new SettlementBillVO();
            BeanUtils.copyProperties(bill, vo);
            vo.setMerchantName(merchantNames.get(bill.getMerchantId()));
            return vo;
        }).toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public SettlementDetailVO detailForMerchant(Long merchantUserId, Long id) {
        SettlementBill bill = requireBill(id);
        if (!resolveMerchantId(merchantUserId).equals(bill.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "结算单不存在");
        }
        return detail(bill);
    }

    public SettlementDetailVO detailForPlatform(Long id) {
        return detail(requireBill(id));
    }

    private SettlementDetailVO detail(SettlementBill bill) {
        SettlementDetailVO vo = new SettlementDetailVO();
        BeanUtils.copyProperties(bill, vo);
        Merchant merchant = merchantMapper.selectById(bill.getMerchantId());
        vo.setMerchantName(merchant == null ? null : merchant.getMerchantName());
        vo.setItems(itemMapper.selectList(new LambdaQueryWrapper<SettlementItem>()
                .eq(SettlementItem::getBillId, bill.getId())
                .orderByAsc(SettlementItem::getId)));
        return vo;
    }

    @Transactional
    public void audit(Long platformUserId, Long id, SettlementAuditDTO dto) {
        SettlementBill bill = requireBill(id);
        if (!"PENDING_AUDIT".equals(bill.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前结算单不能审核");
        }
        String action = dto.getAction() == null ? "" : dto.getAction().trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        if ("REJECT".equals(action)) {
            if (!StringUtils.hasText(dto.getRemark())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "驳回必须填写原因");
            }
            int updated = billMapper.update(null, new LambdaUpdateWrapper<SettlementBill>()
                    .eq(SettlementBill::getId, id)
                    .eq(SettlementBill::getStatus, "PENDING_AUDIT")
                    .set(SettlementBill::getStatus, "REJECTED")
                    .set(SettlementBill::getAuditRemark, dto.getRemark())
                    .set(SettlementBill::getAuditTime, now));
            if (updated == 0) {
                throw new BizException(ErrorCode.CONFLICT, "结算单状态已变化");
            }
            releaseRecords(id);
            itemMapper.delete(new LambdaQueryWrapper<SettlementItem>().eq(SettlementItem::getBillId, id));
            notificationService.notifyMerchant(bill.getMerchantId(), "SETTLEMENT_REJECTED", "结算单被驳回",
                    "结算单 " + bill.getBillNo() + " 被驳回：" + dto.getRemark(),
                    "SETTLEMENT", bill.getBillNo(), "rejected:" + bill.getBillNo());
            return;
        }
        if (!"APPROVE".equals(action)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "审核动作只能是 APPROVE 或 REJECT");
        }
        int updated = billMapper.update(null, new LambdaUpdateWrapper<SettlementBill>()
                .eq(SettlementBill::getId, id)
                .eq(SettlementBill::getStatus, "PENDING_AUDIT")
                .set(SettlementBill::getStatus, "APPROVED")
                .set(SettlementBill::getAuditRemark, dto.getRemark())
                .set(SettlementBill::getAuditTime, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "结算单状态已变化");
        }
    }

    @Transactional
    public void pay(Long platformUserId, Long id, SettlementPayDTO dto) {
        SettlementBill bill = requireBill(id);
        if (!"APPROVED".equals(bill.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "只有审核通过的结算单可以打款");
        }
        List<SettlementItem> items = itemMapper.selectList(new LambdaQueryWrapper<SettlementItem>()
                .eq(SettlementItem::getBillId, id));
        Set<Long> recordIds = items.stream().map(SettlementItem::getCommissionRecordId).collect(Collectors.toSet());
        Map<Long, CommissionRecord> recordMap = recordIds.isEmpty() ? Map.of()
                : commissionRecordMapper.selectBatchIds(recordIds).stream()
                .collect(Collectors.toMap(CommissionRecord::getId, Function.identity()));

        BigDecimal payable = BigDecimal.ZERO;
        List<Long> settleIds = new ArrayList<>();
        for (SettlementItem item : items) {
            CommissionRecord record = recordMap.get(item.getCommissionRecordId());
            if (record != null && "SETTLING".equals(record.getStatus())) {
                BigDecimal current = nvl(record.getOrderAmount()).subtract(nvl(record.getCommissionAmount()))
                        .max(BigDecimal.ZERO).setScale(2, RoundingMode.HALF_UP);
                payable = payable.add(current);
                settleIds.add(record.getId());
            }
        }
        payable = payable.setScale(2, RoundingMode.HALF_UP);
        BigDecimal adjustment = payable.subtract(nvl(bill.getSettlementAmount())).setScale(2, RoundingMode.HALF_UP);
        LocalDateTime now = LocalDateTime.now();
        int updated = billMapper.update(null, new LambdaUpdateWrapper<SettlementBill>()
                .eq(SettlementBill::getId, id)
                .eq(SettlementBill::getStatus, "APPROVED")
                .set(SettlementBill::getStatus, "PAID")
                .set(SettlementBill::getPaidTime, now)
                .set(SettlementBill::getPayVoucher, dto.getVoucherNo())
                .set(SettlementBill::getAdjustmentAmount, adjustment)
                .set(SettlementBill::getPayableAmount, payable));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "结算单状态已变化");
        }
        for (Long recordId : settleIds) {
            commissionRecordMapper.update(null, new LambdaUpdateWrapper<CommissionRecord>()
                    .eq(CommissionRecord::getId, recordId)
                    .eq(CommissionRecord::getStatus, "SETTLING")
                    .set(CommissionRecord::getStatus, "SETTLED")
                    .set(CommissionRecord::getSettleTime, now));
        }
        fundAccountService.creditSettlement(bill.getMerchantId(), payable, bill.getBillNo(),
                "结算单 " + bill.getBillNo() + " 打款入账");
        notificationService.notifyMerchant(bill.getMerchantId(), "SETTLEMENT_PAID", "结算单已打款",
                "结算单 " + bill.getBillNo() + " 已打款，入账金额 ¥" + payable + "（凭证 " + dto.getVoucherNo() + "）。",
                "SETTLEMENT", bill.getBillNo(), "paid:" + bill.getBillNo());
    }

    private void releaseRecords(Long billId) {
        List<SettlementItem> items = itemMapper.selectList(new LambdaQueryWrapper<SettlementItem>()
                .eq(SettlementItem::getBillId, billId));
        for (SettlementItem item : items) {
            commissionRecordMapper.update(null, new LambdaUpdateWrapper<CommissionRecord>()
                    .eq(CommissionRecord::getId, item.getCommissionRecordId())
                    .eq(CommissionRecord::getStatus, "SETTLING")
                    .set(CommissionRecord::getStatus, "PENDING")
                    .set(CommissionRecord::getSettlementId, null));
        }
    }

    private SettlementBill requireBill(Long id) {
        SettlementBill bill = billMapper.selectById(id);
        if (bill == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "结算单不存在");
        }
        return bill;
    }

    private Long resolveMerchantId(Long merchantUserId) {
        return merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
    }

    private Map<Long, String> merchantNames(Set<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return merchantMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getMerchantName, (a, b) -> a));
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }
}
