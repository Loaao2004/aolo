package com.aolo.integration.trade;

import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.trade.port.InventoryPort;
import org.springframework.stereotype.Component;

/**
 * trade.InventoryPort 的本地适配：委托 product 域 ProductSkuMapper 原子 SQL。
 */
@Component
public class TradeInventoryAdapter implements InventoryPort {

    private final ProductSkuMapper productSkuMapper;

    public TradeInventoryAdapter(ProductSkuMapper productSkuMapper) {
        this.productSkuMapper = productSkuMapper;
    }

    @Override
    public int lockStock(Long skuId, int quantity) {
        return productSkuMapper.lockStock(skuId, quantity);
    }

    @Override
    public int releaseStock(Long skuId, int quantity) {
        return productSkuMapper.releaseStock(skuId, quantity);
    }

    @Override
    public int confirmStock(Long skuId, int quantity) {
        return productSkuMapper.confirmStock(skuId, quantity);
    }

    @Override
    public int restoreStock(Long skuId, int quantity) {
        return productSkuMapper.restoreStock(skuId, quantity);
    }
}
