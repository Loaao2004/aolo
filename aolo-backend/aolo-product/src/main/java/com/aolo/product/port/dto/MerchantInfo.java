package com.aolo.product.port.dto;

import lombok.Data;

/**
 * 商品域端口 DTO：商家主体信息（由 account 域适配器映射）。
 */
@Data
public class MerchantInfo {

    private Long id;
    private String merchantName;
    private String status;
}
