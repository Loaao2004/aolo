package com.aolo.trade.aftersale.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 售后操作日志。
 */
@Data
@TableName("after_sale_log")
public class AfterSaleLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long afterSaleId;

    /** MEMBER / MERCHANT / PLATFORM / SYSTEM */
    private String operatorType;

    private Long operatorId;

    private String action;

    private String fromStatus;

    private String toStatus;

    private String remark;

    private LocalDateTime createTime;
}
