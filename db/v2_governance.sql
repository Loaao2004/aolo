-- ------------------------------------------------------------
-- V2.2 平台治理：审核历史、违规处罚、看板菜单
-- ------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `audit_history`
(
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `biz_type`      varchar(32)  NOT NULL COMMENT '业务类型：MERCHANT / PRODUCT',
    `biz_id`        bigint       NOT NULL COMMENT '业务ID',
    `merchant_id`   bigint        DEFAULT NULL COMMENT '商家ID（商品审核/商家审核通过后）',
    `biz_no`        varchar(64)   DEFAULT NULL COMMENT '业务单号/编码',
    `biz_name`      varchar(200)  DEFAULT NULL COMMENT '业务名称快照',
    `action`        varchar(32)  NOT NULL COMMENT 'APPROVE / REJECT / FORCE_OFF_SHELF',
    `remark`        varchar(500)  DEFAULT NULL COMMENT '审核/处理备注',
    `operator_id`   bigint        DEFAULT NULL COMMENT '操作人 platform_user.id',
    `operator_name` varchar(64)   DEFAULT NULL COMMENT '操作人账号快照',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_biz` (`biz_type`, `biz_id`, `create_time`),
    KEY `idx_merchant` (`merchant_id`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='平台审核历史';

CREATE TABLE IF NOT EXISTS `merchant_penalty`
(
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `merchant_id`   bigint       NOT NULL COMMENT '商家ID',
    `penalty_type`  varchar(32)  NOT NULL COMMENT 'WARNING / SUSPEND / BAN',
    `reason`        varchar(500) NOT NULL COMMENT '处罚原因',
    `status`        varchar(32)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / REVOKED',
    `start_time`    datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '生效时间',
    `end_time`      datetime      DEFAULT NULL COMMENT '预计结束时间（可空）',
    `operator_id`   bigint        DEFAULT NULL COMMENT '操作人 platform_user.id',
    `operator_name` varchar(64)   DEFAULT NULL COMMENT '操作人账号快照',
    `revoke_time`   datetime      DEFAULT NULL COMMENT '撤销时间',
    `revoked_by`    bigint        DEFAULT NULL COMMENT '撤销人 platform_user.id',
    `revoke_reason` varchar(500)  DEFAULT NULL COMMENT '撤销原因',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_merchant_status` (`merchant_id`, `status`, `create_time`),
    KEY `idx_status_time` (`status`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商家违规处罚';

-- ------------------------------------------------------------
-- 新增菜单：数据看板 / 审核历史 / 违规处罚
-- ------------------------------------------------------------
INSERT IGNORE INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
VALUES (0, 'dashboard', '数据看板', '/dashboard', 'platform:dashboard:view', 'MENU', 'chart', 5, 'ENABLED'),
       (0, 'audit-history', '审核历史', '/audit-history', 'platform:audit-history:view', 'MENU', 'log', 125, 'ENABLED'),
       (0, 'penalties', '违规处罚', '/penalties', 'platform:penalty:manage', 'MENU', 'shield', 126, 'ENABLED');

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         CROSS JOIN `platform_menu` m
WHERE r.role_key = 'SUPER_ADMIN'
  AND m.menu_key IN ('dashboard', 'audit-history', 'penalties');

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         CROSS JOIN `platform_menu` m
WHERE r.role_key = 'PLATFORM_ADMIN'
  AND m.menu_key IN ('dashboard', 'audit-history', 'penalties');

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         CROSS JOIN `platform_menu` m
WHERE r.role_key = 'PLATFORM_AUDITOR'
  AND m.menu_key IN ('dashboard', 'audit-history');
