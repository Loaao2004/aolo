package com.aolo.product.spu.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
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
    @Size(max = 64, message = "SKU 编码不能超过 64 位")
    private String skuCode;

    private Map<String, String> specJson;

    @Size(max = 255, message = "SKU 规格文本不能超过 255 位")
    private String specText;

    @NotNull(message = "SKU 价格不能为空")
    @DecimalMin(value = "0.01", message = "SKU 价格必须大于 0")
    @Digits(integer = 10, fraction = 2, message = "SKU 价格最多 10 位整数和 2 位小数")
    private BigDecimal price;

    @NotNull(message = "SKU 库存不能为空")
    @Min(value = 0, message = "SKU 库存不能小于 0")
    private Integer stock;
}
