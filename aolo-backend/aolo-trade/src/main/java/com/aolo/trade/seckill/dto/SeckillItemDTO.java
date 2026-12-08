package com.aolo.trade.seckill.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.math.BigDecimal;

/**
 * 平台创建/修改秒杀商品。
 */
@Data
public class SeckillItemDTO {

    @NotNull(message = "商品不能为空")
    private Long productId;

    @NotNull(message = "SKU 不能为空")
    private Long skuId;

    @NotNull(message = "秒杀价不能为空")
    @DecimalMin(value = "0.01", message = "秒杀价必须大于 0")
    private BigDecimal seckillPrice;

    @NotNull(message = "秒杀库存不能为空")
    @Min(value = 1, message = "秒杀库存至少为 1")
    private Integer seckillStock;

    @Min(value = 1, message = "每人限购至少为 1")
    private Integer perMemberLimit;

    private Integer sortOrder;

    private Boolean enabled;
}
