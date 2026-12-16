package com.aolo.trade.port;

import com.aolo.trade.port.dto.AddressInfo;

import java.util.List;

/**
 * 交易域访问买家收货地址的端口。
 */
public interface MemberAddressPort {

    /**
     * 查询买家全部收货地址（默认地址优先）。
     */
    List<AddressInfo> listAddresses(Long memberId);

    /**
     * 解析下单地址：addressId 非空校验归属；为空取默认地址。
     * 错误语义与账户域保持一致（NOT_FOUND 收货地址不存在 / BAD_REQUEST 请先选择收货地址）。
     */
    AddressInfo resolveAddress(Long memberId, Long addressId);
}
