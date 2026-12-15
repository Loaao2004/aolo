package com.aolo.trade.fund.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.service.MerchantAccessService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.common.TradeNoGenerator;
import com.aolo.trade.fund.dto.WithdrawalApplyDTO;
import com.aolo.trade.fund.dto.WithdrawalAuditDTO;
import com.aolo.trade.fund.dto.WithdrawalPayDTO;
import com.aolo.trade.fund.entity.MerchantAccount;
import com.aolo.trade.fund.entity.WithdrawalApply;
import com.aolo.trade.fund.mapper.WithdrawalApplyMapper;
import com.aolo.trade.fund.vo.WithdrawalVO;
import com.aolo.trade.notification.service.NotificationService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.beans.BeanUtils;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 商家提现：申请冻结 → 平台审核 → 打款/驳回解冻。
 */
@Service
public class WithdrawalService {

    private final WithdrawalApplyMapper withdrawalApplyMapper;
    private final FundAccountService fundAccountService;
    private final NotificationService notificationService;
    private final MerchantAccessService merchantAccessService;
    private final MerchantMapper merchantMapper;

    public WithdrawalService(WithdrawalApplyMapper withdrawalApplyMapper,
                             FundAccountService fundAccountService,
                             NotificationService notificationService,
                             MerchantAccessService merchantAccessService,
                             MerchantMapper merchantMapper) {
        this.withdrawalApplyMapper = withdrawalApplyMapper;
        this.fundAccountService = fundAccountService;
        this.notificationService = notificationService;
        this.merchantAccessService = merchantAccessService;
        this.merchantMapper = merchantMapper;
    }

    @Transactional
    public Long apply(Long merchantUserId, WithdrawalApplyDTO dto) {
        Long merchantId = resolveMerchantId(merchantUserId);
        BigDecimal amount = dto.getAmount().setScale(2, RoundingMode.HALF_UP);
        if (amount.compareTo(new BigDecimal("1.00")) < 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "单笔提现不能低于 1 元");
        }
        Long pending = withdrawalApplyMapper.selectCount(new LambdaQueryWrapper<WithdrawalApply>()
                .eq(WithdrawalApply::getMerchantId, merchantId)
                .in(WithdrawalApply::getStatus, List.of("PENDING", "APPROVED")));
        if (pending != null && pending > 0) {
            throw new BizException(ErrorCode.CONFLICT, "已有处理中的提现申请，请等待完成后再申请");
        }
        fundAccountService.ensureAccount(merchantId);
        String applyNo = TradeNoGenerator.generate("WD");
        fundAccountService.freezeForWithdraw(merchantId, amount, applyNo,
                "提现申请冻结 " + dto.getBankName() + " " + maskAccount(dto.getAccountNo()));

        WithdrawalApply apply = new WithdrawalApply();
        apply.setApplyNo(applyNo);
        apply.setMerchantId(merchantId);
        apply.setAmount(amount);
        apply.setAccountName(dto.getAccountName().trim());
        apply.setAccountNo(dto.getAccountNo().trim());
        apply.setBankName(dto.getBankName().trim());
        apply.setStatus("PENDING");
        apply.setCreateTime(LocalDateTime.now());
        apply.setUpdateTime(LocalDateTime.now());
        withdrawalApplyMapper.insert(apply);
        notificationService.notifyPlatform("WITHDRAW_APPLY", "新的提现申请",
                "商家 #" + merchantId + " 申请提现 ¥" + amount + "（" + applyNo + "），请及时审核。",
                "WITHDRAWAL", applyNo, "apply:" + applyNo);
        return apply.getId();
    }

    public PageResult<WithdrawalVO> pageForMerchant(Long merchantUserId, String status, PageQuery pageQuery) {
        Long merchantId = resolveMerchantId(merchantUserId);
        return page(status, merchantId, null, pageQuery);
    }

    public PageResult<WithdrawalVO> pageForPlatform(String status, String keyword, PageQuery pageQuery) {
        return page(status, null, keyword, pageQuery);
    }

    private PageResult<WithdrawalVO> page(String status, Long merchantId, String keyword, PageQuery pageQuery) {
        Page<WithdrawalApply> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<WithdrawalApply> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(status)) {
            wrapper.eq(WithdrawalApply::getStatus, status);
        }
        if (merchantId != null) {
            wrapper.eq(WithdrawalApply::getMerchantId, merchantId);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.like(WithdrawalApply::getApplyNo, keyword.trim());
        }
        wrapper.orderByDesc(WithdrawalApply::getCreateTime).orderByDesc(WithdrawalApply::getId);
        Page<WithdrawalApply> result = withdrawalApplyMapper.selectPage(page, wrapper);
        Set<Long> merchantIds = result.getRecords().stream().map(WithdrawalApply::getMerchantId).collect(Collectors.toSet());
        Map<Long, String> names = merchantIds.isEmpty() ? Map.of()
                : merchantMapper.selectBatchIds(merchantIds).stream()
                .collect(Collectors.toMap(Merchant::getId, Merchant::getMerchantName, (a, b) -> a));
        List<WithdrawalVO> list = result.getRecords().stream().map(row -> {
            WithdrawalVO vo = new WithdrawalVO();
            BeanUtils.copyProperties(row, vo);
            vo.setMerchantName(names.get(row.getMerchantId()));
            return vo;
        }).toList();
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    public WithdrawalVO detailForPlatform(Long id) {
        WithdrawalApply apply = requireApply(id);
        WithdrawalVO vo = new WithdrawalVO();
        BeanUtils.copyProperties(apply, vo);
        Merchant merchant = merchantMapper.selectById(apply.getMerchantId());
        vo.setMerchantName(merchant == null ? null : merchant.getMerchantName());
        return vo;
    }

    public WithdrawalVO detailForMerchant(Long merchantUserId, Long id) {
        WithdrawalApply apply = requireApply(id);
        if (!resolveMerchantId(merchantUserId).equals(apply.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现申请不存在");
        }
        WithdrawalVO vo = new WithdrawalVO();
        BeanUtils.copyProperties(apply, vo);
        return vo;
    }

    @Transactional
    public void audit(Long platformUserId, Long id, WithdrawalAuditDTO dto) {
        WithdrawalApply apply = requireApply(id);
        if (!"PENDING".equals(apply.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前提现申请不能审核");
        }
        String action = dto.getAction() == null ? "" : dto.getAction().trim().toUpperCase();
        LocalDateTime now = LocalDateTime.now();
        if ("REJECT".equals(action)) {
            if (!StringUtils.hasText(dto.getRemark())) {
                throw new BizException(ErrorCode.BAD_REQUEST, "驳回必须填写原因");
            }
            int updated = withdrawalApplyMapper.update(null, new LambdaUpdateWrapper<WithdrawalApply>()
                    .eq(WithdrawalApply::getId, id)
                    .eq(WithdrawalApply::getStatus, "PENDING")
                    .set(WithdrawalApply::getStatus, "REJECTED")
                    .set(WithdrawalApply::getRejectReason, dto.getRemark())
                    .set(WithdrawalApply::getAuditTime, now));
            if (updated == 0) {
                throw new BizException(ErrorCode.CONFLICT, "提现申请状态已变化");
            }
            fundAccountService.rejectWithdraw(apply.getMerchantId(), apply.getAmount(), apply.getApplyNo(),
                    "提现驳回解冻：" + dto.getRemark());
            notificationService.notifyMerchant(apply.getMerchantId(), "WITHDRAW_REJECTED", "提现申请被驳回",
                    "提现申请 " + apply.getApplyNo() + "（¥" + apply.getAmount() + "）被驳回：" + dto.getRemark()
                            + "，金额已退回可提现余额。",
                    "WITHDRAWAL", apply.getApplyNo(), "rejected:" + apply.getApplyNo());
            return;
        }
        if (!"APPROVE".equals(action)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "审核动作只能是 APPROVE 或 REJECT");
        }
        int updated = withdrawalApplyMapper.update(null, new LambdaUpdateWrapper<WithdrawalApply>()
                .eq(WithdrawalApply::getId, id)
                .eq(WithdrawalApply::getStatus, "PENDING")
                .set(WithdrawalApply::getStatus, "APPROVED")
                .set(WithdrawalApply::getAuditTime, now));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "提现申请状态已变化");
        }
        notificationService.notifyMerchant(apply.getMerchantId(), "WITHDRAW_APPROVED", "提现申请已通过",
                "提现申请 " + apply.getApplyNo() + "（¥" + apply.getAmount() + "）已通过审核，等待平台打款。",
                "WITHDRAWAL", apply.getApplyNo(), "approved:" + apply.getApplyNo());
    }

    @Transactional
    public void pay(Long platformUserId, Long id, WithdrawalPayDTO dto) {
        WithdrawalApply apply = requireApply(id);
        if (!"APPROVED".equals(apply.getStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "只有审核通过的提现申请可以打款");
        }
        LocalDateTime now = LocalDateTime.now();
        int updated = withdrawalApplyMapper.update(null, new LambdaUpdateWrapper<WithdrawalApply>()
                .eq(WithdrawalApply::getId, id)
                .eq(WithdrawalApply::getStatus, "APPROVED")
                .set(WithdrawalApply::getStatus, "PAID")
                .set(WithdrawalApply::getPaidTime, now)
                .set(WithdrawalApply::getPayVoucher, dto.getVoucherNo()));
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "提现申请状态已变化");
        }
        fundAccountService.payWithdraw(apply.getMerchantId(), apply.getAmount(), apply.getApplyNo(),
                "提现打款完成（凭证 " + dto.getVoucherNo() + "）");
        notificationService.notifyMerchant(apply.getMerchantId(), "WITHDRAW_PAID", "提现已打款",
                "提现申请 " + apply.getApplyNo() + "（¥" + apply.getAmount() + "）已打款，凭证 " + dto.getVoucherNo() + "。",
                "WITHDRAWAL", apply.getApplyNo(), "paid:" + apply.getApplyNo());
    }

    private WithdrawalApply requireApply(Long id) {
        WithdrawalApply apply = withdrawalApplyMapper.selectById(id);
        if (apply == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "提现申请不存在");
        }
        return apply;
    }

    private Long resolveMerchantId(Long merchantUserId) {
        return merchantAccessService.requireActiveUser(merchantUserId).getMerchantId();
    }

    private String maskAccount(String accountNo) {
        if (accountNo == null || accountNo.length() <= 4) {
            return accountNo == null ? "" : accountNo;
        }
        return "****" + accountNo.substring(accountNo.length() - 4);
    }
}
