package com.aolo.integration.trade;

import com.aolo.client.product.ProductInternalClient;
import com.aolo.trade.port.InventoryPort;
import org.springframework.stereotype.Component;

/**
 * trade.InventoryPort 适配：经商品服务内部 API 执行库存原子操作（Phase 3.4，库存归 product-service）。
 */
@Component
public class TradeInventoryAdapter implements InventoryPort {

    private final ProductInternalClient productInternalClient;

    public TradeInventoryAdapter(ProductInternalClient productInternalClient) {
        this.productInternalClient = productInternalClient;
    }

    @Override
    public int lockStock(Long skuId, int quantity) {
        return productInternalClient.lockStock(skuId, quantity);
    }

    @Override
    public int releaseStock(Long skuId, int quantity) {
        return productInternalClient.releaseStock(skuId, quantity);
    }

    @Override
    public int confirmStock(Long skuId, int quantity) {
        return productInternalClient.confirmStock(skuId, quantity);
    }

    @Override
    public int restoreStock(Long skuId, int quantity) {
        return productInternalClient.restoreStock(skuId, quantity);
    }
}
