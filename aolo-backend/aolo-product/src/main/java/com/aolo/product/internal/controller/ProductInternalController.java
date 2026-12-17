package com.aolo.product.internal.controller;

import com.aolo.common.response.R;
import com.aolo.product.internal.dto.InventoryStockRequest;
import com.aolo.product.internal.dto.ProductInternalVO;
import com.aolo.product.internal.dto.SkuInternalVO;
import com.aolo.product.internal.service.ProductInternalService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Set;

/**
 * Phase 3.4：商品域内部 API（仅服务间调用；不经网关暴露，网关只转发 /api/**、/uploads/**、/demo/**）。
 */
@RestController
@RequestMapping("/internal/product")
public class ProductInternalController {

    private final ProductInternalService productInternalService;

    public ProductInternalController(ProductInternalService productInternalService) {
        this.productInternalService = productInternalService;
    }

    @GetMapping("/products/{id}")
    public R<ProductInternalVO> findProduct(@PathVariable Long id) {
        return R.ok(productInternalService.findProduct(id));
    }

    @PostMapping("/products/batch")
    public R<List<ProductInternalVO>> findProducts(@RequestBody List<Long> productIds) {
        return R.ok(productInternalService.findProducts(productIds));
    }

    @GetMapping("/skus/{id}")
    public R<SkuInternalVO> findSku(@PathVariable Long id) {
        return R.ok(productInternalService.findSku(id));
    }

    @PostMapping("/skus/batch")
    public R<List<SkuInternalVO>> findSkus(@RequestBody List<Long> skuIds) {
        return R.ok(productInternalService.findSkus(skuIds));
    }

    @GetMapping("/categories/hidden")
    public R<Set<Long>> hiddenCategoryIds() {
        return R.ok(productInternalService.hiddenCategoryIds());
    }

    @PostMapping("/inventory/lock")
    public R<Integer> lockStock(@RequestBody InventoryStockRequest request) {
        return R.ok(productInternalService.lockStock(request.getSkuId(), request.getQuantity()));
    }

    @PostMapping("/inventory/release")
    public R<Integer> releaseStock(@RequestBody InventoryStockRequest request) {
        return R.ok(productInternalService.releaseStock(request.getSkuId(), request.getQuantity()));
    }

    @PostMapping("/inventory/confirm")
    public R<Integer> confirmStock(@RequestBody InventoryStockRequest request) {
        return R.ok(productInternalService.confirmStock(request.getSkuId(), request.getQuantity()));
    }

    @PostMapping("/inventory/restore")
    public R<Integer> restoreStock(@RequestBody InventoryStockRequest request) {
        return R.ok(productInternalService.restoreStock(request.getSkuId(), request.getQuantity()));
    }
}
