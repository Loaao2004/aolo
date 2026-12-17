package com.aolo.notify.notification;

import com.aolo.notify.account.AccountInternalClient;
import org.springframework.stereotype.Component;

/**
 * 平台接口权限校验（Phase 3.3 起改调账户域内部 API，不再只读平台 RBAC 表）：
 * 口径与单体 PlatformRbacService.permissionsOf 一致：账号须 NORMAL；SUPER_ADMIN 拥有全部 ENABLED 菜单权限；
 * 其余角色须 ENABLED 且经 role_menu 绑定 ENABLED 菜单。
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
