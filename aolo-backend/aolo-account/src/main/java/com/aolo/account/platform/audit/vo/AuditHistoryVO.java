package com.aolo.account.platform.audit.vo;

import com.aolo.account.platform.audit.entity.AuditHistory;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 审核历史返回对象。
 */
@Data
public class AuditHistoryVO {

    private Long id;
    private String bizType;
    private Long bizId;
    private Long merchantId;
    private String bizNo;
    private String bizName;
    private String action;
    private String remark;
    private String operatorName;
    private LocalDateTime createTime;

    public static AuditHistoryVO from(AuditHistory history) {
        AuditHistoryVO vo = new AuditHistoryVO();
        vo.setId(history.getId());
        vo.setBizType(history.getBizType());
        vo.setBizId(history.getBizId());
        vo.setMerchantId(history.getMerchantId());
        vo.setBizNo(history.getBizNo());
        vo.setBizName(history.getBizName());
        vo.setAction(history.getAction());
        vo.setRemark(history.getRemark());
        vo.setOperatorName(history.getOperatorName());
        vo.setCreateTime(history.getCreateTime());
        return vo;
    }
}
