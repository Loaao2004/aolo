package com.aolo.trade.aftersale.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 售后商品明细。
 */
@Data
@TableName("after_sale_item")
public class AfterSaleItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long afterSaleId;

    private Long orderItemId;

    private Long skuId;

    private String productName;

    private String skuSpec;

    private String productImage;

    private BigDecimal price;

    private Integer quantity;

    private BigDecimal refundAmount;

    private LocalDateTime createTime;
}
