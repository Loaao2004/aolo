package com.aolo.trade.banner.controller;

import com.aolo.common.response.R;
import com.aolo.trade.banner.service.BannerService;
import com.aolo.trade.banner.vo.BannerVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 公开 Banner 接口。
 */
@Tag(name = "公开 Banner")
@RestController
@RequestMapping("/api/public/banners")
public class PublicBannerController {

    private final BannerService bannerService;

    public PublicBannerController(BannerService bannerService) {
        this.bannerService = bannerService;
    }

    @Operation(summary = "首页 Banner 列表")
    @GetMapping
    public R<List<BannerVO>> list(@RequestParam(required = false, defaultValue = "HOME_TOP") String position) {
        return R.ok(bannerService.publicList(position));
    }
}
