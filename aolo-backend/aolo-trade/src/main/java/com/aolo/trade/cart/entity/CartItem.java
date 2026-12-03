package com.aolo.trade.cart.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 买家购物车项。
 */
@Data
@TableName("cart_item")
public class CartItem {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long memberId;

    private Long storeId;

    private Long productId;

    private Long skuId;

    private Integer quantity;

    private Boolean checked;

    private LocalDateTime createTime;

    private LocalDateTime updateTime;
}
