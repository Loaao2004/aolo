package com.aolo.trade.review.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 商品收藏。
 */
@Data
@TableName("product_favorite")
public class ProductFavorite {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long memberId;

    private Long productId;

    private LocalDateTime createTime;
}
