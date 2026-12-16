package com.aolo.product.store.controller;

import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.product.port.dto.StoreInfo;
import com.aolo.product.spu.vo.ProductCardVO;
import com.aolo.product.store.service.PublicStoreService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 买家端公开店铺接口。
 */
@Tag(name = "公开店铺")
@RestController
@RequestMapping("/api/public/stores")
public class PublicStoreController {

    private final PublicStoreService publicStoreService;

    public PublicStoreController(PublicStoreService publicStoreService) {
        this.publicStoreService = publicStoreService;
    }

    @Operation(summary = "店铺搜索")
    @GetMapping("/search")
    public R<List<StoreInfo>> search(@RequestParam(required = false) String keyword,
                                   @RequestParam(defaultValue = "10") int limit) {
        return R.ok(publicStoreService.search(keyword, limit));
    }

    @Operation(summary = "店铺详情")
    @GetMapping("/{id}")
    public R<StoreInfo> detail(@PathVariable Long id) {
        return R.ok(publicStoreService.detail(id));
    }

    @Operation(summary = "店铺商品列表")
    @GetMapping("/{id}/products")
    public R<PageResult<ProductCardVO>> products(@PathVariable Long id,
                                                 @RequestParam(required = false, defaultValue = "latest") String sort,
                                                 PageQuery pageQuery) {
        return R.ok(publicStoreService.products(id, sort, pageQuery));
    }
}
