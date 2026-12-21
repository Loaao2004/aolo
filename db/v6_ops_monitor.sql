-- 运维监管菜单（仅超级管理员可见/可用）：平台端「运维监管」页面与 `/api/platform/ops/**` 接口权限点
-- 幂等：重复执行只更新菜单定义并补齐 SUPER_ADMIN 授权，不删除其他数据。
SET NAMES utf8mb4;

INSERT INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
VALUES (0, 'ops-monitor', '运维监管', '/ops', 'platform:ops:view', 'MENU', 'monitor', 200, 'ENABLED')
ON DUPLICATE KEY UPDATE
    `parent_id`  = VALUES(`parent_id`),
    `name`       = VALUES(`name`),
    `path`       = VALUES(`path`),
    `permission` = VALUES(`permission`),
    `type`       = VALUES(`type`),
    `icon`       = VALUES(`icon`),
    `sort_order` = VALUES(`sort_order`),
    `status`     = VALUES(`status`);

-- 只授予 SUPER_ADMIN：先清理非超管角色对该菜单的授权（防止此前误授权），再补齐超管授权
DELETE rm
FROM `platform_role_menu` rm
         JOIN `platform_role` r ON r.id = rm.role_id
         JOIN `platform_menu` m ON m.id = rm.menu_id
WHERE m.menu_key = 'ops-monitor'
  AND r.role_key <> 'SUPER_ADMIN';

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         JOIN `platform_menu` m ON m.menu_key = 'ops-monitor'
WHERE r.role_key = 'SUPER_ADMIN';

-- 已拆分分域（v5_domain_schemas.sql）的环境：account-service 读取 `aolo_account`.`platform_menu`，
-- 需同步菜单定义与超管授权。全新初始化时 aolo_account 尚未创建，跳过即可，由 v5 统一复制。
SET @account_menu_exists := (
    SELECT COUNT(*)
    FROM information_schema.TABLES
    WHERE TABLE_SCHEMA = 'aolo_account'
      AND TABLE_NAME = 'platform_menu'
);

SET @sync_account_menu := IF(@account_menu_exists > 0,
    'INSERT INTO `aolo_account`.`platform_menu`
        (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
     SELECT `parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`
     FROM `aolo`.`platform_menu`
     WHERE `menu_key` = ''ops-monitor''
     ON DUPLICATE KEY UPDATE
        `parent_id`  = VALUES(`parent_id`),
        `name`       = VALUES(`name`),
        `path`       = VALUES(`path`),
        `permission` = VALUES(`permission`),
        `type`       = VALUES(`type`),
        `icon`       = VALUES(`icon`),
        `sort_order` = VALUES(`sort_order`),
        `status`     = VALUES(`status`)',
    'SELECT 1');
PREPARE stmt FROM @sync_account_menu;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sync_account_role_menu := IF(@account_menu_exists > 0,
    'DELETE rm
     FROM `aolo_account`.`platform_role_menu` rm
              JOIN `aolo_account`.`platform_role` r ON r.id = rm.role_id
              JOIN `aolo_account`.`platform_menu` m ON m.id = rm.menu_id
     WHERE m.menu_key = ''ops-monitor''
       AND r.role_key <> ''SUPER_ADMIN''',
    'SELECT 1');
PREPARE stmt FROM @sync_account_role_menu;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sync_account_super_admin := IF(@account_menu_exists > 0,
    'INSERT IGNORE INTO `aolo_account`.`platform_role_menu` (`role_id`, `menu_id`)
     SELECT r.id, m.id
     FROM `aolo_account`.`platform_role` r
              JOIN `aolo_account`.`platform_menu` m ON m.menu_key = ''ops-monitor''
     WHERE r.role_key = ''SUPER_ADMIN''',
    'SELECT 1');
PREPARE stmt FROM @sync_account_super_admin;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
