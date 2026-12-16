package com.aolo.integration.trade;

import com.aolo.product.category.service.CategoryService;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.entity.ProductSku;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import com.aolo.trade.port.ProductCatalogPort;
import com.aolo.trade.port.dto.ProductInfo;
import com.aolo.trade.port.dto.SkuInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * trade.ProductCatalogPort 的本地适配：委托 product 域 Mapper / CategoryService。
 */
@Component
public class TradeProductCatalogAdapter implements ProductCatalogPort {

    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final CategoryService categoryService;

    public TradeProductCatalogAdapter(ProductMapper productMapper,
                                      ProductSkuMapper productSkuMapper,
                                      CategoryService categoryService) {
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.categoryService = categoryService;
    }

    @Override
    public ProductInfo findProduct(Long productId) {
        return toProductInfo(productMapper.selectById(productId));
    }

    @Override
    public Map<Long, ProductInfo> findProducts(Collection<Long> productIds) {
        if (productIds == null || productIds.isEmpty()) {
            return Map.of();
        }
        return productMapper.selectBatchIds(productIds).stream()
                .collect(Collectors.toMap(Product::getId, TradeProductCatalogAdapter::toProductInfo, (a, b) -> a));
    }

    @Override
    public SkuInfo findSku(Long skuId) {
        return toSkuInfo(productSkuMapper.selectById(skuId));
    }

    @Override
    public Map<Long, SkuInfo> findSkus(Collection<Long> skuIds) {
        if (skuIds == null || skuIds.isEmpty()) {
            return Map.of();
        }
        return productSkuMapper.selectBatchIds(skuIds).stream()
                .collect(Collectors.toMap(ProductSku::getId, TradeProductCatalogAdapter::toSkuInfo, (a, b) -> a));
    }

    @Override
    public Set<Long> hiddenCategoryIds() {
        return categoryService.hiddenCategoryIds();
    }

    private static ProductInfo toProductInfo(Product product) {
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

    private static SkuInfo toSkuInfo(ProductSku sku) {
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
