package com.aolo.product.port.dto;

import lombok.Data;

/**
 * 商品域端口 DTO：商家账号信息（由 account 域适配器映射）。
 */
@Data
public class MerchantUserInfo {

    private Long id;
    private Long merchantId;
    private String username;
    private String roleKey;
    private String status;
}
