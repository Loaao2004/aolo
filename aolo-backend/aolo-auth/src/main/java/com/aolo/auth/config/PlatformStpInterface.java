package com.aolo.auth.config;

import cn.dev33.satoken.stp.StpInterface;
import com.aolo.account.platform.service.PlatformRbacService;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * Sa-Token 权限数据来源：仅对 platform 登录态提供角色与权限。
 */
@Component
public class PlatformStpInterface implements StpInterface {

    private final PlatformRbacService platformRbacService;

    public PlatformStpInterface(PlatformRbacService platformRbacService) {
        this.platformRbacService = platformRbacService;
    }

    @Override
    public List<String> getPermissionList(Object loginId, String loginType) {
        if (!"platform".equals(loginType) || loginId == null) {
            return List.of();
        }
        return platformRbacService.permissionsOf(Long.valueOf(loginId.toString()));
    }

    @Override
    public List<String> getRoleList(Object loginId, String loginType) {
        if (!"platform".equals(loginType) || loginId == null) {
            return List.of();
        }
        return platformRbacService.roleKeysOf(Long.valueOf(loginId.toString()));
    }
}
