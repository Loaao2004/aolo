package com.aolo.product.spu.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 商品图片保存参数。
 */
@Data
public class ProductImageDTO {

    @NotBlank(message = "图片地址不能为空")
    private String url;

    private String objectKey;

    private String storageType = "LOCAL";

    private Integer sort = 0;
}
