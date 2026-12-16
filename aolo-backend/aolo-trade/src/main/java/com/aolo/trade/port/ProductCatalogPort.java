package com.aolo.trade.port;

import com.aolo.trade.port.dto.ProductInfo;
import com.aolo.trade.port.dto.SkuInfo;

import java.util.Collection;
import java.util.Map;
import java.util.Set;

/**
 * 交易域查询商品域（商品/规格/类目）的端口。
 */
public interface ProductCatalogPort {

    ProductInfo findProduct(Long productId);

    Map<Long, ProductInfo> findProducts(Collection<Long> productIds);

    SkuInfo findSku(Long skuId);

    Map<Long, SkuInfo> findSkus(Collection<Long> skuIds);

    /**
     * 买家端应隐藏的分类 ID（分类自身或祖先分类被禁用）。
     */
    Set<Long> hiddenCategoryIds();
}
