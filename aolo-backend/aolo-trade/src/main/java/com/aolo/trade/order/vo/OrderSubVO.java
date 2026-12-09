package com.aolo.trade.order.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 店铺子订单。
 */
@Data
public class OrderSubVO {

    private Long id;
    private String subOrderNo;
    private Long storeId;
    private String storeName;
    private String status;
    private BigDecimal totalAmount;
    private BigDecimal shippingFee;
    private BigDecimal payAmount;
    private String logisticsCompany;
    private String logisticsNo;
    private LocalDateTime shipTime;
    private LocalDateTime receiveTime;
    private List<OrderItemVO> items;
}
