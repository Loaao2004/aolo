package com.aolo.product.spu.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.product.spu.dto.ProductAuditDTO;
import com.aolo.product.spu.dto.ProductOffShelfDTO;
import com.aolo.product.spu.service.PlatformProductService;
import com.aolo.product.spu.vo.ProductDetailVO;
import com.aolo.product.spu.vo.ProductMerchantVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 平台商品审核接口。
 */
@Tag(name = "平台商品审核")
@RestController
@RequestMapping("/api/platform/product-audits")
public class PlatformProductAuditController {

    private final PlatformProductService platformProductService;
    private final StpLogic platformStpLogic;

    public PlatformProductAuditController(PlatformProductService platformProductService,
                                          @Qualifier("platformStpLogic") StpLogic platformStpLogic) {
        this.platformProductService = platformProductService;
        this.platformStpLogic = platformStpLogic;
    }

    @Operation(summary = "商品审核列表")
    @GetMapping
    public R<PageResult<ProductMerchantVO>> page(@RequestParam(required = false) String auditStatus,
                                                 @RequestParam(required = false) String keyword,
                                                 PageQuery pageQuery) {
        return R.ok(platformProductService.page(auditStatus, keyword, pageQuery));
    }

    @Operation(summary = "商品审核详情")
    @GetMapping("/{id}")
    public R<ProductDetailVO> detail(@PathVariable Long id) {
        return R.ok(platformProductService.detail(id));
    }

    @Operation(summary = "商品审核通过")
    @PostMapping("/{id}/approve")
    public R<Void> approve(@PathVariable Long id) {
        platformStpLogic.checkPermission("platform:product:audit");
        platformProductService.approve(id, platformStpLogic.getLoginIdAsLong());
        return R.ok();
    }

    @Operation(summary = "商品审核驳回")
    @PostMapping("/{id}/reject")
    public R<Void> reject(@PathVariable Long id,
                          @Valid @RequestBody(required = false) ProductAuditDTO dto) {
        platformStpLogic.checkPermission("platform:product:audit");
        platformProductService.reject(id, dto == null ? null : dto.getRemark(),
                platformStpLogic.getLoginIdAsLong());
        return R.ok();
    }

    @Operation(summary = "违规强制下架")
    @PostMapping("/{id}/force-off-shelf")
    public R<Void> forceOffShelf(@PathVariable Long id, @Valid @RequestBody ProductOffShelfDTO dto) {
        platformStpLogic.checkPermission("platform:product:audit");
        platformProductService.forceOffShelf(id, dto.getReason(), platformStpLogic.getLoginIdAsLong());
        return R.ok();
    }
}
