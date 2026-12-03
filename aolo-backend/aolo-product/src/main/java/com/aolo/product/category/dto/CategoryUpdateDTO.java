package com.aolo.product.category.dto;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改分类参数。第一版不允许修改父级。
 */
@Data
public class CategoryUpdateDTO {

    @Size(max = 64, message = "分类名称不能超过 64 位")
    private String name;

    @Size(max = 500, message = "分类图标地址不能超过 500 位")
    private String icon;

    private Integer sort;

    @Pattern(regexp = "NORMAL|DISABLED", message = "分类状态只能是 NORMAL 或 DISABLED")
    private String status;
}
