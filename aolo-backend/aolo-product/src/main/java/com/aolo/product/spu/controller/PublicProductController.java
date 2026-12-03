package com.aolo.product.spu.controller;

import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.product.spu.service.PublicProductService;
import com.aolo.product.spu.vo.ProductCardVO;
import com.aolo.product.spu.vo.ProductDetailVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * 买家端公开商品接口。
 */
@Tag(name = "公开商品")
@RestController
@RequestMapping("/api/public/products")
public class PublicProductController {

    private final PublicProductService publicProductService;

    public PublicProductController(PublicProductService publicProductService) {
        this.publicProductService = publicProductService;
    }

    @Operation(summary = "商品列表/搜索")
    @GetMapping
    public R<PageResult<ProductCardVO>> page(@RequestParam(required = false) String keyword,
                                             @RequestParam(required = false) Long categoryId,
                                             @RequestParam(required = false) BigDecimal minPrice,
                                             @RequestParam(required = false) BigDecimal maxPrice,
                                             @RequestParam(required = false, defaultValue = "latest") String sort,
                                             PageQuery pageQuery) {
        return R.ok(publicProductService.page(keyword, categoryId, minPrice, maxPrice, sort, pageQuery));
    }

    @Operation(summary = "最新上架商品")
    @GetMapping("/latest")
    public R<List<ProductCardVO>> latest(@RequestParam(defaultValue = "20") int limit) {
        return R.ok(publicProductService.latest(limit));
    }

    @Operation(summary = "商品详情")
    @GetMapping("/{id}")
    public R<ProductDetailVO> detail(@PathVariable Long id) {
        return R.ok(publicProductService.detail(id));
    }
}
