package com.aolo.integration.account.dto;

import lombok.Data;

/**
 * 审核历史写入命令（商品审核/强制下架等 → 账户域审计）。
 */
@Data
public class AuditHistoryRecordCommand {

    private String bizType;
    private Long bizId;
    private Long merchantId;
    private String bizNo;
    private String bizName;
    private String action;
    private String remark;
    private Long operatorId;
}
