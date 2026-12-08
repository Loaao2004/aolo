package com.aolo.account.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台角色。
 */
@Data
@TableName("platform_role")
public class PlatformRole {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String roleKey;

    private String roleName;

    private String description;

    private Integer builtIn;

    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
