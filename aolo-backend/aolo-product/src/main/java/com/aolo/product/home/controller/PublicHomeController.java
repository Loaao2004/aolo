package com.aolo.product.home.controller;

import com.aolo.common.response.R;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.home.vo.HomeVO;
import com.aolo.product.spu.service.PublicProductService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 买家端首页接口。
 */
@Tag(name = "公开首页")
@RestController
@RequestMapping("/api/public/home")
public class PublicHomeController {

    private final CategoryService categoryService;
    private final PublicProductService publicProductService;

    public PublicHomeController(CategoryService categoryService,
                                PublicProductService publicProductService) {
        this.categoryService = categoryService;
        this.publicProductService = publicProductService;
    }

    @Operation(summary = "首页聚合数据")
    @GetMapping
    public R<HomeVO> home() {
        HomeVO vo = new HomeVO();
        vo.setCategoryTree(categoryService.tree(true));
        vo.setLatestProducts(publicProductService.latest(10));
        return R.ok(vo);
    }
}
