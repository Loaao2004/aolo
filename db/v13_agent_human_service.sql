-- 智能客服人工坐席：会话增加人工接待状态字段（HUMAN_SERVING），消息支持人工客服角色与坐席信息
-- 幂等：可重复执行。
SET NAMES utf8mb4;

SET @human_agent_id_col := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_conversation'
      AND COLUMN_NAME = 'human_agent_id'
);
SET @add_human_agent_id := IF(@human_agent_id_col = 0,
    'ALTER TABLE `aolo_agent`.`agent_conversation` ADD COLUMN `human_agent_id` BIGINT NULL COMMENT ''接待中的人工坐席用户 ID'' AFTER `handoff_requested_at`',
    'SELECT 1');
PREPARE stmt FROM @add_human_agent_id;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @human_agent_name_col := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_conversation'
      AND COLUMN_NAME = 'human_agent_name'
);
SET @add_human_agent_name := IF(@human_agent_name_col = 0,
    'ALTER TABLE `aolo_agent`.`agent_conversation` ADD COLUMN `human_agent_name` VARCHAR(64) NULL COMMENT ''接待中的人工坐席展示名'' AFTER `human_agent_id`',
    'SELECT 1');
PREPARE stmt FROM @add_human_agent_name;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @human_started_col := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_conversation'
      AND COLUMN_NAME = 'human_started_at'
);
SET @add_human_started := IF(@human_started_col = 0,
    'ALTER TABLE `aolo_agent`.`agent_conversation` ADD COLUMN `human_started_at` DATETIME NULL COMMENT ''人工接待开始时间'' AFTER `human_agent_name`',
    'SELECT 1');
PREPARE stmt FROM @add_human_started;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @human_ended_col := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_conversation'
      AND COLUMN_NAME = 'human_ended_at'
);
SET @add_human_ended := IF(@human_ended_col = 0,
    'ALTER TABLE `aolo_agent`.`agent_conversation` ADD COLUMN `human_ended_at` DATETIME NULL COMMENT ''人工接待结束时间'' AFTER `human_started_at`',
    'SELECT 1');
PREPARE stmt FROM @add_human_ended;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @operator_id_col := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_message'
      AND COLUMN_NAME = 'operator_id'
);
SET @add_operator_id := IF(@operator_id_col = 0,
    'ALTER TABLE `aolo_agent`.`agent_message` ADD COLUMN `operator_id` BIGINT NULL COMMENT ''人工客服消息：坐席用户 ID'' AFTER `feedback_reason`',
    'SELECT 1');
PREPARE stmt FROM @add_operator_id;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;

SET @operator_name_col := (
    SELECT COUNT(*)
    FROM information_schema.COLUMNS
    WHERE TABLE_SCHEMA = 'aolo_agent'
      AND TABLE_NAME = 'agent_message'
      AND COLUMN_NAME = 'operator_name'
);
SET @add_operator_name := IF(@operator_name_col = 0,
    'ALTER TABLE `aolo_agent`.`agent_message` ADD COLUMN `operator_name` VARCHAR(64) NULL COMMENT ''人工客服消息：坐席展示名'' AFTER `operator_id`',
    'SELECT 1');
PREPARE stmt FROM @add_operator_name;
EXECUTE stmt;
DEALLOCATE PREPARE stmt;
