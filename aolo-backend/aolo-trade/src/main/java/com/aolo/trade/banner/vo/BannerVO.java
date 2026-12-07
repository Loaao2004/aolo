package com.aolo.trade.banner.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * Banner 视图。
 */
@Data
public class BannerVO {

    private Long id;

    private String title;

    private String imageUrl;

    private String linkUrl;

    private String position;

    private Integer sortOrder;

    private String status;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
