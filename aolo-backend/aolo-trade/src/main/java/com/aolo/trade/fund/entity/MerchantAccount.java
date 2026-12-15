package com.aolo.trade.fund.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商家资金账户（与商家 1:1）。
 */
@Data
@TableName("merchant_account")
public class MerchantAccount {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long merchantId;

    private BigDecimal availableAmount;

    private BigDecimal frozenAmount;

    private BigDecimal totalIncome;

    private BigDecimal totalWithdrawn;

    private Integer version;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
