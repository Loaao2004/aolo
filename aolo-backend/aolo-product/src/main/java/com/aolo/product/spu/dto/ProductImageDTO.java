package com.aolo.product.spu.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商品图片保存参数。
 */
@Data
public class ProductImageDTO {

    @NotBlank(message = "图片地址不能为空")
    @Size(max = 500, message = "图片地址不能超过 500 位")
    private String url;

    @Size(max = 255, message = "存储对象键不能超过 255 位")
    private String objectKey;

    private String storageType = "LOCAL";

    private Integer sort = 0;
}
