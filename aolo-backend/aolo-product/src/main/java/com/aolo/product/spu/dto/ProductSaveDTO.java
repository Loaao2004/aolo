package com.aolo.product.spu.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.util.List;

/**
 * 商品创建/修改参数。
 */
@Data
public class ProductSaveDTO {

    @NotBlank(message = "商品名称不能为空")
    @Size(max = 200, message = "商品名称不能超过 200 位")
    private String name;

    @Size(max = 255, message = "商品副标题不能超过 255 位")
    private String subtitle;

    @NotNull(message = "请选择三级分类")
    private Long categoryId;

    @Size(max = 500, message = "商品主图地址不能超过 500 位")
    private String mainImage;

    private String detailHtml;

    @Valid
    private List<ProductImageDTO> images;

    @Valid
    @NotEmpty(message = "至少需要一个 SKU")
    private List<ProductSkuDTO> skus;
}
