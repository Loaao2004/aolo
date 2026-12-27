-- 智能客服增强：回答点赞/点踩、RAG 未命中提问记录、知识库在线编辑（内置/自定义/人工覆盖）
-- 幂等：可重复执行。
SET NAMES utf8mb4;

-- 1. agent_message 增加用户反馈字段（1 赞 / -1 踩）
SET @fb_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_message'
      AND COLUMN_NAME = 'feedback'
);
SET @add_fb_col := IF(@fb_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_message` ADD COLUMN `feedback` TINYINT NULL COMMENT ''用户反馈：1 有用 / -1 没用'' AFTER `rag_sources_json`',
    'SELECT 1');
PREPARE stmt FROM @add_fb_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @fb_at_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_message'
      AND COLUMN_NAME = 'feedback_at'
);
SET @add_fb_at_col := IF(@fb_at_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_message` ADD COLUMN `feedback_at` DATETIME NULL COMMENT ''反馈时间'' AFTER `feedback`',
    'SELECT 1');
PREPARE stmt FROM @add_fb_at_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

-- 2. RAG 未命中提问：有领域词但检索无结果（分数低于阈值）的用户提问，用于指导补充知识库
CREATE TABLE IF NOT EXISTS `aolo_agent`.`agent_rag_miss` (
    `id`         BIGINT       NOT NULL AUTO_INCREMENT,
    `query`      VARCHAR(500) NOT NULL COMMENT '用户原始提问（压缩空白后）',
    `terms`      VARCHAR(255) NOT NULL COMMENT '抽取到的领域词（英文逗号分隔）',
    `created_at` DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (`id`),
    KEY `idx_agent_rag_miss_created` (`created_at`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='智能客服 RAG 未命中提问';

-- 3. 知识库文档来源与在线编辑
SET @source_type_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_kb_document'
      AND COLUMN_NAME = 'source_type'
);
SET @add_source_type_col := IF(@source_type_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_kb_document` ADD COLUMN `source_type` VARCHAR(16) NOT NULL DEFAULT ''BUILTIN'' COMMENT ''来源：BUILTIN 内置 Markdown / CUSTOM 平台端新增'' AFTER `category`',
    'SELECT 1');
PREPARE stmt FROM @add_source_type_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @manual_edited_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_kb_document'
      AND COLUMN_NAME = 'manual_edited'
);
SET @add_manual_edited_col := IF(@manual_edited_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_kb_document` ADD COLUMN `manual_edited` TINYINT(1) NOT NULL DEFAULT 0 COMMENT ''内置文档是否被平台端人工编辑覆盖'' AFTER `source_type`',
    'SELECT 1');
PREPARE stmt FROM @add_manual_edited_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @raw_content_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_kb_document'
      AND COLUMN_NAME = 'raw_content'
);
SET @add_raw_content_col := IF(@raw_content_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_kb_document` ADD COLUMN `raw_content` MEDIUMTEXT NULL COMMENT ''当前 Markdown 原文（含 # 标题行），用于平台端编辑回显'' AFTER `content_hash`',
    'SELECT 1');
PREPARE stmt FROM @add_raw_content_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
