package com.aolo.product.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 创建分类参数。
 */
@Data
public class CategoryCreateDTO {

    private Long parentId = 0L;

    @NotBlank(message = "分类名称不能为空")
    @Size(max = 64, message = "分类名称不能超过 64 位")
    private String name;

    @Size(max = 500, message = "分类图标地址不能超过 500 位")
    private String icon;

    private Integer sort = 0;
}
