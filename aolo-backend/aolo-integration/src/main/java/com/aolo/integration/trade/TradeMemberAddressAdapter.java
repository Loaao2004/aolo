package com.aolo.integration.trade;

import com.aolo.account.member.entity.MemberAddress;
import com.aolo.account.member.mapper.MemberAddressMapper;
import com.aolo.account.member.service.MemberAddressService;
import com.aolo.account.member.vo.AddressVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.aolo.trade.port.MemberAddressPort;
import com.aolo.trade.port.dto.AddressInfo;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * trade.MemberAddressPort 的本地适配：委托 account 域 MemberAddressService / MemberAddressMapper。
 */
@Component
public class TradeMemberAddressAdapter implements MemberAddressPort {

    private final MemberAddressService memberAddressService;
    private final MemberAddressMapper memberAddressMapper;

    public TradeMemberAddressAdapter(MemberAddressService memberAddressService,
                                     MemberAddressMapper memberAddressMapper) {
        this.memberAddressService = memberAddressService;
        this.memberAddressMapper = memberAddressMapper;
    }

    @Override
    public List<AddressInfo> listAddresses(Long memberId) {
        return memberAddressService.list(memberId).stream()
                .map(TradeMemberAddressAdapter::fromVO)
                .toList();
    }

    @Override
    public AddressInfo resolveAddress(Long memberId, Long addressId) {
        MemberAddress address;
        if (addressId != null) {
            address = memberAddressMapper.selectById(addressId);
            if (address == null || !memberId.equals(address.getMemberId())) {
                throw new BizException(ErrorCode.NOT_FOUND, "收货地址不存在");
            }
        } else {
            address = memberAddressMapper.selectOne(new LambdaQueryWrapper<MemberAddress>()
                    .eq(MemberAddress::getMemberId, memberId)
                    .eq(MemberAddress::getIsDefault, true)
                    .last("LIMIT 1"));
            if (address == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "请先选择收货地址");
            }
        }
        return fromEntity(address);
    }

    private static AddressInfo fromVO(AddressVO vo) {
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

    private static AddressInfo fromEntity(MemberAddress address) {
        AddressInfo info = new AddressInfo();
        info.setId(address.getId());
        info.setReceiverName(address.getReceiverName());
        info.setReceiverPhone(address.getReceiverPhone());
        info.setProvince(address.getProvince());
        info.setCity(address.getCity());
        info.setDistrict(address.getDistrict());
        info.setDetailAddress(address.getDetailAddress());
        info.setIsDefault(address.getIsDefault());
        info.setCreateTime(address.getCreateTime());
        info.setUpdateTime(address.getUpdateTime());
        return info;
    }
}
