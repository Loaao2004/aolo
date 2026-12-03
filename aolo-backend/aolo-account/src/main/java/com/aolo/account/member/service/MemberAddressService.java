package com.aolo.account.member.service;

import com.aolo.account.member.dto.AddressSaveDTO;
import com.aolo.account.member.entity.MemberAddress;
import com.aolo.account.member.mapper.MemberAddressMapper;
import com.aolo.account.member.vo.AddressVO;
import com.aolo.common.enums.ErrorCode;
import com.aolo.common.exception.BizException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * 买家收货地址服务。
 */
@Service
public class MemberAddressService {

    private static final int MAX_ADDRESS_COUNT = 20;

    private final MemberAddressMapper memberAddressMapper;

    public MemberAddressService(MemberAddressMapper memberAddressMapper) {
        this.memberAddressMapper = memberAddressMapper;
    }

    public List<AddressVO> list(Long memberId) {
        List<MemberAddress> addresses = memberAddressMapper.selectList(new LambdaQueryWrapper<MemberAddress>()
                .eq(MemberAddress::getMemberId, memberId)
                .orderByDesc(MemberAddress::getIsDefault)
                .orderByDesc(MemberAddress::getUpdateTime));
        return addresses.stream().map(AddressVO::from).toList();
    }

    @Transactional
    public Long create(Long memberId, AddressSaveDTO dto) {
        Long count = memberAddressMapper.selectCount(new LambdaQueryWrapper<MemberAddress>()
                .eq(MemberAddress::getMemberId, memberId));
        if (count != null && count >= MAX_ADDRESS_COUNT) {
            throw new BizException(ErrorCode.CONFLICT, "最多保存 20 个收货地址");
        }

        boolean makeDefault = (count == null || count == 0) || Boolean.TRUE.equals(dto.getIsDefault());
        if (makeDefault) {
            clearDefault(memberId);
        }

        MemberAddress address = new MemberAddress();
        address.setMemberId(memberId);
        address.setReceiverName(dto.getReceiverName());
        address.setReceiverPhone(dto.getReceiverPhone());
        address.setProvince(dto.getProvince());
        address.setCity(dto.getCity());
        address.setDistrict(dto.getDistrict());
        address.setDetailAddress(dto.getDetailAddress());
        address.setIsDefault(makeDefault);
        memberAddressMapper.insert(address);
        return address.getId();
    }

    @Transactional
    public void update(Long memberId, Long id, AddressSaveDTO dto) {
        MemberAddress address = getOwnedAddress(memberId, id);
        boolean makeDefault = Boolean.TRUE.equals(dto.getIsDefault());
        if (makeDefault) {
            clearDefault(memberId);
        }

        memberAddressMapper.update(null, new LambdaUpdateWrapper<MemberAddress>()
                .eq(MemberAddress::getId, id)
                .set(MemberAddress::getReceiverName, dto.getReceiverName())
                .set(MemberAddress::getReceiverPhone, dto.getReceiverPhone())
                .set(MemberAddress::getProvince, dto.getProvince())
                .set(MemberAddress::getCity, dto.getCity())
                .set(MemberAddress::getDistrict, dto.getDistrict())
                .set(MemberAddress::getDetailAddress, dto.getDetailAddress())
                .set(MemberAddress::getIsDefault, makeDefault || Boolean.TRUE.equals(address.getIsDefault())));
    }

    @Transactional
    public void delete(Long memberId, Long id) {
        MemberAddress address = getOwnedAddress(memberId, id);
        boolean wasDefault = Boolean.TRUE.equals(address.getIsDefault());
        memberAddressMapper.deleteById(id);

        if (wasDefault) {
            MemberAddress next = memberAddressMapper.selectOne(new LambdaQueryWrapper<MemberAddress>()
                    .eq(MemberAddress::getMemberId, memberId)
                    .orderByDesc(MemberAddress::getUpdateTime)
                    .last("LIMIT 1"));
            if (next != null) {
                MemberAddress update = new MemberAddress();
                update.setId(next.getId());
                update.setIsDefault(true);
                memberAddressMapper.updateById(update);
            }
        }
    }

    @Transactional
    public void setDefault(Long memberId, Long id) {
        getOwnedAddress(memberId, id);
        clearDefault(memberId);

        MemberAddress update = new MemberAddress();
        update.setId(id);
        update.setIsDefault(true);
        memberAddressMapper.updateById(update);
    }

    private MemberAddress getOwnedAddress(Long memberId, Long id) {
        MemberAddress address = memberAddressMapper.selectById(id);
        if (address == null || !memberId.equals(address.getMemberId())) {
            throw new BizException(ErrorCode.NOT_FOUND, "收货地址不存在");
        }
        return address;
    }

    private void clearDefault(Long memberId) {
        memberAddressMapper.update(null, new LambdaUpdateWrapper<MemberAddress>()
                .eq(MemberAddress::getMemberId, memberId)
                .eq(MemberAddress::getIsDefault, true)
                .set(MemberAddress::getIsDefault, false));
    }
}
