package com.aolo.trade.banner.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 首页 Banner。
 */
@Data
@TableName("banner")
public class Banner {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String title;

    private String imageUrl;

    private String linkUrl;

    private String position;

    private Integer sortOrder;

    /** ENABLED / DISABLED。 */
    private String status;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private Long createBy;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
