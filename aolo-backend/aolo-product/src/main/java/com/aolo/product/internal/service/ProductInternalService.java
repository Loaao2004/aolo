package com.aolo.product.internal.service;

import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.internal.dto.ProductInternalVO;
import com.aolo.product.internal.dto.SkuInternalVO;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.entity.ProductSku;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.mapper.ProductSkuMapper;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Phase 3.4：商品域内部 API 服务（供交易域经 ProductInternalClient / InventoryPort / ProductCatalogPort 调用）。
 * 库存操作复用 product_sku 原子 SQL（预占/释放/确认/回补），商品/规格/隐藏分类查询口径与拆分前本地适配器一致。
 */
@Service
public class ProductInternalService {

    private final ProductMapper productMapper;
    private final ProductSkuMapper productSkuMapper;
    private final CategoryService categoryService;

    public ProductInternalService(ProductMapper productMapper,
                                  ProductSkuMapper productSkuMapper,
                                  CategoryService categoryService) {
        this.productMapper = productMapper;
        this.productSkuMapper = productSkuMapper;
        this.categoryService = categoryService;
    }

    public ProductInternalVO findProduct(Long productId) {
        return toProductVO(productMapper.selectById(productId));
    }

    public List<ProductInternalVO> findProducts(List<Long> productIds) {
        List<Long> ids = normalizeIds(productIds);
        if (ids.isEmpty()) {
            return List.of();
        }
        return productMapper.selectBatchIds(ids).stream().map(ProductInternalService::toProductVO).toList();
    }

    public SkuInternalVO findSku(Long skuId) {
        return toSkuVO(productSkuMapper.selectById(skuId));
    }

    public List<SkuInternalVO> findSkus(List<Long> skuIds) {
        List<Long> ids = normalizeIds(skuIds);
        if (ids.isEmpty()) {
            return List.of();
        }
        return productSkuMapper.selectBatchIds(ids).stream().map(ProductInternalService::toSkuVO).toList();
    }

    public Set<Long> hiddenCategoryIds() {
        return categoryService.hiddenCategoryIds();
    }

    public int lockStock(Long skuId, Integer quantity) {
        return productSkuMapper.lockStock(skuId, requireQuantity(quantity));
    }

    public int releaseStock(Long skuId, Integer quantity) {
        return productSkuMapper.releaseStock(skuId, requireQuantity(quantity));
    }

    public int confirmStock(Long skuId, Integer quantity) {
        return productSkuMapper.confirmStock(skuId, requireQuantity(quantity));
    }

    public int restoreStock(Long skuId, Integer quantity) {
        return productSkuMapper.restoreStock(skuId, requireQuantity(quantity));
    }

    private int requireQuantity(Integer quantity) {
        if (quantity == null || quantity <= 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "库存数量必须大于 0");
        }
        return quantity;
    }

    private static List<Long> normalizeIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return List.of();
        }
        Set<Long> unique = new LinkedHashSet<>();
        for (Long id : ids) {
            if (id != null) {
                unique.add(id);
            }
        }
        return new ArrayList<>(unique);
    }

    private static ProductInternalVO toProductVO(Product product) {
        if (product == null) {
            return null;
        }
        ProductInternalVO vo = new ProductInternalVO();
        vo.setId(product.getId());
        vo.setStoreId(product.getStoreId());
        vo.setMerchantId(product.getMerchantId());
        vo.setCategoryId(product.getCategoryId());
        vo.setName(product.getName());
        vo.setSubtitle(product.getSubtitle());
        vo.setMainImage(product.getMainImage());
        vo.setMinPrice(product.getMinPrice());
        vo.setMaxPrice(product.getMaxPrice());
        vo.setAuditStatus(product.getAuditStatus());
        vo.setSaleStatus(product.getSaleStatus());
        vo.setOnSaleTime(product.getOnSaleTime());
        return vo;
    }

    private static SkuInternalVO toSkuVO(ProductSku sku) {
        if (sku == null) {
            return null;
        }
        SkuInternalVO vo = new SkuInternalVO();
        vo.setId(sku.getId());
        vo.setProductId(sku.getProductId());
        vo.setSkuCode(sku.getSkuCode());
        vo.setSpecJson(sku.getSpecJson());
        vo.setSpecText(sku.getSpecText());
        vo.setPrice(sku.getPrice());
        vo.setStock(sku.getStock());
        vo.setLockedStock(sku.getLockedStock());
        vo.setStatus(sku.getStatus());
        return vo;
    }
}
