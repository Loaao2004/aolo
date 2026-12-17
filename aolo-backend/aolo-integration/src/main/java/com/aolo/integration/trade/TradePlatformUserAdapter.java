package com.aolo.integration.trade;

import com.aolo.client.account.AccountInternalClient;
import com.aolo.trade.port.PlatformUserQueryPort;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * trade.PlatformUserQueryPort 适配：经账户服务内部 API 查询启用中的平台账号 ID（Phase 3.6）。
 */
@Component
public class TradePlatformUserAdapter implements PlatformUserQueryPort {

    private final AccountInternalClient accountInternalClient;

    public TradePlatformUserAdapter(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public List<Long> activePlatformUserIds() {
        return accountInternalClient.activePlatformUserIds();
    }
}
