package com.aolo.product.spu.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 商品审核参数。
 */
@Data
public class ProductAuditDTO {

    @Size(max = 500, message = "审核备注不能超过 500 位")
    private String remark;
}
