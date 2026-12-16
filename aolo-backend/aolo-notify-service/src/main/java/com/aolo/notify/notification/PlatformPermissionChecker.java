package com.aolo.notify.notification;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 平台接口权限校验（只读平台 RBAC 表 platform_user / platform_role / platform_menu / platform_role_menu），
 * 口径与单体 PlatformRbacService.permissionsOf 一致：
 * 账号须 NORMAL；SUPER_ADMIN 拥有全部 ENABLED 菜单权限；其余角色须 ENABLED 且经 role_menu 绑定 ENABLED 菜单。
 */
@Component
public class PlatformPermissionChecker {

    private static final String SUPER_ADMIN = "SUPER_ADMIN";

    private final JdbcTemplate jdbcTemplate;

    public PlatformPermissionChecker(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean hasPermission(Long userId, String permission) {
        if (userId == null || permission == null) {
            return false;
        }
        List<String[]> users = jdbcTemplate.query(
                "SELECT role_key, status FROM platform_user WHERE id = ?",
                (rs, rowNum) -> new String[]{rs.getString("role_key"), rs.getString("status")}, userId);
        if (users.isEmpty() || !"NORMAL".equals(users.get(0)[1])) {
            return false;
        }
        String roleKey = users.get(0)[0];
        if (SUPER_ADMIN.equals(roleKey)) {
            Integer count = jdbcTemplate.queryForObject(
                    "SELECT COUNT(*) FROM platform_menu WHERE status = 'ENABLED' AND permission = ?",
                    Integer.class, permission);
            return count != null && count > 0;
        }
        if (roleKey == null || roleKey.isBlank()) {
            return false;
        }
        List<Long> roleIds = jdbcTemplate.query(
                "SELECT id FROM platform_role WHERE role_key = ? AND status = 'ENABLED'",
                (rs, rowNum) -> rs.getLong(1), roleKey);
        if (roleIds.isEmpty()) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM platform_role_menu rm JOIN platform_menu m ON m.id = rm.menu_id "
                        + "WHERE rm.role_id = ? AND m.status = 'ENABLED' AND m.permission = ?",
                Integer.class, roleIds.get(0), permission);
        return count != null && count > 0;
    }
}
