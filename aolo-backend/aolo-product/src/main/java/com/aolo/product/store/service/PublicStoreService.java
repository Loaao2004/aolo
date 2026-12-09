package com.aolo.product.store.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.account.merchant.vo.StoreVO;
import com.aolo.common.cache.CacheKeys;
import com.aolo.common.cache.CatalogCacheService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.service.ProductAssembler;
import com.aolo.product.spu.vo.ProductCardVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 买家端公开店铺服务。
 */
@Service
public class PublicStoreService {

    private final StoreMapper storeMapper;
    private final MerchantMapper merchantMapper;
    private final ProductMapper productMapper;
    private final CategoryService categoryService;
    private final ProductAssembler productAssembler;
    private final CatalogCacheService catalogCache;

    public PublicStoreService(StoreMapper storeMapper,
                              MerchantMapper merchantMapper,
                              ProductMapper productMapper,
                              CategoryService categoryService,
                              ProductAssembler productAssembler,
                              CatalogCacheService catalogCache) {
        this.storeMapper = storeMapper;
        this.merchantMapper = merchantMapper;
        this.productMapper = productMapper;
        this.categoryService = categoryService;
        this.productAssembler = productAssembler;
        this.catalogCache = catalogCache;
    }

    public List<StoreVO> search(String keyword, int limit) {
        int size = Math.min(Math.max(limit, 1), 50);
        List<Long> approvedMerchantIds = merchantMapper.selectList(new LambdaQueryWrapper<Merchant>()
                        .select(Merchant::getId)
                        .eq(Merchant::getStatus, "APPROVED"))
                .stream()
                .map(Merchant::getId)
                .toList();
        if (approvedMerchantIds.isEmpty()) {
            return List.of();
        }

        LambdaQueryWrapper<Store> wrapper = new LambdaQueryWrapper<Store>()
                .eq(Store::getStatus, "OPEN")
                .in(Store::getMerchantId, approvedMerchantIds);
        if (StringUtils.hasText(keyword)) {
            wrapper.like(Store::getStoreName, keyword);
        }
        wrapper.orderByDesc(Store::getCreateTime).last("LIMIT " + size);
        return storeMapper.selectList(wrapper).stream()
                .map(StoreVO::from)
                .toList();
    }

    public StoreVO detail(Long id) {
        Store store = storeMapper.selectById(id);
        if (store == null || !"OPEN".equals(store.getStatus()) || !merchantApproved(store.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "店铺不存在或已关闭");
        }
        return StoreVO.from(store);
    }

    public PageResult<ProductCardVO> products(Long storeId, String sort, PageQuery pageQuery) {
        Store store = storeMapper.selectById(storeId);
        if (store == null || !"OPEN".equals(store.getStatus()) || !merchantApproved(store.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "店铺不存在或已关闭");
        }
        String cacheKey = CacheKeys.storeProducts(storeId, sort,
                pageQuery.getPageNum(), pageQuery.getPageSize());
        PageResult<ProductCardVO> cached = catalogCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }

        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<Product>()
                .eq(Product::getStoreId, storeId)
                .eq(Product::getAuditStatus, "APPROVED")
                .eq(Product::getSaleStatus, "ON_SALE");
        Set<Long> hiddenCategoryIds = categoryService.hiddenCategoryIds();
        if (!hiddenCategoryIds.isEmpty()) {
            wrapper.notIn(Product::getCategoryId, hiddenCategoryIds);
        }
        if ("priceAsc".equals(sort)) {
            wrapper.orderByAsc(Product::getMinPrice).orderByDesc(Product::getId);
        } else if ("priceDesc".equals(sort)) {
            wrapper.orderByDesc(Product::getMinPrice).orderByDesc(Product::getId);
        } else {
            wrapper.orderByDesc(Product::getOnSaleTime).orderByDesc(Product::getId);
        }

        Page<Product> page = new Page<>(pageQuery.getPageNum(), pageQuery.getPageSize());
        Page<Product> result = productMapper.selectPage(page, wrapper);
        List<ProductCardVO> list = new ArrayList<>(result.getRecords().stream()
                .map(product -> productAssembler.card(product, store))
                .toList());
        PageResult<ProductCardVO> pageResult = PageResult.of(result.getCurrent(), result.getSize(),
                result.getTotal(), list);
        catalogCache.put(cacheKey, pageResult, CatalogCacheService.PRODUCT_LIST_TTL);
        return pageResult;
    }

    private boolean merchantApproved(Long merchantId) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        return merchant != null && "APPROVED".equals(merchant.getStatus());
    }
}
