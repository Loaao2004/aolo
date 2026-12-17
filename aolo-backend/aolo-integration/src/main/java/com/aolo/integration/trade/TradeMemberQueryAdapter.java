package com.aolo.integration.trade;

import com.aolo.integration.account.AccountInternalClient;
import com.aolo.integration.account.dto.AccountMember;
import com.aolo.trade.port.MemberQueryPort;
import com.aolo.trade.port.dto.MemberInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * trade.MemberQueryPort 适配：经账户服务内部 API 批量查询买家展示信息（Phase 3.3）。
 */
@Component
public class TradeMemberQueryAdapter implements MemberQueryPort {

    private final AccountInternalClient accountInternalClient;

    public TradeMemberQueryAdapter(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public Map<Long, MemberInfo> findMembers(Collection<Long> memberIds) {
        if (memberIds == null || memberIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, AccountMember> members = accountInternalClient.findMembers(memberIds);
        Map<Long, MemberInfo> result = new LinkedHashMap<>();
        for (Map.Entry<Long, AccountMember> entry : members.entrySet()) {
            MemberInfo info = new MemberInfo();
            info.setId(entry.getKey());
            info.setNickname(entry.getValue() == null ? null : entry.getValue().getNickname());
            result.put(entry.getKey(), info);
        }
        return result;
    }
}
