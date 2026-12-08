package com.aolo.account.platform.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 平台菜单/权限项。
 */
@Data
@TableName("platform_menu")
public class PlatformMenu {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long parentId;

    private String menuKey;

    private String name;

    private String path;

    private String permission;

    private String type;

    private String icon;

    private Integer sortOrder;

    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
