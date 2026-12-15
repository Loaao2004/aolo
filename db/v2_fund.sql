-- T-1215 资金闭环：商家账户 / 流水 / 结算单 / 提现 / 通知 + 佣金结算扩展 + 菜单权限

CREATE TABLE IF NOT EXISTS `merchant_account` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `merchant_id` BIGINT NOT NULL,
  `available_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `frozen_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `total_income` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `total_withdrawn` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `version` INT NOT NULL DEFAULT '0',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_merchant` (`merchant_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商家资金账户';

CREATE TABLE IF NOT EXISTS `merchant_wallet_log` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `merchant_id` BIGINT NOT NULL,
  `type` VARCHAR(32) NOT NULL COMMENT 'SETTLEMENT_IN / WITHDRAW_APPLY / WITHDRAW_REJECT / WITHDRAW_PAID / REFUND_ADJUST',
  `amount` DECIMAL(12,2) NOT NULL COMMENT '带符号：入账为正，出账为负',
  `balance_after` DECIMAL(12,2) NOT NULL COMMENT '变动后可提现余额',
  `ref_no` VARCHAR(64) DEFAULT NULL COMMENT '关联单号',
  `remark` VARCHAR(200) DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  KEY `idx_merchant_time` (`merchant_id`, `create_time`),
  KEY `idx_ref_no` (`ref_no`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商家资金流水';

CREATE TABLE IF NOT EXISTS `settlement_bill` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `bill_no` VARCHAR(40) NOT NULL,
  `merchant_id` BIGINT NOT NULL,
  `period_start` DATE NOT NULL,
  `period_end` DATE NOT NULL,
  `order_count` INT NOT NULL DEFAULT '0',
  `order_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `commission_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `settlement_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `adjustment_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `payable_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING_AUDIT' COMMENT 'PENDING_AUDIT / APPROVED / REJECTED / PAID',
  `audit_remark` VARCHAR(200) DEFAULT NULL,
  `audit_time` DATETIME DEFAULT NULL,
  `paid_time` DATETIME DEFAULT NULL,
  `pay_voucher` VARCHAR(100) DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_bill_no` (`bill_no`),
  UNIQUE KEY `uk_merchant_period` (`merchant_id`, `period_start`, `period_end`),
  KEY `idx_status_time` (`status`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商家结算单';

CREATE TABLE IF NOT EXISTS `settlement_item` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `bill_id` BIGINT NOT NULL,
  `commission_record_id` BIGINT NOT NULL,
  `order_sub_id` BIGINT NOT NULL,
  `order_sub_no` VARCHAR(40) DEFAULT NULL,
  `order_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `commission_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `settlement_amount` DECIMAL(12,2) NOT NULL DEFAULT '0.00',
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_commission_record` (`commission_record_id`),
  KEY `idx_bill` (`bill_id`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='结算单明细';

CREATE TABLE IF NOT EXISTS `withdrawal_apply` (
  `id` BIGINT NOT NULL AUTO_INCREMENT,
  `apply_no` VARCHAR(40) NOT NULL,
  `merchant_id` BIGINT NOT NULL,
  `amount` DECIMAL(12,2) NOT NULL,
  `account_name` VARCHAR(64) NOT NULL,
  `account_no` VARCHAR(64) NOT NULL,
  `bank_name` VARCHAR(64) NOT NULL,
  `status` VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / PAID / REJECTED',
  `reject_reason` VARCHAR(200) DEFAULT NULL,
  `audit_time` DATETIME DEFAULT NULL,
  `paid_time` DATETIME DEFAULT NULL,
  `pay_voucher` VARCHAR(100) DEFAULT NULL,
  `create_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `update_time` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (`id`),
  UNIQUE KEY `uk_apply_no` (`apply_no`),
  KEY `idx_merchant_status` (`merchant_id`, `status`),
  KEY `idx_status_time` (`status`, `create_time`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='商家提现申请';

CREATE TABLE IF NOT EXISTS `notification` (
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
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_general_ci COMMENT='站内通知';

ALTER TABLE `commission_record`
  ADD COLUMN `settlement_id` BIGINT NULL COMMENT '所属结算单ID' AFTER `merchant_id`,
  ADD KEY `idx_settlement_id` (`settlement_id`);

-- 平台菜单与按钮权限（幂等）
INSERT IGNORE INTO `platform_menu` (`parent_id`, `menu_key`, `name`, `path`, `permission`, `type`, `icon`, `sort_order`, `status`) VALUES
 (0, 'settlements', '结算管理', '/settlements', 'platform:settlement:view', 'MENU', 'wallet', 95, 'ENABLED'),
 (0, 'withdrawals', '提现审核', '/withdrawals', 'platform:withdrawal:view', 'MENU', 'bank', 98, 'ENABLED'),
 (0, 'settlement-audit', '结算审核打款', NULL, 'platform:settlement:audit', 'BUTTON', NULL, 96, 'ENABLED'),
 (0, 'withdrawal-audit', '提现审核打款', NULL, 'platform:withdrawal:audit', 'BUTTON', NULL, 99, 'ENABLED');

-- 预置角色授权：SUPER_ADMIN / PLATFORM_ADMIN 全部；PLATFORM_AUDITOR 仅查看
INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id FROM `platform_role` r JOIN `platform_menu` m
  ON m.menu_key IN ('settlements', 'withdrawals', 'settlement-audit', 'withdrawal-audit')
WHERE r.role_key IN ('SUPER_ADMIN', 'PLATFORM_ADMIN');

INSERT IGNORE INTO `platform_role_menu` (`role_id`, `menu_id`)
SELECT r.id, m.id FROM `platform_role` r JOIN `platform_menu` m
  ON m.menu_key IN ('settlements', 'withdrawals')
WHERE r.role_key = 'PLATFORM_AUDITOR';
