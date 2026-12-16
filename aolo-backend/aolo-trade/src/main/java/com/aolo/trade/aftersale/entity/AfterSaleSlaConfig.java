package com.aolo.trade.aftersale.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 售后 SLA 阈值配置（单行表，id 固定 1）。
 */
@Data
@TableName("after_sale_sla_config")
public class AfterSaleSlaConfig {

    @TableId(type = IdType.INPUT)
    private Long id;

    /** 预警阈值（小时）：等待达到该值 SLA 级别为 WARN。 */
    private Integer warnHours;

    /** 超时阈值（小时）：等待达到该值 SLA 级别为 OVERDUE。 */
    private Integer overdueHours;

    /** 最后修改的平台账号 ID。 */
    private Long updateBy;

    private LocalDateTime updateTime;
}
