package com.aolo.product.home.controller;

import com.aolo.common.response.R;
import com.aolo.product.home.service.PublicHomeService;
import com.aolo.product.home.vo.HomeVO;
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

    private final PublicHomeService publicHomeService;

    public PublicHomeController(PublicHomeService publicHomeService) {
        this.publicHomeService = publicHomeService;
    }

    @Operation(summary = "首页聚合数据")
    @GetMapping
    public R<HomeVO> home() {
        return R.ok(publicHomeService.home());
    }
}
