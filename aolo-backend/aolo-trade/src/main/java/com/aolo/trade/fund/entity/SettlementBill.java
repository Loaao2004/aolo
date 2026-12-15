package com.aolo.trade.fund.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 商家结算单（商家 × 账期）。
 */
@Data
@TableName("settlement_bill")
public class SettlementBill {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String billNo;

    private Long merchantId;

    private LocalDate periodStart;

    private LocalDate periodEnd;

    private Integer orderCount;

    private BigDecimal orderAmount;

    private BigDecimal commissionAmount;

    private BigDecimal settlementAmount;

    private BigDecimal adjustmentAmount;

    private BigDecimal payableAmount;

    /** PENDING_AUDIT / APPROVED / REJECTED / PAID */
    private String status;

    private String auditRemark;

    private LocalDateTime auditTime;

    private LocalDateTime paidTime;

    private String payVoucher;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
