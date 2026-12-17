package com.aolo.integration.trade;

import com.aolo.client.product.ProductInternalClient;
import com.aolo.client.product.dto.ProductDto;
import com.aolo.client.product.dto.SkuDto;
import com.aolo.trade.port.ProductCatalogPort;
import com.aolo.trade.port.dto.ProductInfo;
import com.aolo.trade.port.dto.SkuInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * trade.ProductCatalogPort 适配：经商品服务内部 API 查询商品/规格/隐藏分类（Phase 3.4）。
 */
@Component
public class TradeProductCatalogAdapter implements ProductCatalogPort {

    private final ProductInternalClient productInternalClient;

    public TradeProductCatalogAdapter(ProductInternalClient productInternalClient) {
        this.productInternalClient = productInternalClient;
    }

    @Override
    public ProductInfo findProduct(Long productId) {
        return toProductInfo(productInternalClient.findProduct(productId));
    }

    @Override
    public Map<Long, ProductInfo> findProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, ProductInfo> result = new LinkedHashMap<>();
        for (Map.Entry<Long, ProductDto> entry : productInternalClient.findProducts(productIds).entrySet()) {
            result.put(entry.getKey(), toProductInfo(entry.getValue()));
        }
        return result;
    }

    @Override
    public SkuInfo findSku(Long skuId) {
        return toSkuInfo(productInternalClient.findSku(skuId));
    }

    @Override
    public Map<Long, SkuInfo> findSkus(Collection<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, SkuInfo> result = new LinkedHashMap<>();
        for (Map.Entry<Long, SkuDto> entry : productInternalClient.findSkus(skuIds).entrySet()) {
            result.put(entry.getKey(), toSkuInfo(entry.getValue()));
        }
        return result;
    }

    @Override
    public Set<Long> hiddenCategoryIds() {
        return productInternalClient.hiddenCategoryIds();
    }

    private static ProductInfo toProductInfo(ProductDto product) {
        if (product == null) {
            return null;
        }
        ProductInfo info = new ProductInfo();
        info.setId(product.getId());
        info.setStoreId(product.getStoreId());
        info.setMerchantId(product.getMerchantId());
        info.setCategoryId(product.getCategoryId());
        info.setName(product.getName());
        info.setSubtitle(product.getSubtitle());
        info.setMainImage(product.getMainImage());
        info.setMinPrice(product.getMinPrice());
        info.setMaxPrice(product.getMaxPrice());
        info.setAuditStatus(product.getAuditStatus());
        info.setSaleStatus(product.getSaleStatus());
        info.setOnSaleTime(product.getOnSaleTime());
        return info;
    }

    private static SkuInfo toSkuInfo(SkuDto sku) {
        if (sku == null) {
            return null;
        }
        SkuInfo info = new SkuInfo();
        info.setId(sku.getId());
        info.setProductId(sku.getProductId());
        info.setSkuCode(sku.getSkuCode());
        info.setSpecJson(sku.getSpecJson());
        info.setSpecText(sku.getSpecText());
        info.setPrice(sku.getPrice());
        info.setStock(sku.getStock());
        info.setLockedStock(sku.getLockedStock());
        info.setStatus(sku.getStatus());
        return info;
    }
}
