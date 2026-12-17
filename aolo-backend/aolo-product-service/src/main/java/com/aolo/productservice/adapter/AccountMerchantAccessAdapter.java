package com.aolo.productservice.adapter;

import com.aolo.client.account.AccountInternalClient;
import com.aolo.client.account.dto.AccountMerchant;
import com.aolo.client.account.dto.AccountMerchantUser;
import com.aolo.product.port.MerchantAccessPort;
import com.aolo.product.port.dto.MerchantInfo;
import com.aolo.product.port.dto.MerchantUserInfo;
import org.springframework.stereotype.Component;

/**
 * 商品域 MerchantAccessPort 适配：经账户服务内部 API 访问商家账号/主体（Phase 3.3 / 3.4）。
 */
@Component
public class AccountMerchantAccessAdapter implements MerchantAccessPort {

    private final AccountInternalClient accountInternalClient;

    public AccountMerchantAccessAdapter(AccountInternalClient accountInternalClient) {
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
    public MerchantInfo findMerchant(Long merchantId) {
        AccountMerchant merchant = accountInternalClient.findMerchant(merchantId);
        if (merchant == null) {
            return null;
        }
        MerchantInfo info = new MerchantInfo();
        info.setId(merchant.getId());
        info.setMerchantName(merchant.getMerchantName());
        info.setStatus(merchant.getStatus());
        return info;
    }
}
