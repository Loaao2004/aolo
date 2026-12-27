-- 智能客服控制台菜单：运行总览、知识库（默认仅超级管理员可见）
-- 幂等：可重复执行。
SET NAMES utf8mb4;

INSERT INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
VALUES (0, 'agent-overview', '智能客服·运行总览', '/agent/overview', 'platform:agent:overview:view', 'MENU', 'dashboard', 205, 'ENABLED'),
       (0, 'agent-knowledge', '智能客服·知识库', '/agent/knowledge', 'platform:agent:kb:view', 'MENU', 'clipboard', 212, 'ENABLED')
ON DUPLICATE KEY UPDATE
    `parent_id`  = VALUES(`parent_id`),
    `name`       = VALUES(`name`),
    `path`       = VALUES(`path`),
    `permission` = VALUES(`permission`),
    `type`       = VALUES(`type`),
    `icon`       = VALUES(`icon`),
    `sort_order` = VALUES(`sort_order`),
    `status`     = VALUES(`status`);

DELETE rm
FROM `platform_role_menu` rm
         JOIN `platform_role` r ON r.id = rm.role_id
         JOIN `platform_menu` m ON m.id = rm.menu_id
WHERE m.menu_key IN ('agent-overview', 'agent-knowledge')
  AND r.role_key <> 'SUPER_ADMIN';

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         JOIN `platform_menu` m ON m.menu_key IN ('agent-overview', 'agent-knowledge')
WHERE r.role_key = 'SUPER_ADMIN';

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
     WHERE `menu_key` IN (''agent-overview'', ''agent-knowledge'')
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
     WHERE m.menu_key IN (''agent-overview'', ''agent-knowledge'')
       AND r.role_key <> ''SUPER_ADMIN''',
    'SELECT 1');
PREPARE stmt FROM @sync_account_role_menu;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sync_account_super_admin := IF(@account_menu_exists > 0,
    'INSERT IGNORE INTO `aolo_account`.`platform_role_menu` (`role_id`, `menu_id`)
     SELECT r.id, m.id
     FROM `aolo_account`.`platform_role` r
              JOIN `aolo_account`.`platform_menu` m ON m.menu_key IN (''agent-overview'', ''agent-knowledge'')
     WHERE r.role_key = ''SUPER_ADMIN''',
    'SELECT 1');
PREPARE stmt FROM @sync_account_super_admin;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
