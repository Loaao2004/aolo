package com.aolo.integration.account.dto;

import lombok.Data;

/**
 * 平台写操作审计落库命令（操作人用户名/角色由账户服务按 userId 补齐）。
 */
@Data
public class PlatformAuditCommand {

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
