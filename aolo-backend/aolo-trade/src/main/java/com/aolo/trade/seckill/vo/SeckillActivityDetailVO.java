package com.aolo.trade.seckill.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 秒杀活动详情视图。
 */
@Data
public class SeckillActivityDetailVO {

    private Long id;

    private String name;

    private String description;

    private LocalDateTime startTime;

    private LocalDateTime endTime;

    private String status;

    /** UPCOMING / ONGOING / ENDED / DISABLED。 */
    private String phase;

    private LocalDateTime serverTime;

    private List<SeckillItemVO> items;
}
