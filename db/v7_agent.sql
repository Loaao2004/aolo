-- 智能客服：独立 schema aolo_agent（厂商配置、会话、消息）+ 平台端菜单/权限（仅超级管理员默认可见）
-- 幂等：可重复执行，不删除已有会话与厂商数据。
SET NAMES utf8mb4;

CREATE DATABASE IF NOT EXISTS `aolo_agent` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `aolo_agent`.`agent_provider` (
    `id`              BIGINT       NOT NULL AUTO_INCREMENT,
    `name`            VARCHAR(64)  NOT NULL COMMENT '展示名称',
    `base_url`        VARCHAR(255) NOT NULL COMMENT 'OpenAI 兼容地址（含 /v1 等前缀）',
    `model`           VARCHAR(128) NOT NULL COMMENT '模型名',
    `api_key_cipher`  VARCHAR(1024) NOT NULL COMMENT 'API Key 密文（AES-256-GCM）',
    `api_key_last4`   VARCHAR(8)   NOT NULL COMMENT 'API Key 后 4 位（掩码展示）',
    `weight`          INT          NOT NULL DEFAULT 1 COMMENT '分流权重 1~10',
    `timeout_ms`      INT          NOT NULL DEFAULT 30000 COMMENT '等待响应头/首包超时（毫秒）',
    `enabled`         TINYINT(1)   NOT NULL DEFAULT 1 COMMENT '是否启用',
    `sort_order`      INT          NOT NULL DEFAULT 0 COMMENT '列表排序',
    `created_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='智能客服模型厂商接入';

CREATE TABLE IF NOT EXISTS `aolo_agent`.`agent_conversation` (
    `id`                    BIGINT       NOT NULL AUTO_INCREMENT,
    `conversation_no`       VARCHAR(40)  NOT NULL COMMENT '对外会话号',
    `buyer_id`              BIGINT       NULL COMMENT '登录买家 ID；游客会话为空',
    `guest_id`              VARCHAR(64)  NULL COMMENT '游客标识（前端 localStorage 生成）',
    `title`                 VARCHAR(120) NOT NULL DEFAULT '新对话' COMMENT '首问摘要',
    `status`                VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE' COMMENT 'ACTIVE / WAITING_HUMAN',
    `last_provider_id`      BIGINT       NULL COMMENT '最近回答使用的厂商',
    `last_provider_name`    VARCHAR(64)  NULL COMMENT '最近厂商名称快照',
    `handoff_requested_at`  DATETIME     NULL COMMENT '用户要求人工的时间',
    `created_at`            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    `updated_at`            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_agent_conversation_no` (`conversation_no`),
    KEY `idx_agent_conversation_buyer` (`buyer_id`),
    KEY `idx_agent_conversation_guest` (`guest_id`),
    KEY `idx_agent_conversation_status` (`status`, `updated_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='智能客服会话';

CREATE TABLE IF NOT EXISTS `aolo_agent`.`agent_message` (
    `id`                BIGINT       NOT NULL AUTO_INCREMENT,
    `conversation_id`   BIGINT       NOT NULL,
    `role`              VARCHAR(16)  NOT NULL COMMENT 'USER / ASSISTANT / SYSTEM / TOOL',
    `content`           TEXT         NULL,
    `tool_name`         VARCHAR(64)  NULL,
    `tool_args`         TEXT         NULL,
    `tool_result`       MEDIUMTEXT   NULL,
    `provider_id`       BIGINT       NULL,
    `provider_name`     VARCHAR(64)  NULL,
    `model`             VARCHAR(128) NULL,
    `latency_ms`        INT          NULL,
    `prompt_tokens`     INT          NULL,
    `completion_tokens` INT          NULL,
    `status`            VARCHAR(16)  NOT NULL DEFAULT 'OK' COMMENT 'OK / ERROR',
    `links_json`        TEXT         NULL COMMENT '助手消息附带的跳转按钮 JSON',
    `rag_sources_json`  TEXT         NULL COMMENT 'RAG 命中的知识库来源 JSON',
    `created_at`        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_agent_message_conv` (`conversation_id`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='智能客服消息';

-- 平台端菜单（平铺菜单，与现有平台菜单口径一致）
INSERT INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`)
VALUES (0, 'agent-providers', '智能客服·模型接入', '/agent/providers', 'platform:agent:provider:manage', 'MENU', 'monitor', 210, 'ENABLED'),
       (0, 'agent-conversations', '智能客服·会话记录', '/agent/conversations', 'platform:agent:conversation:view', 'MENU', 'log', 215, 'ENABLED')
ON DUPLICATE KEY UPDATE
    `parent_id`  = VALUES(`parent_id`),
    `name`       = VALUES(`name`),
    `path`       = VALUES(`path`),
    `permission` = VALUES(`permission`),
    `type`       = VALUES(`type`),
    `icon`       = VALUES(`icon`),
    `sort_order` = VALUES(`sort_order`),
    `status`     = VALUES(`status`);

-- 只授予 SUPER_ADMIN：先清理非超管角色对该菜单的授权，再补齐超管授权
DELETE rm
FROM `platform_role_menu` rm
         JOIN `platform_role` r ON r.id = rm.role_id
         JOIN `platform_menu` m ON m.id = rm.menu_id
WHERE m.menu_key IN ('agent-providers', 'agent-conversations')
  AND r.role_key <> 'SUPER_ADMIN';

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id
FROM `platform_role` r
         JOIN `platform_menu` m ON m.menu_key IN ('agent-providers', 'agent-conversations')
WHERE r.role_key = 'SUPER_ADMIN';

-- 已拆分分域（v5_domain_schemas.sql）的环境：account-service 读取 `aolo_account`.`platform_menu`，需同步菜单与授权。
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
     WHERE `menu_key` IN (''agent-providers'', ''agent-conversations'')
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
     WHERE m.menu_key IN (''agent-providers'', ''agent-conversations'')
       AND r.role_key <> ''SUPER_ADMIN''',
    'SELECT 1');
PREPARE stmt FROM @sync_account_role_menu;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @sync_account_super_admin := IF(@account_menu_exists > 0,
    'INSERT IGNORE INTO `aolo_account`.`platform_role_menu` (`role_id`, `menu_id`)
     SELECT r.id, m.id
     FROM `aolo_account`.`platform_role` r
              JOIN `aolo_account`.`platform_menu` m ON m.menu_key IN (''agent-providers'', ''agent-conversations'')
     WHERE r.role_key = ''SUPER_ADMIN''',
    'SELECT 1');
PREPARE stmt FROM @sync_account_super_admin;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
