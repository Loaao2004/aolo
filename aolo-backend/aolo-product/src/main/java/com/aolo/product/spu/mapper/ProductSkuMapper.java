package com.aolo.product.spu.mapper;

import com.aolo.product.spu.entity.ProductSku;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Update;

@Mapper
public interface ProductSkuMapper extends BaseMapper<ProductSku> {

    /**
     * 原子预占库存：只有可售库存足够时才成功。
     */
    @Update("UPDATE product_sku SET locked_stock = locked_stock + #{quantity} "
            + "WHERE id = #{skuId} AND status = 'NORMAL' AND stock - locked_stock >= #{quantity}")
    int lockStock(@Param("skuId") Long skuId, @Param("quantity") int quantity);

    /**
     * 释放预占库存。
     */
    @Update("UPDATE product_sku SET locked_stock = locked_stock - #{quantity} "
            + "WHERE id = #{skuId} AND locked_stock >= #{quantity}")
    int releaseStock(@Param("skuId") Long skuId, @Param("quantity") int quantity);

    /**
     * 支付成功：扣减实际库存和预占库存。
     */
    @Update("UPDATE product_sku SET stock = stock - #{quantity}, locked_stock = locked_stock - #{quantity} "
            + "WHERE id = #{skuId} AND locked_stock >= #{quantity} AND stock >= #{quantity}")
    int confirmStock(@Param("skuId") Long skuId, @Param("quantity") int quantity);

    /**
     * 平台强制关闭已支付订单时回补库存。
     */
    @Update("UPDATE product_sku SET stock = stock + #{quantity} WHERE id = #{skuId}")
    int restoreStock(@Param("skuId") Long skuId, @Param("quantity") int quantity);
}
