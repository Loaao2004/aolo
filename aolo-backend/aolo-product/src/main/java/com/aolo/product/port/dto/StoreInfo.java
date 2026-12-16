package com.aolo.product.port.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品域端口 DTO：店铺信息（字段名与对外 StoreVO 契约保持一致）。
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
