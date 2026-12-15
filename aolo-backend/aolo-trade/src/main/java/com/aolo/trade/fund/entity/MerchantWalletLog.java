package com.aolo.trade.fund.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家资金流水。
 */
@Data
@TableName("merchant_wallet_log")
public class MerchantWalletLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long merchantId;

    /** SETTLEMENT_IN / WITHDRAW_APPLY / WITHDRAW_REJECT / WITHDRAW_PAID / REFUND_ADJUST */
    private String type;

    private BigDecimal amount;

    private BigDecimal balanceAfter;

    private String refNo;

    private String remark;

    private LocalDateTime createTime;
}
