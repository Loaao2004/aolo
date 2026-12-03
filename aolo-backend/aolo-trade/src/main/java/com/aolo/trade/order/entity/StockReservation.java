package com.aolo.trade.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库存预占记录。
 */
@Data
@TableName("stock_reservation")
public class StockReservation {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String reservationNo;

    private Long mainOrderId;

    private Long subOrderId;

    private Long orderItemId;

    private Long skuId;

    private Integer quantity;

    private String status;

    private LocalDateTime expireTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
