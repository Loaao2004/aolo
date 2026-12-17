package com.aolo.trade.order.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 店铺子订单。
 */
@Data
@TableName("order_sub")
public class OrderSub {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String subOrderNo;

    private Long mainOrderId;

    private Long storeId;

    /** Phase 3.6：店铺名称快照（下单时固化，店铺改名不影响历史订单展示）。 */
    private String storeName;

    private Long merchantId;

    private BigDecimal totalAmount;

    private BigDecimal shippingFee;

    private BigDecimal payAmount;

    private String status;

    private String logisticsCompany;

    private String logisticsNo;

    private LocalDateTime shipTime;

    private LocalDateTime receiveTime;

    private String cancelReason;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
