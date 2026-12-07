package com.aolo.trade.banner.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.trade.banner.dto.BannerCreateDTO;
import com.aolo.trade.banner.service.BannerService;
import com.aolo.trade.banner.vo.BannerVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台 Banner 管理接口。
 */
@Tag(name = "平台 Banner")
@RestController
@RequestMapping("/api/platform/banners")
public class PlatformBannerController {

    private final BannerService bannerService;
    private final StpLogic platformStpLogic;

    public PlatformBannerController(BannerService bannerService,
                                    @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.bannerService = bannerService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "创建 Banner")
    @PostMapping
    public R<Long> create(@Valid @RequestBody BannerCreateDTO dto) {
        return R.ok(bannerService.create(platformStpLogic.getLoginIdAsLong(), dto));
    }

    @Operation(summary = "修改 Banner")
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody BannerCreateDTO dto) {
        bannerService.update(id, dto);
        return R.ok();
    }

    @Operation(summary = "启用 Banner")
    @PostMapping("/{id}/enable")
    public R<Void> enable(@PathVariable Long id) {
        bannerService.enable(id);
        return R.ok();
    }

    @Operation(summary = "停用 Banner")
    @PostMapping("/{id}/disable")
    public R<Void> disable(@PathVariable Long id) {
        bannerService.disable(id);
        return R.ok();
    }

    @Operation(summary = "删除 Banner")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        bannerService.delete(id);
        return R.ok();
    }

    @Operation(summary = "平台 Banner 列表")
    @GetMapping
    public R<PageResult<BannerVO>> page(@RequestParam(required = false) String status,
                                        PageQuery pageQuery) {
        return R.ok(bannerService.pagePlatform(status, pageQuery));
    }

    @Operation(summary = "平台 Banner 详情")
    @GetMapping("/{id}")
    public R<BannerVO> detail(@PathVariable Long id) {
        return R.ok(bannerService.detail(id));
    }
}
