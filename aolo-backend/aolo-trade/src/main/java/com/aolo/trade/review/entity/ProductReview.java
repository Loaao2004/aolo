package com.aolo.trade.review.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商品评价。
 */
@Data
@TableName("product_review")
public class ProductReview {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long orderItemId;

    private Long mainOrderId;

    private Long subOrderId;

    private Long productId;

    private Long skuId;

    private Long memberId;

    private Long merchantId;

    private Long storeId;

    private String productName;

    private String productImage;

    private String skuSpec;

    private Integer rating;

    private String content;

    private String images;

    private Boolean anonymous;

    /** PUBLISHED / HIDDEN。 */
    private String status;

    private String merchantReply;

    private LocalDateTime replyTime;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
