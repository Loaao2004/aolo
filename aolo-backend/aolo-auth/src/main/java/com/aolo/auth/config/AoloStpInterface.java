package com.aolo.auth.config;

import cn.dev33.satoken.stp.StpInterface;
import com.aolo.account.merchant.service.MerchantPermissionService;
import com.aolo.account.platform.service.PlatformRbacService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Sa-Token 权限数据来源：platform 与 merchant 两套登录态。
 */
@Component
public class AoloStpInterface implements StpInterface {

    private final PlatformRbacService platformRbacService;
    private final MerchantPermissionService merchantPermissionService;

    public AoloStpInterface(PlatformRbacService platformRbacService,
                            MerchantPermissionService merchantPermissionService) {
        this.platformRbacService = platformRbacService;
        this.merchantPermissionService = merchantPermissionService;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        if (loginId == null) {
            return List.of();
        }
        Long userId = Long.valueOf(loginId.toString());
        if ("platform".equals(loginType)) {
            return platformRbacService.permissionsOf(userId);
        }
        if ("merchant".equals(loginType)) {
            return merchantPermissionService.permissionsOf(userId);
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
            return platformRbacService.roleKeysOf(userId);
        }
        if ("merchant".equals(loginType)) {
            return merchantPermissionService.rolesOf(userId);
        }
        return List.of();
    }
}
