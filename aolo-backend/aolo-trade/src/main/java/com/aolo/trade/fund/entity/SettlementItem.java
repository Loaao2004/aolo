package com.aolo.trade.fund.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 结算单明细。
 */
@Data
@TableName("settlement_item")
public class SettlementItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long billId;

    private Long commissionRecordId;

    private Long orderSubId;

    private String orderSubNo;

    private BigDecimal orderAmount;

    private BigDecimal commissionAmount;

    private BigDecimal settlementAmount;

    private LocalDateTime createTime;
}
