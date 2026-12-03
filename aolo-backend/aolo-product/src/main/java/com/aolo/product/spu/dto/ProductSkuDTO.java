package com.aolo.product.spu.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;
import java.util.Map;

/**
 * 商品 SKU 保存参数。
 * id 为空表示新增 SKU；id 不为空表示更新已有 SKU。
 */
@Data
public class ProductSkuDTO {

    private Long id;

    @NotBlank(message = "SKU 编码不能为空")
    private String skuCode;

    private Map<String, String> specJson;

    private String specText;

    @NotNull(message = "SKU 价格不能为空")
    @DecimalMin(value = "0.01", message = "SKU 价格必须大于 0")
    private BigDecimal price;

    @NotNull(message = "SKU 库存不能为空")
    @Min(value = 0, message = "SKU 库存不能小于 0")
    private Integer stock;
}
