package com.aolo.integration.account.dto;

import lombok.Data;

/**
 * 账户服务内部 API 返回的商家主体信息。
 */
@Data
public class AccountMerchant {

    private Long id;
    private String merchantName;
    private String status;
}
