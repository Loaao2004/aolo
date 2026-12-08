package com.aolo.product.spu.controller;

import cn.dev33.satoken.stp.StpLogic;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.common.request.PageQuery;
import com.aolo.common.response.PageResult;
import com.aolo.common.response.R;
import com.aolo.product.spu.dto.ProductSaveDTO;
import com.aolo.product.spu.service.MerchantProductService;
import com.aolo.product.spu.vo.ProductDetailVO;
import com.aolo.product.spu.vo.ProductMerchantVO;
import com.aolo.product.spu.vo.ProductSaveResultVO;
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
 * 商家商品管理接口。
 */
@Tag(name = "商家商品管理")
@RestController
@RequestMapping("/api/merchant/products")
public class MerchantProductController {

    private final MerchantProductService merchantProductService;
    private final StpLogic merchantStpLogic;

    public MerchantProductController(MerchantProductService merchantProductService,
                                     @Qualifier("merchantStpLogic") StpLogic merchantStpLogic) {
        this.merchantProductService = merchantProductService;
        this.merchantStpLogic = merchantStpLogic;
    }

    @Operation(summary = "商家商品列表")
    @GetMapping
    public R<PageResult<ProductMerchantVO>> page(@RequestParam(required = false) String auditStatus,
                                                 @RequestParam(required = false) String saleStatus,
                                                 @RequestParam(required = false) String keyword,
                                                 PageQuery pageQuery) {
        return R.ok(merchantProductService.page(
                merchantStpLogic.getLoginIdAsLong(), auditStatus, saleStatus, keyword, pageQuery));
    }

    @Operation(summary = "商家商品详情")
    @GetMapping("/{id}")
    public R<ProductDetailVO> detail(@PathVariable Long id) {
        return R.ok(merchantProductService.detail(merchantStpLogic.getLoginIdAsLong(), id));
    }

    @Operation(summary = "创建商品")
    @PostMapping
    public R<ProductSaveResultVO> create(@Valid @RequestBody ProductSaveDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.PRODUCT_WRITE);
        Long productId = merchantProductService.create(merchantStpLogic.getLoginIdAsLong(), dto);
        return R.ok(new ProductSaveResultVO(productId));
    }

    @Operation(summary = "修改商品")
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody ProductSaveDTO dto) {
        merchantStpLogic.checkPermission(MerchantPermissionService.PRODUCT_WRITE);
        merchantProductService.update(merchantStpLogic.getLoginIdAsLong(), id, dto);
        return R.ok();
    }

    @Operation(summary = "删除商品")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        merchantStpLogic.checkPermission(MerchantPermissionService.PRODUCT_WRITE);
        merchantProductService.delete(merchantStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }

    @Operation(summary = "提交商品审核")
    @PostMapping("/{id}/submit-audit")
    public R<Void> submitAudit(@PathVariable Long id) {
        merchantStpLogic.checkPermission(MerchantPermissionService.PRODUCT_WRITE);
        merchantProductService.submitAudit(merchantStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }

    @Operation(summary = "商品上架")
    @PostMapping("/{id}/on-sale")
    public R<Void> onSale(@PathVariable Long id) {
        merchantStpLogic.checkPermission(MerchantPermissionService.PRODUCT_WRITE);
        merchantProductService.onSale(merchantStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }

    @Operation(summary = "商品下架")
    @PostMapping("/{id}/off-shelf")
    public R<Void> offShelf(@PathVariable Long id) {
        merchantStpLogic.checkPermission(MerchantPermissionService.PRODUCT_WRITE);
        merchantProductService.offShelf(merchantStpLogic.getLoginIdAsLong(), id);
        return R.ok();
    }
}
