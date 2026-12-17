package com.aolo.integration.account.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 账户服务内部 API 返回的收货地址信息。
 */
@Data
public class AccountAddress {

    private Long id;
    private String receiverName;
    private String receiverPhone;
    private String province;
    private String city;
    private String district;
    private String detailAddress;
    private Boolean isDefault;
    private LocalDateTime createTime;
    private LocalDateTime updateTime;
}
