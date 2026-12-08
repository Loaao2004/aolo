package com.aolo.account.platform.vo;

import com.aolo.account.platform.entity.PlatformAuditLog;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台审计日志返回对象。
 */
@Data
public class PlatformAuditLogVO {

    private Long id;
    private Long userId;
    private String username;
    private String roleKey;
    private String method;
    private String path;
    private String action;
    private String requestBody;
    private Integer statusCode;
    private String errorMsg;
    private String ip;
    private Integer durationMs;
    private LocalDateTime createTime;

    public static PlatformAuditLogVO from(PlatformAuditLog log) {
        PlatformAuditLogVO vo = new PlatformAuditLogVO();
        vo.setId(log.getId());
        vo.setUserId(log.getUserId());
        vo.setUsername(log.getUsername());
        vo.setRoleKey(log.getRoleKey());
        vo.setMethod(log.getMethod());
        vo.setPath(log.getPath());
        vo.setAction(log.getAction());
        vo.setRequestBody(log.getRequestBody());
        vo.setStatusCode(log.getStatusCode());
        vo.setErrorMsg(log.getErrorMsg());
        vo.setIp(log.getIp());
        vo.setDurationMs(log.getDurationMs());
        vo.setCreateTime(log.getCreateTime());
        return vo;
    }
}
