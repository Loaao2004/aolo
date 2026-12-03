package com.aolo.trade.commission.vo;

import com.aolo.trade.commission.entity.CommissionRule;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 佣金规则返回对象。
 */
@Data
public class CommissionRuleVO {

    private BigDecimal rate;
    private String status;
    private LocalDateTime effectiveTime;

    public static CommissionRuleVO from(CommissionRule rule) {
        CommissionRuleVO vo = new CommissionRuleVO();
        vo.setRate(rule.getRate());
        vo.setStatus(rule.getStatus());
        vo.setEffectiveTime(rule.getEffectiveTime());
        return vo;
    }

    public static CommissionRuleVO defaultRule(BigDecimal rate) {
        CommissionRuleVO vo = new CommissionRuleVO();
        vo.setRate(rate);
        vo.setStatus("NORMAL");
        return vo;
    }
}
