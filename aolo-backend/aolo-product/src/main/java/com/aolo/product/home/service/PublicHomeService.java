package com.aolo.product.home.service;

import com.aolo.common.cache.CacheKeys;
import com.aolo.common.cache.CatalogCacheService;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.home.vo.HomeVO;
import com.aolo.product.spu.service.PublicProductService;
import org.springframework.stereotype.Service;

import java.util.ArrayList;

/**
 * 买家端首页聚合读取。
 */
@Service
public class PublicHomeService {

    private final CategoryService categoryService;
    private final PublicProductService publicProductService;
    private final CatalogCacheService catalogCache;

    public PublicHomeService(CategoryService categoryService,
                             PublicProductService publicProductService,
                             CatalogCacheService catalogCache) {
        this.categoryService = categoryService;
        this.publicProductService = publicProductService;
        this.catalogCache = catalogCache;
    }

    public HomeVO home() {
        HomeVO cached = catalogCache.get(CacheKeys.HOME);
        if (cached != null) {
            return cached;
        }
        HomeVO vo = new HomeVO();
        vo.setCategoryTree(categoryService.tree(true));
        vo.setLatestProducts(new ArrayList<>(publicProductService.latest(10)));
        catalogCache.put(CacheKeys.HOME, vo, CatalogCacheService.HOME_TTL);
        return vo;
    }
}
