package com.aolo.product.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

/**
 * 分类状态参数。
 */
@Data
public class CategoryStatusDTO {

    @NotBlank(message = "分类状态不能为空")
    @Pattern(regexp = "NORMAL|DISABLED", message = "分类状态只能是 NORMAL 或 DISABLED")
    private String status;
}
