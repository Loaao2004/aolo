package com.aolo.trade.aftersale.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 售后列表项。
 */
@Data
public class AfterSaleListVO {

    private String afterSaleNo;

    private String orderNo;

    private String subOrderNo;

    private String type;

    private String status;

    private String reason;

    private BigDecimal refundAmount;

    private Long memberId;

    private Long merchantId;

    private Long storeId;

    private String storeName;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
