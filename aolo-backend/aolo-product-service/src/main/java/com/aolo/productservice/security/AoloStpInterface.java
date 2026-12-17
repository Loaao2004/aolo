package com.aolo.productservice.security;

import cn.dev33.satoken.stp.StpInterface;
import com.aolo.client.account.AccountInternalClient;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Phase 3.3：Sa-Token 权限数据来源（平台 / 商家两套登录态）。
 * 权限点经账户服务内部 API 实时查询（不做本地缓存，账号/角色变更即时生效）。
 */
@Component
public class AoloStpInterface implements StpInterface {

    private final AccountInternalClient accountInternalClient;

    public AoloStpInterface(AccountInternalClient accountInternalClient) {
        this.accountInternalClient = accountInternalClient;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        if (loginId == null) {
            return List.of();
        }
        Long userId = Long.valueOf(loginId.toString());
        if ("platform".equals(loginType)) {
            return accountInternalClient.platformPermissions(userId);
        }
        if ("merchant".equals(loginType)) {
            return accountInternalClient.merchantPermissions(userId);
        }
        return List.of();
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        if (loginId == null) {
            return List.of();
        }
        Long userId = Long.valueOf(loginId.toString());
        if ("platform".equals(loginType)) {
            return accountInternalClient.platformRoles(userId);
        }
        if ("merchant".equals(loginType)) {
            return accountInternalClient.merchantRoles(userId);
        }
        return List.of();
    }
}
