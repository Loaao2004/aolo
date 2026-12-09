package com.aolo.product.spu.service;

import com.aolo.account.merchant.entity.Merchant;
import com.aolo.account.merchant.entity.Store;
import com.aolo.account.merchant.mapper.MerchantMapper;
import com.aolo.account.merchant.mapper.StoreMapper;
import com.aolo.common.cache.CacheKeys;
import com.aolo.common.cache.CatalogCacheService;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.product.category.entity.Category;
import com.aolo.product.category.mapper.CategoryMapper;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.spu.entity.Product;
import com.aolo.product.spu.mapper.ProductMapper;
import com.aolo.product.spu.vo.ProductCardVO;
import com.aolo.product.spu.vo.ProductDetailVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 买家端公开商品查询服务。
 */
@Service
public class PublicProductService {

    private final ProductMapper productMapper;
    private final StoreMapper storeMapper;
    private final MerchantMapper merchantMapper;
    private final CategoryMapper categoryMapper;
    private final CategoryService categoryService;
    private final ProductAssembler productAssembler;
    private final CatalogCacheService catalogCache;

    public PublicProductService(ProductMapper productMapper,
                                StoreMapper storeMapper,
                                MerchantMapper merchantMapper,
                                CategoryMapper categoryMapper,
                                CategoryService categoryService,
                                ProductAssembler productAssembler,
                                CatalogCacheService catalogCache) {
        this.productMapper = productMapper;
        this.storeMapper = storeMapper;
        this.merchantMapper = merchantMapper;
        this.categoryMapper = categoryMapper;
        this.categoryService = categoryService;
        this.productAssembler = productAssembler;
        this.catalogCache = catalogCache;
    }

    public PageResult<ProductCardVO> page(String keyword,
                                          Long categoryId,
                                          BigDecimal minPrice,
                                          BigDecimal maxPrice,
                                          String sort,
                                          PageQuery pageQuery) {
        String cacheKey = CacheKeys.productList(categoryId, minPrice, maxPrice, keyword, sort,
                pageQuery.getPageNum(), pageQuery.getPageSize());
        PageResult<ProductCardVO> cached = catalogCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        List<Store> openStores = approvedOpenStores();
        if (openStores.isEmpty()) {
            return PageResult.of(pageQuery.getPageNum(), pageQuery.getPageSize(), 0, List.of());
        }
        Set<Long> hiddenCategoryIds = categoryService.hiddenCategoryIds();

        Map<Long, Store> storeMap = openStores.stream()
                .collect(Collectors.toMap(Store::getId, Function.identity()));
        List<Long> openStoreIds = openStores.stream().map(Store::getId).toList();

        List<Long> matchedStoreIds = List.of();
        if (StringUtils.hasText(keyword)) {
            String lower = keyword.toLowerCase();
            matchedStoreIds = openStores.stream()
                    .filter(store -> store.getStoreName() != null
                            && store.getStoreName().toLowerCase().contains(lower))
                    .map(Store::getId)
                    .toList();
        }

        LambdaQueryWrapper<Product> wrapper = new LambdaQueryWrapper<Product>()
                .eq(Product::getAuditStatus, "APPROVED")
                .eq(Product::getSaleStatus, "ON_SALE")
                .in(Product::getStoreId, openStoreIds);

        if (StringUtils.hasText(keyword)) {
            List<Long> storeIds = matchedStoreIds;
            wrapper.and(w -> {
                w.like(Product::getName, keyword).or().like(Product::getSubtitle, keyword);
                if (!storeIds.isEmpty()) {
                    w.or().in(Product::getStoreId, storeIds);
                }
            });
        }

        if (categoryId != null) {
            if (hiddenCategoryIds.contains(categoryId)) {
                return PageResult.of(pageQuery.getPageNum(), pageQuery.getPageSize(), 0, List.of());
            }
            List<Long> categoryIds = categoryIds(categoryId);
            if (categoryIds.isEmpty()) {
                return PageResult.of(pageQuery.getPageNum(), pageQuery.getPageSize(), 0, List.of());
            }
            wrapper.in(Product::getCategoryId, categoryIds);
        }
        if (!hiddenCategoryIds.isEmpty()) {
            wrapper.notIn(Product::getCategoryId, hiddenCategoryIds);
        }
        if (minPrice != null) {
            wrapper.ge(Product::getMaxPrice, minPrice);
        }
        if (maxPrice != null) {
            wrapper.le(Product::getMinPrice, maxPrice);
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
                .map(product -> productAssembler.card(product, storeMap.get(product.getStoreId())))
                .toList());
        PageResult<ProductCardVO> pageResult = PageResult.of(result.getCurrent(), result.getSize(),
                result.getTotal(), list);
        catalogCache.put(cacheKey, pageResult, CatalogCacheService.PRODUCT_LIST_TTL);
        return pageResult;
    }

    public List<ProductCardVO> latest(int limit) {
        PageQuery pageQuery = new PageQuery();
        pageQuery.setPageNum(1);
        pageQuery.setPageSize(Math.min(Math.max(limit, 1), 50));
        return page(null, null, null, null, "latest", pageQuery).getList();
    }

    public ProductDetailVO detail(Long productId) {
        String cacheKey = CacheKeys.productDetail(productId);
        ProductDetailVO cached = catalogCache.get(cacheKey);
        if (cached != null) {
            return cached;
        }
        Product product = productMapper.selectById(productId);
        if (product == null
                || !"APPROVED".equals(product.getAuditStatus())
                || !"ON_SALE".equals(product.getSaleStatus())
                || categoryService.hiddenCategoryIds().contains(product.getCategoryId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在或已下架");
        }
        Store store = storeMapper.selectById(product.getStoreId());
        if (store == null || !"OPEN".equals(store.getStatus())) {
            throw new BizException(ErrorCode.NOT_FOUND, "店铺不存在或已关闭");
        }
        if (!merchantApproved(store.getMerchantId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "商品不存在或已下架");
        }
        ProductDetailVO detail = productAssembler.detail(product);
        detail.setAuditStatus(null);
        detail.setAuditRemark(null);
        detail.setAuditTime(null);
        catalogCache.put(cacheKey, detail, CatalogCacheService.PRODUCT_DETAIL_TTL);
        return detail;
    }

    private List<Store> approvedOpenStores() {
        List<Store> stores = storeMapper.selectList(new LambdaQueryWrapper<Store>()
                .eq(Store::getStatus, "OPEN"));
        if (stores.isEmpty()) {
            return stores;
        }
        List<Long> merchantIds = stores.stream().map(Store::getMerchantId).distinct().toList();
        Set<Long> approvedIds = merchantMapper.selectList(new LambdaQueryWrapper<Merchant>()
                        .in(Merchant::getId, merchantIds)
                        .eq(Merchant::getStatus, "APPROVED"))
                .stream()
                .map(Merchant::getId)
                .collect(Collectors.toSet());
        return stores.stream()
                .filter(store -> approvedIds.contains(store.getMerchantId()))
                .toList();
    }

    private boolean merchantApproved(Long merchantId) {
        Merchant merchant = merchantMapper.selectById(merchantId);
        return merchant != null && "APPROVED".equals(merchant.getStatus());
    }

    private List<Long> categoryIds(Long categoryId) {
        Category current = categoryMapper.selectById(categoryId);
        if (current == null) {
            return List.of();
        }
        List<Category> categories = categoryMapper.selectList(new LambdaQueryWrapper<Category>()
                .and(w -> w.eq(Category::getId, categoryId)
                        .or().likeRight(Category::getPath, current.getPath() + "/")));
        return categories.stream().map(Category::getId).toList();
    }
}
