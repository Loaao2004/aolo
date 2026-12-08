package com.aolo.account.platform.audit.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台审核历史（商家审核、商品审核、违规下架）。
 */
@Data
@TableName("audit_history")
public class AuditHistory {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String bizType;

    private Long bizId;

    private Long merchantId;

    private String bizNo;

    private String bizName;

    private String action;

    private String remark;

    private Long operatorId;

    private String operatorName;

    private LocalDateTime createTime;
}
