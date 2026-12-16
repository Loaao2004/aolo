package com.aolo.trade.port.dto;

import lombok.Data;

import java.time.LocalDateTime;

/**
 * 交易域端口 DTO：收货地址（字段名与对外 JSON 契约保持一致）。
 */
@Data
public class AddressInfo {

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
