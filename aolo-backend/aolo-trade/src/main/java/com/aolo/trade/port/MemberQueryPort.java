package com.aolo.trade.port;

import com.aolo.trade.port.dto.MemberInfo;

import java.util.Collection;
import java.util.Map;

/**
 * 交易域查询买家展示信息的端口。
 */
public interface MemberQueryPort {

    /**
     * 批量查询买家展示信息（memberId -> MemberInfo）。
     */
    Map<Long, MemberInfo> findMembers(Collection<Long> memberIds);
}
