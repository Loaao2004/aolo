package com.aolo.product.category.controller;

import com.aolo.common.response.R;
import com.aolo.product.category.dto.CategoryCreateDTO;
import com.aolo.product.category.dto.CategoryStatusDTO;
import com.aolo.product.category.dto.CategoryUpdateDTO;
import com.aolo.product.category.service.CategoryService;
import com.aolo.product.category.vo.CategoryCreateVO;
import com.aolo.product.category.vo.CategorySampleProductVO;
import com.aolo.product.category.vo.CategoryVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 平台分类管理接口。
 */
@Tag(name = "平台分类管理")
@RestController
@RequestMapping("/api/platform/categories")
public class PlatformCategoryController {

    private final CategoryService categoryService;

    public PlatformCategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @Operation(summary = "平台分类树")
    @GetMapping("/tree")
    public R<List<CategoryVO>> tree() {
        return R.ok(categoryService.tree(false));
    }

    @Operation(summary = "分类商品样例")
    @GetMapping("/{id}/sample-product")
    public R<CategorySampleProductVO> sampleProduct(@PathVariable Long id) {
        return R.ok(categoryService.sampleProduct(id));
    }

    @Operation(summary = "创建分类")
    @PostMapping
    public R<CategoryCreateVO> create(@Valid @RequestBody CategoryCreateDTO dto) {
        return R.ok(new CategoryCreateVO(categoryService.create(dto)));
    }

    @Operation(summary = "修改分类")
    @PutMapping("/{id}")
    public R<Void> update(@PathVariable Long id, @Valid @RequestBody CategoryUpdateDTO dto) {
        categoryService.update(id, dto);
        return R.ok();
    }

    @Operation(summary = "删除分类")
    @DeleteMapping("/{id}")
    public R<Void> delete(@PathVariable Long id) {
        categoryService.delete(id);
        return R.ok();
    }

    @Operation(summary = "启用/禁用分类")
    @PutMapping("/{id}/status")
    public R<Void> updateStatus(@PathVariable Long id, @Valid @RequestBody CategoryStatusDTO dto) {
        categoryService.updateStatus(id, dto.getStatus());
        return R.ok();
    }
}
