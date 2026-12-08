package com.aolo.trade.seckill.vo;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 秒杀活动列表视图。
 */
@Data
public class SeckillActivityVO {

    private Long id;

    private String name;

    private String description;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String status;

    private Integer itemCount;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
