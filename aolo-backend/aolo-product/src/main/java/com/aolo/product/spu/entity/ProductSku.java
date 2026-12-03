package com.aolo.product.spu.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 商品 SKU。
 */
@Data
@TableName("product_sku")
public class ProductSku {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long productId;

    private String skuCode;

    private String specJson;

    private String specText;

    private BigDecimal price;

    private Integer stock;

    private Integer lockedStock;

    private String status;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
