package com.aolo.product.spu.service;

import com.aolo.common.cache.CatalogCacheService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.vo.ProductDetailVO;
import com.aolo.product.spu.vo.ProductMerchantVO;
import com.aolo.product.category.entity.Category;
import com.aolo.product.category.mapper.CategoryMapper;
import com.aolo.product.port.PlatformAuthorityPort;
import com.aolo.product.port.StoreQueryPort;
import com.aolo.product.port.dto.StoreInfo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 平台商品审核服务。
 */
@Service
public class PlatformProductService {

    private final ProductMapper productMapper;
    private final StoreQueryPort storeQueryPort;
    private final ProductAssembler productAssembler;
    private final PlatformAuthorityPort platformAuthorityPort;
    private final CatalogCacheService catalogCache;
    private final CategoryMapper categoryMapper;

    public PlatformProductService(ProductMapper productMapper,
                                  StoreQueryPort storeQueryPort,
                                  ProductAssembler productAssembler,
                                  PlatformAuthorityPort platformAuthorityPort,
                                  CatalogCacheService catalogCache,
                                  CategoryMapper categoryMapper) {
        this.productMapper = productMapper;
        this.storeQueryPort = storeQueryPort;
        this.productAssembler = productAssembler;
        this.platformAuthorityPort = platformAuthorityPort;
        this.catalogCache = catalogCache;
        this.categoryMapper = categoryMapper;
    }

    public PageResult<ProductMerchantVO> page(String auditStatus, String keyword, PageQuery pageQuery) {
        Page<Product> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<>();
        if (StringUtils.hasText(auditStatus)) {
            wrapper.eq(Product::getAuditStatus, auditStatus);
        }
        if (StringUtils.hasText(keyword)) {
            wrapper.and(w -> w.like(Product::getName, keyword).or().like(Product::getSubtitle, keyword));
        }
        wrapper.orderByDesc(Product::getCreateTime);

        Page<Product> result = productMapper.selectPage(page, wrapper);
        List<ProductMerchantVO> list = result.getRecords().stream()
                .map(product -> {
                    StoreInfo store = storeQueryPort.findStore(product.getStoreId());
                    return productAssembler.merchantCard(product, store);
                })
                .toList();
        fillCategoryNames(list);
        return PageResult.of(result.getCurrent(), result.getSize(), result.getTotal(), list);
    }

    /**
     * 批量补分类名，避免逐行查询。
     */
    private void fillCategoryNames(List<ProductMerchantVO> list) {
        Set<Long> categoryIds = list.stream()
                .map(ProductMerchantVO::getCategoryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (categoryIds.isEmpty()) {
            return;
        }
        Map<Long, String> names = categoryMapper.selectBatchIds(categoryIds).stream()
                .collect(Collectors.toMap(Category::getId, Category::getName, (a, b) -> a));
        list.forEach(vo -> vo.setCategoryName(names.get(vo.getCategoryId())));
    }

    public ProductDetailVO detail(Long productId) {
        return productAssembler.detail(getProduct(productId));
    }

    @Transactional
    public void approve(Long productId, Long operatorId) {
        Product product = getProduct(productId);
        if (!"PENDING".equals(product.getAuditStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前商品不在待审核状态");
        }
        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getAuditStatus, "APPROVED")
                .set(Product::getAuditRemark, "")
                .set(Product::getAuditTime, LocalDateTime.now()));
        platformAuthorityPort.recordAudit("PRODUCT", productId, product.getMerchantId(), String.valueOf(productId),
                product.getName(), "APPROVE", null, operatorId);
        catalogCache.evictProductChanged(productId);
    }

    @Transactional
    public void reject(Long productId, String remark, Long operatorId) {
        Product product = getProduct(productId);
        if (!"PENDING".equals(product.getAuditStatus())) {
            throw new BizException(ErrorCode.CONFLICT, "当前商品不在待审核状态");
        }
        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getAuditStatus, "REJECTED")
                .set(Product::getAuditRemark, remark == null ? "" : remark)
                .set(Product::getAuditTime, LocalDateTime.now())
                .set(Product::getSaleStatus, "OFF_SHELF"));
        platformAuthorityPort.recordAudit("PRODUCT", productId, product.getMerchantId(), String.valueOf(productId),
                product.getName(), "REJECT", remark, operatorId);
        catalogCache.evictProductChanged(productId);
    }

    @Transactional
    public void forceOffShelf(Long productId, String reason, Long operatorId) {
        Product product = getProduct(productId);
        productMapper.update(null, new LambdaUpdateWrapper<Product>()
                .eq(Product::getId, productId)
                .set(Product::getSaleStatus, "OFF_SHELF"));
        platformAuthorityPort.recordAudit("PRODUCT", productId, product.getMerchantId(), String.valueOf(productId),
                product.getName(), "FORCE_OFF_SHELF", reason, operatorId);
        catalogCache.evictProductChanged(productId);
    }

    private Product getProduct(Long productId) {
        Product product = productMapper.selectById(productId);
        if (product == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在");
        }
        return product;
    }
}
