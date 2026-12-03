package com.aolo.trade.cart.mapper;

import com.aolo.trade.cart.entity.CartItem;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;

/**
 * 购物车项 Mapper。
 */
@Mapper
public interface CartItemMapper extends BaseMapper<CartItem> {
}
