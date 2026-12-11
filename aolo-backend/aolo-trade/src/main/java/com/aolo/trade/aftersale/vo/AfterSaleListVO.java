package com.aolo.trade.aftersale.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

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

    /** 售后商品摘要。 */
    private List<AfterSaleItemVO> items;

    /** 售后商品总件数（数量求和）。 */
    private Integer itemCount;
}
