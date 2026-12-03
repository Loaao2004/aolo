package com.aolo.trade.commission.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 平台佣金规则。
 */
@Data
@TableName("commission_rule")
public class CommissionRule {

    @TableId(type = IdType.AUTO)
    private Long id;

    private BigDecimal rate;

    private String status;

    private LocalDateTime effectiveTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
