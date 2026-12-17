package com.aolo.account.internal.dto;

import lombok.Data;

/**
 * 账户域内部 API：商家主体视图。
 */
@Data
public class InternalMerchantVO {

    private Long id;
    private String merchantName;
    private String status;
}
