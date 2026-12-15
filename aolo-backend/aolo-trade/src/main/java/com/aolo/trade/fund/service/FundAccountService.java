package com.aolo.trade.fund.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.trade.fund.entity.MerchantAccount;
import com.aolo.trade.fund.entity.MerchantWalletLog;
import com.aolo.trade.fund.mapper.MerchantAccountMapper;
import com.aolo.trade.fund.mapper.MerchantWalletLogMapper;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家资金账户与流水：余额变动唯一入口，所有写操作带条件更新与流水。
 */
@Service
public class FundAccountService {

    public static final String LOG_SETTLEMENT_IN = "SETTLEMENT_IN";
    public static final String LOG_WITHDRAW_APPLY = "WITHDRAW_APPLY";
    public static final String LOG_WITHDRAW_REJECT = "WITHDRAW_REJECT";
    public static final String LOG_WITHDRAW_PAID = "WITHDRAW_PAID";
    public static final String LOG_REFUND_ADJUST = "REFUND_ADJUST";

    private final MerchantAccountMapper accountMapper;
    private final MerchantWalletLogMapper walletLogMapper;

    public FundAccountService(MerchantAccountMapper accountMapper, MerchantWalletLogMapper walletLogMapper) {
        this.accountMapper = accountMapper;
        this.walletLogMapper = walletLogMapper;
    }

    public MerchantAccount ensureAccount(Long merchantId) {
        MerchantAccount account = selectAccount(merchantId);
        if (account != null) {
            return account;
        }
        account = new MerchantAccount();
        account.setMerchantId(merchantId);
        account.setAvailableAmount(BigDecimal.ZERO);
        account.setFrozenAmount(BigDecimal.ZERO);
        account.setTotalIncome(BigDecimal.ZERO);
        account.setTotalWithdrawn(BigDecimal.ZERO);
        account.setVersion(0);
        try {
            accountMapper.insert(account);
            return account;
        } catch (DuplicateKeyException e) {
            return selectAccount(merchantId);
        }
    }

    public MerchantAccount selectAccount(Long merchantId) {
        return accountMapper.selectOne(new LambdaQueryWrapper<MerchantAccount>()
                .eq(MerchantAccount::getMerchantId, merchantId));
    }

    public PageResult<MerchantWalletLog> pageLogs(Long merchantId, String type, PageQuery pageQuery) {
        Page<MerchantWalletLog> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<MerchantWalletLog> wrapper = new LambdaQueryWrapper<MerchantWalletLog>()
                .eq(MerchantWalletLog::getMerchantId, merchantId);
        if (type != null && !type.isBlank()) {
            wrapper.eq(MerchantWalletLog::getType, type);
        }
        wrapper.orderByDesc(MerchantWalletLog::getCreateTime).orderByDesc(MerchantWalletLog::getId);
        Page<MerchantWalletLog> result = walletLogMapper.selectPage(page, wrapper);
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), result.getRecords());
    }

    public MerchantAccount creditSettlement(Long merchantId, BigDecimal amount, String refNo, String remark) {
        ensureAccount(merchantId);
        BigDecimal value = amount == null ? BigDecimal.ZERO : amount;
        if (value.compareTo(BigDecimal.ZERO) <= 0) {
            return selectAccount(merchantId);
        }
        accountMapper.creditIncome(merchantId, value);
        MerchantAccount account = selectAccount(merchantId);
        writeLog(merchantId, LOG_SETTLEMENT_IN, value, account.getAvailableAmount(), refNo, remark);
        return account;
    }

    public MerchantAccount debitForRefund(Long merchantId, BigDecimal amount, String refNo, String remark) {
        ensureAccount(merchantId);
        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            return selectAccount(merchantId);
        }
        accountMapper.debitAvailable(merchantId, amount);
        MerchantAccount account = selectAccount(merchantId);
        writeLog(merchantId, LOG_REFUND_ADJUST, amount.negate(), account.getAvailableAmount(), refNo, remark);
        return account;
    }

    public MerchantAccount freezeForWithdraw(Long merchantId, BigDecimal amount, String refNo, String remark) {
        ensureAccount(merchantId);
        int updated = accountMapper.freezeForWithdraw(merchantId, amount);
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "可提现余额不足");
        }
        MerchantAccount account = selectAccount(merchantId);
        writeLog(merchantId, LOG_WITHDRAW_APPLY, amount.negate(), account.getAvailableAmount(), refNo, remark);
        return account;
    }

    public MerchantAccount rejectWithdraw(Long merchantId, BigDecimal amount, String refNo, String remark) {
        int updated = accountMapper.unfreezeToAvailable(merchantId, amount);
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "冻结金额不足，无法驳回");
        }
        MerchantAccount account = selectAccount(merchantId);
        writeLog(merchantId, LOG_WITHDRAW_REJECT, amount, account.getAvailableAmount(), refNo, remark);
        return account;
    }

    public MerchantAccount payWithdraw(Long merchantId, BigDecimal amount, String refNo, String remark) {
        int updated = accountMapper.settleWithdrawPaid(merchantId, amount);
        if (updated == 0) {
            throw new BizException(ErrorCode.CONFLICT, "冻结金额不足，无法打款");
        }
        MerchantAccount account = selectAccount(merchantId);
        writeLog(merchantId, LOG_WITHDRAW_PAID, amount.negate(), account.getAvailableAmount(), refNo, remark);
        return account;
    }

    private void writeLog(Long merchantId, String type, BigDecimal amount, BigDecimal balanceAfter,
                          String refNo, String remark) {
        MerchantWalletLog log = new MerchantWalletLog();
        log.setMerchantId(merchantId);
        log.setType(type);
        log.setAmount(amount);
        log.setBalanceAfter(balanceAfter == null ? BigDecimal.ZERO : balanceAfter);
        log.setRefNo(refNo);
        log.setRemark(remark);
        log.setCreateTime(LocalDateTime.now());
        walletLogMapper.insert(log);
    }
}
