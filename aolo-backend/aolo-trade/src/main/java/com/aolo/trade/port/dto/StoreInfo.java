package com.aolo.trade.port.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 交易域端口 DTO：店铺信息（由 account 域适配器映射）。
 */
@Data
public class StoreInfo {

    private Long id;
    private Long merchantId;
    private String storeName;
    private String logo;
    private String description;
    private String status;
    private BigDecimal shippingFee;
    private BigDecimal freeShippingThreshold;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
