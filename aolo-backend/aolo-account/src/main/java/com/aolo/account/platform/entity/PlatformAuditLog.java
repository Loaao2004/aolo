package com.aolo.account.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台操作审计日志。
 */
@Data
@TableName("platform_audit_log")
public class PlatformAuditLog {

    @TableId(type = IdType.AUTO)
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
}
