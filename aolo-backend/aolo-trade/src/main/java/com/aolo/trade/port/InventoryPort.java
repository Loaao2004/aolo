package com.aolo.trade.port;

/**
 * 交易域调用商品域库存的原子操作端口。
 * 返回值语义与 product_sku 原子 SQL 一致：影响行数，0 表示条件不满足（库存不足/状态不允许等）。
 */
public interface InventoryPort {

    /**
     * 原子预占库存：只有可售库存足够时才成功。
     */
    int lockStock(Long skuId, int quantity);

    /**
     * 释放预占库存。
     */
    int releaseStock(Long skuId, int quantity);

    /**
     * 支付成功：扣减实际库存和预占库存。
     */
    int confirmStock(Long skuId, int quantity);

    /**
     * 平台强制关闭已支付订单/退款回补库存。
     */
    int restoreStock(Long skuId, int quantity);
}
