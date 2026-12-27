-- 智能客服长对话摘要：会话增加滚动摘要字段，超出上下文预算时把更早消息压缩为摘要并注入上下文
-- 幂等：可重复执行。
SET NAMES utf8mb4;

SET @summary_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_conversation'
      AND COLUMN_NAME = 'summary'
);
SET @add_summary_col := IF(@summary_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_conversation` ADD COLUMN `summary` TEXT NULL COMMENT ''更早对话的压缩摘要（超出上下文预算时由模型生成）'' AFTER `handoff_requested_at`',
    'SELECT 1');
PREPARE stmt FROM @add_summary_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @summary_until_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_conversation'
      AND COLUMN_NAME = 'summary_until_message_id'
);
SET @add_summary_until_col := IF(@summary_until_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_conversation` ADD COLUMN `summary_until_message_id` BIGINT NOT NULL DEFAULT 0 COMMENT ''摘要已覆盖到的最大消息 ID'' AFTER `summary`',
    'SELECT 1');
PREPARE stmt FROM @add_summary_until_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @summary_at_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_conversation'
      AND COLUMN_NAME = 'summary_updated_at'
);
SET @add_summary_at_col := IF(@summary_at_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_conversation` ADD COLUMN `summary_updated_at` DATETIME NULL COMMENT ''摘要更新时间'' AFTER `summary_until_message_id`',
    'SELECT 1');
PREPARE stmt FROM @add_summary_at_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
