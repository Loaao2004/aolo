-- ------------------------------------------------------------
-- V2.2 平台治理：RBAC（角色/菜单/角色菜单）与操作审计日志
-- ------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `platform_role`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `role_key`    varchar(64)  NOT NULL COMMENT '角色标识，如 SUPER_ADMIN',
    `role_name`   varchar(64)  NOT NULL COMMENT '角色名称',
    `description` varchar(255)  DEFAULT NULL COMMENT '角色说明',
    `built_in`    tinyint      NOT NULL DEFAULT 0 COMMENT '是否内置：1 是 / 0 否',
    `status`      varchar(32)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_role_key` (`role_key`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='平台角色';

CREATE TABLE IF NOT EXISTS `platform_menu`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `parent_id`   bigint       NOT NULL DEFAULT 0 COMMENT '父菜单ID，0 为顶级',
    `menu_key`    varchar(64)  NOT NULL COMMENT '菜单标识',
    `name`        varchar(64)  NOT NULL COMMENT '菜单名称',
    `path`        varchar(200)  DEFAULT NULL COMMENT '前端路由',
    `permission`  varchar(100)  DEFAULT NULL COMMENT '权限标识，如 platform:role:manage',
    `type`        varchar(16)  NOT NULL DEFAULT 'MENU' COMMENT 'MENU / BUTTON',
    `icon`        varchar(64)   DEFAULT NULL COMMENT '图标标识',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序，越小越靠前',
    `status`      varchar(32)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_menu_key` (`menu_key`),
    KEY `idx_parent_sort` (`parent_id`, `sort_order`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='平台菜单';

CREATE TABLE IF NOT EXISTS `platform_role_menu`
(
    `role_id` bigint NOT NULL COMMENT '角色ID',
    `menu_id` bigint NOT NULL COMMENT '菜单ID',
    PRIMARY KEY (`role_id`, `menu_id`),
    KEY `idx_menu` (`menu_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='角色菜单关联';

CREATE TABLE IF NOT EXISTS `platform_audit_log`
(
    `id`           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `user_id`      bigint        DEFAULT NULL COMMENT '平台用户ID',
    `username`     varchar(64)   DEFAULT NULL COMMENT '操作账号',
    `role_key`     varchar(64)   DEFAULT NULL COMMENT '操作角色',
    `method`       varchar(10)  NOT NULL COMMENT 'HTTP 方法',
    `path`         varchar(300) NOT NULL COMMENT '请求路径',
    `action`       varchar(100)  DEFAULT NULL COMMENT '处理方法名',
    `request_body` text COMMENT '请求体（敏感字段已脱敏）',
    `status_code`  int          NOT NULL DEFAULT 200 COMMENT '业务状态码',
    `error_msg`    varchar(500)  DEFAULT NULL COMMENT '失败信息',
    `ip`           varchar(64)   DEFAULT NULL COMMENT '客户端 IP',
    `duration_ms`  int           DEFAULT NULL COMMENT '耗时（毫秒）',
    `create_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_user_time` (`user_id`, `create_time`),
    KEY `idx_path_time` (`path`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='平台操作审计日志';

-- ------------------------------------------------------------
-- 内置角色
-- ------------------------------------------------------------
INSERT IGNORE INTO `platform_role` (`role_key`, `role_name`, `description`, `built_in`, `status`)
VALUES ('SUPER_ADMIN', '超级管理员', '拥有平台全部权限', 1, 'ENABLED'),
       ('PLATFORM_ADMIN', '平台运营', '商家/商品/订单/营销等业务权限', 1, 'ENABLED'),
       ('PLATFORM_AUDITOR', '审核专员', '商家、商品、分类与订单售后审核', 1, 'ENABLED');

-- ------------------------------------------------------------
-- 菜单（与现有平台端导航一致，另加账号/角色/审计）
-- ------------------------------------------------------------
INSERT IGNORE INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
VALUES (0, 'merchants', '商家审核', '/merchants', 'platform:merchant:view', 'MENU', 'shop', 10, 'ENABLED'),
       (0, 'product-audits', '商品审核', '/product-audits', 'platform:product:audit', 'MENU', 'box', 20, 'ENABLED'),
       (0, 'categories', '分类管理', '/categories', 'platform:category:manage', 'MENU', 'grid', 30, 'ENABLED'),
       (0, 'merchant-accounts', '商家账号', '/merchant-accounts', 'platform:merchant-account:manage', 'MENU', 'user', 40, 'ENABLED'),
       (0, 'orders', '订单监管', '/orders', 'platform:order:view', 'MENU', 'order', 50, 'ENABLED'),
       (0, 'after-sales', '售后监管', '/after-sales', 'platform:after-sale:view', 'MENU', 'after', 60, 'ENABLED'),
       (0, 'coupons', '优惠券', '/coupons', 'platform:coupon:manage', 'MENU', 'ticket', 70, 'ENABLED'),
       (0, 'banners', '首页 Banner', '/banners', 'platform:banner:manage', 'MENU', 'banner', 80, 'ENABLED'),
       (0, 'seckill', '限时秒杀', '/seckill', 'platform:seckill:manage', 'MENU', 'seckill', 90, 'ENABLED'),
       (0, 'commissions', '佣金管理', '/commissions', 'platform:commission:view', 'MENU', 'coin', 100, 'ENABLED'),
       (0, 'platform-accounts', '平台账号', '/platform-accounts', 'platform:account:manage', 'MENU', 'user', 110, 'ENABLED'),
       (0, 'roles', '角色权限', '/roles', 'platform:role:manage', 'MENU', 'shield', 120, 'ENABLED'),
       (0, 'audit-logs', '审计日志', '/audit-logs', 'platform:audit:view', 'MENU', 'log', 130, 'ENABLED');

-- ------------------------------------------------------------
-- 角色菜单：SUPER_ADMIN 全部；PLATFORM_ADMIN 业务菜单；PLATFORM_AUDITOR 审核相关
-- ------------------------------------------------------------
INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         CROSS JOIN `platform_menu` m
WHERE r.role_key = 'SUPER_ADMIN';

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         CROSS JOIN `platform_menu` m
WHERE r.role_key = 'PLATFORM_ADMIN'
  AND m.menu_key IN ('merchants', 'product-audits', 'categories', 'merchant-accounts',
                     'orders', 'after-sales', 'coupons', 'banners', 'seckill', 'commissions');

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         CROSS JOIN `platform_menu` m
WHERE r.role_key = 'PLATFORM_AUDITOR'
  AND m.menu_key IN ('merchants', 'product-audits', 'categories', 'orders', 'after-sales');
