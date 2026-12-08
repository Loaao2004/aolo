package com.aolo.product.spu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 平台强制下架商品参数。
 */
@Data
public class ProductOffShelfDTO {

    @NotBlank(message = "下架原因不能为空")
    @Size(max = 500, message = "下架原因不能超过 500 个字符")
    private String reason;
}
