package com.aolo.trade.review.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 待评价订单项。
 */
@Data
public class PendingReviewVO {

    private Long orderItemId;

    private Long mainOrderId;

    private Long subOrderId;

    private String orderNo;

    private String subOrderNo;

    private Long productId;

    private String productName;

    private String productImage;

    private String skuSpec;

    private BigDecimal price;

    private Integer quantity;

    private LocalDateTime receiveTime;
}
