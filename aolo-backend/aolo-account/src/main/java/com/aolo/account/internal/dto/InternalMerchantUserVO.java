package com.aolo.account.internal.dto;

import lombok.Data;

/**
 * 账户域内部 API：商家账号视图（仅内部调用，不含密码）。
 */
@Data
public class InternalMerchantUserVO {

    private Long id;
    private Long merchantId;
    private String username;
    private String roleKey;
    private String status;
}
