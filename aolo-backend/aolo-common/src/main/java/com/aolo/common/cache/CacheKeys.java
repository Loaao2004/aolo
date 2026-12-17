package com.aolo.common.cache;

import org.springframework.util.DigestUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;

/**
 * 买家端公开目录缓存键。
 */
public final class CacheKeys {

    private static final String PREFIX = "aolo:cache:v1:";

    public static final String CATEGORY_TREE = PREFIX + "category:tree:public";
    public static final String HOME = PREFIX + "home";
    public static final String PRODUCT_PREFIX = PREFIX + "product:";
    /** 账户域内部 API 客户端短缓存前缀（Phase 3.3；店铺/商家变更时由 CatalogCacheService 按前缀失效）。 */
    public static final String ACCOUNT_CLIENT_PREFIX = PREFIX + "account-client:";
    /** 商品域内部 API 客户端短缓存前缀（Phase 3.4；商品/分类/店铺/商家变更时由 CatalogCacheService 按前缀失效）。 */
    public static final String PRODUCT_CLIENT_PREFIX = PREFIX + "product-client:";

    public static String accountClient(String name) {
        return ACCOUNT_CLIENT_PREFIX + name;
    }

    public static String productClient(String name) {
        return PRODUCT_CLIENT_PREFIX + name;
    }

    public static String productDetail(Long productId) {
        return PRODUCT_PREFIX + "detail:" + productId;
    }

    public static String productList(Long categoryId, BigDecimal minPrice, BigDecimal maxPrice,
                                     String keyword, String sort, int pageNum, int pageSize) {
        return PRODUCT_PREFIX + "list:" + pageNum + ":" + pageSize + ":" + nvl(sort) + ":"
                + nvl(categoryId) + ":" + nvl(minPrice) + ":" + nvl(maxPrice) + ":" + md5(nvl(keyword));
    }

    public static String storeProducts(Long storeId, String sort, int pageNum, int pageSize) {
        return PRODUCT_PREFIX + "store:" + storeId + ":" + nvl(sort) + ":" + pageNum + ":" + pageSize;
    }

    private static String md5(String value) {
        return DigestUtils.md5DigestAsHex(value.getBytes(StandardCharsets.UTF_8));
    }

    private static String nvl(Object value) {
        return value == null ? "-" : value.toString();
    }

    private CacheKeys() {
    }
}
