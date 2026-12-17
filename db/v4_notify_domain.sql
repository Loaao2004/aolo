-- Phase 3.2（T-1216-12）：通知域完全归属 notify —— 独立 schema `aolo_notify` + 通知事件 Outbox
-- 幂等：可重复执行；存量 aolo.notification 仅迁移一次（保留旧表只读窗口，不删除旧表）。

CREATE DATABASE IF NOT EXISTS `aolo_notify`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

CREATE TABLE IF NOT EXISTS `aolo_notify`.`notification` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `receiver_type` VARCHAR(16) NOT NULL COMMENT 'MEMBER / MERCHANT / PLATFORM',
  `receiver_id` BIGINT NOT NULL,
  `type` VARCHAR(40) NOT NULL,
  `title` VARCHAR(100) NOT NULL,
  `content` VARCHAR(500) DEFAULT NULL,
  `biz_type` VARCHAR(32) DEFAULT NULL,
  `biz_no` VARCHAR(64) DEFAULT NULL,
  `read_flag` TINYINT(1) NOT NULL DEFAULT '0',
  `dedupe_key` VARCHAR(120) DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_dedupe` (`dedupe_key`),
  KEY `idx_receiver_read` (`receiver_type`, `receiver_id`, `read_flag`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='站内通知（通知域 aolo_notify）';

-- 存量通知迁移（当前数据库的 notification → aolo_notify.notification）；INSERT IGNORE 幂等
INSERT IGNORE INTO `aolo_notify`.`notification`
  (`id`, `receiver_type`, `receiver_id`, `type`, `title`, `content`, `biz_type`, `biz_no`, `read_flag`, `dedupe_key`, `create_time`)
SELECT `id`, `receiver_type`, `receiver_id`, `type`, `title`, `content`, `biz_type`, `biz_no`, `read_flag`, `dedupe_key`, `create_time`
FROM `notification`;

-- 交易域通知事件发件箱（Outbox）：与业务表同库同事务写入，由投递器中继到 Redis Stream
CREATE TABLE IF NOT EXISTS `notify_outbox` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `event_id` VARCHAR(64) NOT NULL COMMENT '事件唯一 ID',
  `event_type` VARCHAR(64) NOT NULL COMMENT '事件类型，如 NOTIFICATION_REQUESTED',
  `dedupe_key` VARCHAR(120) DEFAULT NULL COMMENT '去重键（与通知 dedupe_key 同口径；唯一）',
  `payload` TEXT NOT NULL COMMENT '事件载荷 JSON',
  `status` VARCHAR(16) NOT NULL DEFAULT 'NEW' COMMENT 'NEW / SENT / FAILED',
  `retry_count` INT NOT NULL DEFAULT '0',
  `next_retry_at` DATETIME DEFAULT NULL,
  `last_error` VARCHAR(500) DEFAULT NULL,
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `updated_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  `sent_at` DATETIME DEFAULT NULL,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_event_id` (`event_id`),
  UNIQUE KEY `uk_outbox_dedupe` (`dedupe_key`),
  KEY `idx_status_next` (`status`, `next_retry_at`, `id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='通知事件 Outbox（交易域，Phase 3.2）';

-- 迁移前已落库通知的 dedupe_key 预登记为已发送 Outbox（避免迁移后定时任务补发历史去重键事件）
INSERT IGNORE INTO `notify_outbox`
  (`event_id`, `event_type`, `dedupe_key`, `payload`, `status`, `created_at`, `updated_at`, `sent_at`)
SELECT CONCAT('migrated-', `id`), 'MIGRATED', `dedupe_key`, '{}', 'SENT', NOW(), NOW(), NOW()
FROM `notification`
WHERE `dedupe_key` IS NOT NULL;
