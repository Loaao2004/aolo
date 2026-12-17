package com.aolo.integration.account.dto;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 账户服务内部 API 返回的店铺信息。
 */
@Data
public class AccountStore {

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
