package com.aolo.trade.port;

import com.aolo.trade.port.dto.MerchantUserInfo;

import java.util.Collection;
import java.util.Map;

/**
 * 交易域访问账户域（商家/店铺）的端口。
 * 本地单体由 aolo-integration 中的适配器实现；后续可替换为 account-service 内部 API。
 */
public interface MerchantAccessPort {

    /**
     * 校验商家账号与商家主体都处于可用状态，返回商家账号信息。
     */
    MerchantUserInfo requireActiveUser(Long merchantUserId);

    /**
     * 按 merchantId 判断商家主体是否可售（APPROVED）。
     */
    boolean isApprovedMerchant(Long merchantId);

    /**
     * 查询单个商家名称，不存在返回 null。
     */
    String merchantName(Long merchantId);

    /**
     * 批量查询商家名称（merchantId -> merchantName）。
     */
    Map<Long, String> merchantNames(Collection<Long> merchantIds);
}
