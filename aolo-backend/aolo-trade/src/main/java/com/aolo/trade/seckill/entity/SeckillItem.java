package com.aolo.trade.seckill.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 秒杀商品。
 */
@Data
@TableName("seckill_item")
public class SeckillItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long activityId;

    private Long productId;

    private Long skuId;

    private BigDecimal seckillPrice;

    private Integer seckillStock;

    private Integer soldCount;

    private Integer perMemberLimit;

    private Integer sortOrder;

    /** ENABLED / DISABLED。 */
    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
