-- 智能客服点踩反馈闭环：回答消息增加点踩原因（答非所问 / 信息不准 / 没查到 / 其他）
-- 幂等：可重复执行。
SET NAMES utf8mb4;

SET @reason_col_exists := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_message'
      AND COLUMN_NAME = 'feedback_reason'
);
SET @add_reason_col := IF(@reason_col_exists = 0,
    'ALTER TABLE `aolo_agent`.`agent_message` ADD COLUMN `feedback_reason` VARCHAR(32) NULL COMMENT ''点踩原因：WRONG_INTENT 答非所问 / INACCURATE 信息不准 / NOT_FOUND 没查到 / OTHER 其他'' AFTER `feedback_at`',
    'SELECT 1');
PREPARE stmt FROM @add_reason_col;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
