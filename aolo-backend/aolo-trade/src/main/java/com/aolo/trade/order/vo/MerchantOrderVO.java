package com.aolo.trade.order.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 商家视角的店铺子订单。
 */
@Data
public class MerchantOrderVO {

    private Long id;
    private String subOrderNo;
    private String mainOrderNo;
    private Long storeId;
    private String storeName;
    private String status;
    private BigDecimal totalAmount;
    private BigDecimal shippingFee;
    private BigDecimal payAmount;
    private String receiverName;
    private String receiverPhone;
    private String receiverAddress;
    private String remark;
    private LocalDateTime createTime;
    private LocalDateTime payTime;
    private LocalDateTime shipTime;
    private LocalDateTime receiveTime;
    private String logisticsCompany;
    private String logisticsNo;
    private List<OrderItemVO> items;

    /** 进行中的售后（无则为 null）。 */
    private Long afterSaleId;
    private String afterSaleNo;
    private String afterSaleType;
    private String afterSaleStatus;
    private String afterSaleReason;
    /** true 表示存在进行中的售后，禁止发货。 */
    private Boolean shippingBlocked;
}
