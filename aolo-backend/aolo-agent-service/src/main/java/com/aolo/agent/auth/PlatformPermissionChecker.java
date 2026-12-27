package com.aolo.agent.auth;

import org.springframework.stereotype.Component;

/**
 * 平台接口权限校验（经账户域内部 API，口径与 notify-service 一致）。
 */
@Component
public class PlatformPermissionChecker {

    private final AccountInternalClient accountInternalClient;

    public PlatformPermissionChecker(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    public boolean hasPermission(Long userId, String permission) {
        return accountInternalClient.hasPermission(userId, permission);
    }
}
