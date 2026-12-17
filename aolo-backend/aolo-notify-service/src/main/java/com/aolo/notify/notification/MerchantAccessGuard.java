package com.aolo.notify.notification;

import com.aolo.notify.account.AccountInternalClient;
import org.springframework.stereotype.Component;

/**
 * 商家访问校验（Phase 3.3 起改调账户域内部 API，不再只读业务库）：
 * 口径与单体 MerchantAccessService.requireActive 一致：账号须 NORMAL、商家主体须 APPROVED，
 * 按 merchantId 归到商家共享收件箱；错误码/文案与单体一致（账号不存在 → 业务码 401；账号禁用 / 商家禁用 → 业务码 403）。
 */
@Component
public class MerchantAccessGuard {

    private final AccountInternalClient accountInternalClient;

    public MerchantAccessGuard(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    public Long requireActiveMerchantId(Long merchantUserId) {
        return accountInternalClient.requireActiveMerchantId(merchantUserId);
    }
}
