package com.aolo.trade.review.vo;

import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 商品评价。
 */
@Data
public class ReviewVO {

    private Long id;

    private Integer rating;

    private String content;

    private List<String> images;

    private Boolean anonymous;

    private String memberName;

    private String merchantReply;

    private LocalDateTime replyTime;

    private LocalDateTime createTime;

    private Long productId;

    private String productName;

    private String productImage;

    private String skuSpec;

    private String orderNo;

    private String subOrderNo;

    private Long orderItemId;
}
