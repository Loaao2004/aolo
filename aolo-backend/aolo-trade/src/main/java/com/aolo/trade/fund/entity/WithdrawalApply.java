package com.aolo.trade.fund.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家提现申请。
 */
@Data
@TableName("withdrawal_apply")
public class WithdrawalApply {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String applyNo;

    private Long merchantId;

    private BigDecimal amount;

    private String accountName;

    private String accountNo;

    private String bankName;

    /** PENDING / APPROVED / PAID / REJECTED */
    private String status;

    private String rejectReason;

    private LocalDateTime auditTime;

    private LocalDateTime paidTime;

    private String payVoucher;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
