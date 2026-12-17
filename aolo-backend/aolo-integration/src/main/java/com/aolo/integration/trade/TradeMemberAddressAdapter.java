package com.aolo.integration.trade;

import com.aolo.integration.account.AccountInternalClient;
import com.aolo.integration.account.dto.AccountAddress;
import com.aolo.trade.port.MemberAddressPort;
import com.aolo.trade.port.dto.AddressInfo;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * trade.MemberAddressPort 适配：经账户服务内部 API 访问买家收货地址（Phase 3.3）。
 */
@Component
public class TradeMemberAddressAdapter implements MemberAddressPort {

    private final AccountInternalClient accountInternalClient;

    public TradeMemberAddressAdapter(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public List<AddressInfo> listAddresses(Long memberId) {
        return accountInternalClient.listAddresses(memberId).stream()
                .map(TradeMemberAddressAdapter::toInfo)
                .toList();
    }

    @Override
    public AddressInfo resolveAddress(Long memberId, Long addressId) {
        return toInfo(accountInternalClient.resolveAddress(memberId, addressId));
    }

    private static AddressInfo toInfo(AccountAddress vo) {
        if (vo == null) {
            return null;
        }
        AddressInfo info = new AddressInfo();
        info.setId(vo.getId());
        info.setReceiverName(vo.getReceiverName());
        info.setReceiverPhone(vo.getReceiverPhone());
        info.setProvince(vo.getProvince());
        info.setCity(vo.getCity());
        info.setDistrict(vo.getDistrict());
        info.setDetailAddress(vo.getDetailAddress());
        info.setIsDefault(vo.getIsDefault());
        info.setCreateTime(vo.getCreateTime());
        info.setUpdateTime(vo.getUpdateTime());
        return info;
    }
}
