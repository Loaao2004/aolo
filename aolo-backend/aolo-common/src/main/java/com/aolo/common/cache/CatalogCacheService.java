package com.aolo.common.cache;

import org.springframework.stereotype.Service;

import java.time.Duration;

/**
 * 买家端商品目录缓存：统一 TTL 与失效语义。
 */
@Service
public class CatalogCacheService {

    public static final Duration CATEGORY_TREE_TTL = Duration.ofMinutes(30);
    public static final Duration PRODUCT_LIST_TTL = Duration.ofMinutes(5);
    public static final Duration PRODUCT_DETAIL_TTL = Duration.ofSeconds(60);
    public static final Duration HOME_TTL = Duration.ofMinutes(2);

    private final CacheService cacheService;

    public CatalogCacheService(CacheService cacheService) {
        this.cacheService = cacheService;
    }

    public <T> T get(String key) {
        return cacheService.get(key);
    }

    public void put(String key, Object value, Duration ttl) {
        cacheService.put(key, value, ttl);
    }

    /**
     * 分类增删改/启停：分类树、商品可见性、首页都可能变化；同时失效商品域客户端短缓存（商品/规格/隐藏分类）。
     */
    public void evictCategoryChanged() {
        cacheService.evict(CacheKeys.CATEGORY_TREE);
        evictProductCaches();
        cacheService.evictByPrefix(CacheKeys.PRODUCT_CLIENT_PREFIX);
    }

    /**
     * 商品新建/编辑/审核/上下架：详情、列表、店铺商品、首页失效；同时失效商品域客户端短缓存。
     */
    public void evictProductChanged(Long productId) {
        if (productId != null) {
            cacheService.evict(CacheKeys.productDetail(productId));
        }
        evictProductCaches();
        cacheService.evictByPrefix(CacheKeys.PRODUCT_CLIENT_PREFIX);
    }

    /**
     * 店铺信息/状态变化：商品卡片含店铺名，商品可见性也可能变化；同时失效账户域/商品域客户端短缓存。
     */
    public void evictStoreChanged() {
        evictProductCaches();
        cacheService.evictByPrefix(CacheKeys.ACCOUNT_CLIENT_PREFIX);
        cacheService.evictByPrefix(CacheKeys.PRODUCT_CLIENT_PREFIX);
    }

    /**
     * 商家状态/处罚变化：该商家全部商品可见性变化；同时失效账户域/商品域客户端短缓存。
     */
    public void evictMerchantChanged() {
        evictProductCaches();
        cacheService.evictByPrefix(CacheKeys.ACCOUNT_CLIENT_PREFIX);
        cacheService.evictByPrefix(CacheKeys.PRODUCT_CLIENT_PREFIX);
    }

    private void evictProductCaches() {
        cacheService.evictByPrefix(CacheKeys.PRODUCT_PREFIX);
        cacheService.evict(CacheKeys.HOME);
    }
}
