package com.aolo.account.internal.dto;

import lombok.Data;

/**
 * 账户域内部 API：写入审核历史请求（商品域审核/强制下架等平台动作）。
 */
@Data
public class AuditHistoryRecordRequest {

    private String bizType;
    private Long bizId;
    private Long merchantId;
    private String bizNo;
    private String bizName;
    private String action;
    private String remark;
    private Long operatorId;
}
