package com.aolo.client.account.dto;

import lombok.Data;

/**
 * 账户服务内部 API 返回的商家账号信息（字段与 port DTO 对齐）。
 */
@Data
public class AccountMerchantUser {

    private Long id;
    private Long merchantId;
    private String username;
    private String roleKey;
    private String status;
}
