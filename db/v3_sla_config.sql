-- T-1216-01 售后 SLA 阈值配置（单行表，平台可在线调整）
CREATE TABLE IF NOT EXISTS `after_sale_sla_config`
(
    `id`            bigint   NOT NULL COMMENT '固定 1',
    `warn_hours`    int      NOT NULL DEFAULT 24 COMMENT '预警阈值（小时）',
    `overdue_hours` int      NOT NULL DEFAULT 48 COMMENT '超时阈值（小时）',
    `update_by`     bigint            DEFAULT NULL COMMENT '最后修改的平台账号 ID',
    `update_time`   datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='售后 SLA 阈值配置';

INSERT IGNORE INTO `after_sale_sla_config` (`id`, `warn_hours`, `overdue_hours`)
VALUES (1, 24, 48);

-- 平台售后 SLA 阈值修改权限（按钮）
INSERT IGNORE INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
VALUES (0, 'after-sale-sla-config', '售后SLA阈值配置', NULL, 'platform:after-sale:sla-config', 'BUTTON', NULL, 61, 'ENABLED');

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         JOIN `platform_menu` m ON m.menu_key = 'after-sale-sla-config'
WHERE r.role_key IN ('SUPER_ADMIN', 'PLATFORM_ADMIN');
