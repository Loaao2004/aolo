package com.aolo.trade.port.dto;

import lombok.Data;

/**
 * 交易域端口 DTO：买家展示信息（由 account 域适配器映射）。
 */
@Data
public class MemberInfo {

    private Long id;
    private String nickname;
}
