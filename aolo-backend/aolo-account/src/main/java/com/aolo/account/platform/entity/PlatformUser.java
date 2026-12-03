package com.aolo.account.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台员工账号。
 */
@Data
@TableName("platform_user")
public class PlatformUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String password;

    private String roleKey;

    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
