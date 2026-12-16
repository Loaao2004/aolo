package com.aolo.integration.trade;

import com.aolo.account.member.entity.Member;
import com.aolo.account.member.mapper.MemberMapper;
import com.aolo.trade.port.MemberQueryPort;
import com.aolo.trade.port.dto.MemberInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * trade.MemberQueryPort 的本地适配：委托 account 域 MemberMapper。
 */
@Component
public class TradeMemberQueryAdapter implements MemberQueryPort {

    private final MemberMapper memberMapper;

    public TradeMemberQueryAdapter(MemberMapper memberMapper) {
        this.memberMapper = memberMapper;
    }

    @Override
    public Map<Long, MemberInfo> findMembers(Collection<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return Map.of();
        }
        return memberMapper.selectBatchIds(memberIds).stream()
                .collect(Collectors.toMap(Member::getId, TradeMemberQueryAdapter::toInfo, (a, b) -> a));
    }

    private static MemberInfo toInfo(Member member) {
        MemberInfo info = new MemberInfo();
        info.setId(member.getId());
        info.setNickname(member.getNickname());
        return info;
    }
}
