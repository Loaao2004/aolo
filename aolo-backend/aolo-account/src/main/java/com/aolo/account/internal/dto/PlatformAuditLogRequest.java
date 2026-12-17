package com.aolo.account.internal.dto;

import lombok.Data;

/**
 * 账户域内部 API：平台写操作审计落库请求（操作人用户名/角色由账户域按 userId 补齐）。
 */
@Data
public class PlatformAuditLogRequest {

    private Long userId;
    private String method;
    private String path;
    private String action;
    private String requestBody;
    private Integer statusCode;
    private String errorMsg;
    private String ip;
    private Integer durationMs;
}
