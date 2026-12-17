package com.aolo.integration.trade;

import com.aolo.integration.account.AccountInternalClient;
import com.aolo.integration.account.dto.AccountMerchant;
import com.aolo.integration.account.dto.AccountMerchantUser;
import com.aolo.trade.port.MerchantAccessPort;
import com.aolo.trade.port.dto.MerchantUserInfo;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.Map;

/**
 * trade.MerchantAccessPort 适配：经账户服务内部 API 访问商家账号/主体（Phase 3.3）。
 */
@Component
public class TradeMerchantAccessAdapter implements MerchantAccessPort {

    private final AccountInternalClient accountInternalClient;

    public TradeMerchantAccessAdapter(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public MerchantUserInfo requireActiveUser(Long merchantUserId) {
        AccountMerchantUser user = accountInternalClient.requireActiveMerchantUser(merchantUserId);
        MerchantUserInfo info = new MerchantUserInfo();
        info.setId(user.getId());
        info.setMerchantId(user.getMerchantId());
        info.setUsername(user.getUsername());
        info.setRoleKey(user.getRoleKey());
        info.setStatus(user.getStatus());
        return info;
    }

    @Override
    public boolean isApprovedMerchant(Long merchantId) {
        return accountInternalClient.isApprovedMerchant(merchantId);
    }

    @Override
    public String merchantName(Long merchantId) {
        AccountMerchant merchant = accountInternalClient.findMerchant(merchantId);
        return merchant == null ? null : merchant.getMerchantName();
    }

    @Override
    public Map<Long, String> merchantNames(Collection<Long> merchantIds) {
        return accountInternalClient.merchantNames(merchantIds);
    }
}
