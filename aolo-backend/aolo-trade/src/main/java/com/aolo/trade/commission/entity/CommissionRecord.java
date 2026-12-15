package com.aolo.trade.commission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 佣金记录，按子订单生成。
 */
@Data
@TableName("commission_record")
public class CommissionRecord {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderSubId;

    private Long merchantId;

    /** 所属结算单ID（SETTLING/SETTLED 时有值）。 */
    private Long settlementId;

    private Long storeId;

    private BigDecimal orderAmount;

    private BigDecimal rate;

    private BigDecimal commissionAmount;

    private String status;

    private LocalDateTime settleTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
