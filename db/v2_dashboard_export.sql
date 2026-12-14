-- 平台看板导出权限点（T-1214-10）
INSERT IGNORE INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
VALUES (0, 'dashboard-export', '看板导出', NULL, 'platform:dashboard:export', 'BUTTON', 'download', 6, 'ENABLED');

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         CROSS JOIN `platform_menu` m
WHERE r.role_key IN ('SUPER_ADMIN', 'PLATFORM_ADMIN')
  AND m.menu_key = 'dashboard-export';
