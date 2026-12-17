-- Phase 3.6（T-1216-16）：数据层收口 —— 账户/商品/交易三域独立逻辑 schema + BFF 只读视图层 + 订单/售后店铺名称快照
-- 幂等：可重复执行（CREATE DATABASE/TABLE IF NOT EXISTS + INSERT IGNORE 仅迁移一次 + CREATE OR REPLACE VIEW）。
-- 源：遗留 `aolo` 库（保留只读窗口，不删除旧表，迁移后不再有服务写入）；
-- 目标：`aolo_account`（13 表）/ `aolo_product`（4 表）/ `aolo_trade`（28 表，含 notify_outbox；notification 已归 aolo_notify）；
--       `aolo_bff`（12 个只读视图，供 admin-bff 看板/导出只读聚合使用）。
-- 所有权：account-service → aolo_account；product-service → aolo_product；trade-service → aolo_trade；
--         admin-bff → aolo_bff（只读视图）；notify-service → aolo_notify。跨域访问一律走内部 API 或 BFF 只读视图。

CREATE DATABASE IF NOT EXISTS `aolo_account`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS `aolo_product`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS `aolo_trade`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;
CREATE DATABASE IF NOT EXISTS `aolo_bff`
  DEFAULT CHARACTER SET utf8mb4
  COLLATE utf8mb4_general_ci;

-- ============================================================
-- 1. 账户域 13 表（aolo_account）
-- ============================================================
CREATE TABLE IF NOT EXISTS `aolo_account`.`member` LIKE `aolo`.`member`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`member_address` LIKE `aolo`.`member_address`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`merchant` LIKE `aolo`.`merchant`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`merchant_apply` LIKE `aolo`.`merchant_apply`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`merchant_user` LIKE `aolo`.`merchant_user`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`merchant_penalty` LIKE `aolo`.`merchant_penalty`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`store` LIKE `aolo`.`store`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`platform_user` LIKE `aolo`.`platform_user`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`platform_role` LIKE `aolo`.`platform_role`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`platform_menu` LIKE `aolo`.`platform_menu`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`platform_role_menu` LIKE `aolo`.`platform_role_menu`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`platform_audit_log` LIKE `aolo`.`platform_audit_log`;
CREATE TABLE IF NOT EXISTS `aolo_account`.`audit_history` LIKE `aolo`.`audit_history`;

INSERT IGNORE INTO `aolo_account`.`member` SELECT * FROM `aolo`.`member`;
INSERT IGNORE INTO `aolo_account`.`member_address` SELECT * FROM `aolo`.`member_address`;
INSERT IGNORE INTO `aolo_account`.`merchant` SELECT * FROM `aolo`.`merchant`;
INSERT IGNORE INTO `aolo_account`.`merchant_apply` SELECT * FROM `aolo`.`merchant_apply`;
INSERT IGNORE INTO `aolo_account`.`merchant_user` SELECT * FROM `aolo`.`merchant_user`;
INSERT IGNORE INTO `aolo_account`.`merchant_penalty` SELECT * FROM `aolo`.`merchant_penalty`;
INSERT IGNORE INTO `aolo_account`.`store` SELECT * FROM `aolo`.`store`;
INSERT IGNORE INTO `aolo_account`.`platform_user` SELECT * FROM `aolo`.`platform_user`;
INSERT IGNORE INTO `aolo_account`.`platform_role` SELECT * FROM `aolo`.`platform_role`;
INSERT IGNORE INTO `aolo_account`.`platform_menu` SELECT * FROM `aolo`.`platform_menu`;
INSERT IGNORE INTO `aolo_account`.`platform_role_menu` SELECT * FROM `aolo`.`platform_role_menu`;
INSERT IGNORE INTO `aolo_account`.`platform_audit_log` SELECT * FROM `aolo`.`platform_audit_log`;
INSERT IGNORE INTO `aolo_account`.`audit_history` SELECT * FROM `aolo`.`audit_history`;

-- ============================================================
-- 2. 商品域 4 表（aolo_product）
-- ============================================================
CREATE TABLE IF NOT EXISTS `aolo_product`.`category` LIKE `aolo`.`category`;
CREATE TABLE IF NOT EXISTS `aolo_product`.`product` LIKE `aolo`.`product`;
CREATE TABLE IF NOT EXISTS `aolo_product`.`product_sku` LIKE `aolo`.`product_sku`;
CREATE TABLE IF NOT EXISTS `aolo_product`.`product_image` LIKE `aolo`.`product_image`;

INSERT IGNORE INTO `aolo_product`.`category` SELECT * FROM `aolo`.`category`;
INSERT IGNORE INTO `aolo_product`.`product` SELECT * FROM `aolo`.`product`;
INSERT IGNORE INTO `aolo_product`.`product_sku` SELECT * FROM `aolo`.`product_sku`;
INSERT IGNORE INTO `aolo_product`.`product_image` SELECT * FROM `aolo`.`product_image`;

-- ============================================================
-- 3. 交易/资金/营销域 28 表（aolo_trade，含 notify_outbox）
-- ============================================================
CREATE TABLE IF NOT EXISTS `aolo_trade`.`order_main` LIKE `aolo`.`order_main`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`order_sub` LIKE `aolo`.`order_sub`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`order_item` LIKE `aolo`.`order_item`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`payment` LIKE `aolo`.`payment`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`payment_notify_log` LIKE `aolo`.`payment_notify_log`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`stock_reservation` LIKE `aolo`.`stock_reservation`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`refund_record` LIKE `aolo`.`refund_record`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`after_sale` LIKE `aolo`.`after_sale`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`after_sale_item` LIKE `aolo`.`after_sale_item`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`after_sale_log` LIKE `aolo`.`after_sale_log`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`after_sale_sla_config` LIKE `aolo`.`after_sale_sla_config`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`cart_item` LIKE `aolo`.`cart_item`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`coupon` LIKE `aolo`.`coupon`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`member_coupon` LIKE `aolo`.`member_coupon`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`banner` LIKE `aolo`.`banner`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`seckill_activity` LIKE `aolo`.`seckill_activity`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`seckill_item` LIKE `aolo`.`seckill_item`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`seckill_record` LIKE `aolo`.`seckill_record`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`product_favorite` LIKE `aolo`.`product_favorite`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`product_review` LIKE `aolo`.`product_review`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`commission_rule` LIKE `aolo`.`commission_rule`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`commission_record` LIKE `aolo`.`commission_record`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`merchant_account` LIKE `aolo`.`merchant_account`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`merchant_wallet_log` LIKE `aolo`.`merchant_wallet_log`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`settlement_bill` LIKE `aolo`.`settlement_bill`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`settlement_item` LIKE `aolo`.`settlement_item`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`withdrawal_apply` LIKE `aolo`.`withdrawal_apply`;
CREATE TABLE IF NOT EXISTS `aolo_trade`.`notify_outbox` LIKE `aolo`.`notify_outbox`;

-- order_sub / after_sale 目标表后续会新增 store_name 快照列，迁移使用显式列清单，保证重复执行兼容
INSERT IGNORE INTO `aolo_trade`.`order_sub`
  (`id`, `sub_order_no`, `main_order_id`, `store_id`, `merchant_id`, `total_amount`, `shipping_fee`, `pay_amount`,
   `status`, `logistics_company`, `logistics_no`, `ship_time`, `receive_time`, `cancel_reason`, `create_time`, `update_time`)
SELECT `id`, `sub_order_no`, `main_order_id`, `store_id`, `merchant_id`, `total_amount`, `shipping_fee`, `pay_amount`,
       `status`, `logistics_company`, `logistics_no`, `ship_time`, `receive_time`, `cancel_reason`, `create_time`, `update_time`
FROM `aolo`.`order_sub`;

INSERT IGNORE INTO `aolo_trade`.`after_sale`
  (`id`, `after_sale_no`, `main_order_id`, `sub_order_id`, `order_no`, `sub_order_no`, `member_id`, `merchant_id`,
   `store_id`, `type`, `status`, `reason`, `description`, `images`, `refund_amount`, `return_logistics_company`,
   `return_logistics_no`, `return_time`, `merchant_remark`, `merchant_audit_time`, `receive_time`, `platform_remark`,
   `platform_audit_time`, `complete_time`, `cancel_time`, `create_time`, `update_time`)
SELECT `id`, `after_sale_no`, `main_order_id`, `sub_order_id`, `order_no`, `sub_order_no`, `member_id`, `merchant_id`,
       `store_id`, `type`, `status`, `reason`, `description`, `images`, `refund_amount`, `return_logistics_company`,
       `return_logistics_no`, `return_time`, `merchant_remark`, `merchant_audit_time`, `receive_time`, `platform_remark`,
       `platform_audit_time`, `complete_time`, `cancel_time`, `create_time`, `update_time`
FROM `aolo`.`after_sale`;

INSERT IGNORE INTO `aolo_trade`.`order_main` SELECT * FROM `aolo`.`order_main`;
INSERT IGNORE INTO `aolo_trade`.`order_item` SELECT * FROM `aolo`.`order_item`;
INSERT IGNORE INTO `aolo_trade`.`payment` SELECT * FROM `aolo`.`payment`;
INSERT IGNORE INTO `aolo_trade`.`payment_notify_log` SELECT * FROM `aolo`.`payment_notify_log`;
INSERT IGNORE INTO `aolo_trade`.`stock_reservation` SELECT * FROM `aolo`.`stock_reservation`;
INSERT IGNORE INTO `aolo_trade`.`refund_record` SELECT * FROM `aolo`.`refund_record`;
INSERT IGNORE INTO `aolo_trade`.`after_sale_item` SELECT * FROM `aolo`.`after_sale_item`;
INSERT IGNORE INTO `aolo_trade`.`after_sale_log` SELECT * FROM `aolo`.`after_sale_log`;
INSERT IGNORE INTO `aolo_trade`.`after_sale_sla_config` SELECT * FROM `aolo`.`after_sale_sla_config`;
INSERT IGNORE INTO `aolo_trade`.`cart_item` SELECT * FROM `aolo`.`cart_item`;
INSERT IGNORE INTO `aolo_trade`.`coupon` SELECT * FROM `aolo`.`coupon`;
INSERT IGNORE INTO `aolo_trade`.`member_coupon` SELECT * FROM `aolo`.`member_coupon`;
INSERT IGNORE INTO `aolo_trade`.`banner` SELECT * FROM `aolo`.`banner`;
INSERT IGNORE INTO `aolo_trade`.`seckill_activity` SELECT * FROM `aolo`.`seckill_activity`;
INSERT IGNORE INTO `aolo_trade`.`seckill_item` SELECT * FROM `aolo`.`seckill_item`;
INSERT IGNORE INTO `aolo_trade`.`seckill_record` SELECT * FROM `aolo`.`seckill_record`;
INSERT IGNORE INTO `aolo_trade`.`product_favorite` SELECT * FROM `aolo`.`product_favorite`;
INSERT IGNORE INTO `aolo_trade`.`product_review` SELECT * FROM `aolo`.`product_review`;
INSERT IGNORE INTO `aolo_trade`.`commission_rule` SELECT * FROM `aolo`.`commission_rule`;
INSERT IGNORE INTO `aolo_trade`.`commission_record` SELECT * FROM `aolo`.`commission_record`;
INSERT IGNORE INTO `aolo_trade`.`merchant_account` SELECT * FROM `aolo`.`merchant_account`;
INSERT IGNORE INTO `aolo_trade`.`merchant_wallet_log` SELECT * FROM `aolo`.`merchant_wallet_log`;
INSERT IGNORE INTO `aolo_trade`.`settlement_bill` SELECT * FROM `aolo`.`settlement_bill`;
INSERT IGNORE INTO `aolo_trade`.`settlement_item` SELECT * FROM `aolo`.`settlement_item`;
INSERT IGNORE INTO `aolo_trade`.`withdrawal_apply` SELECT * FROM `aolo`.`withdrawal_apply`;
INSERT IGNORE INTO `aolo_trade`.`notify_outbox` SELECT * FROM `aolo`.`notify_outbox`;

-- ============================================================
-- 4. 订单/售后店铺名称快照列（下单/售后申请时固化，改名不影响历史单据）
-- ============================================================
SET @exists_order_sub := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'aolo_trade' AND TABLE_NAME = 'order_sub' AND COLUMN_NAME = 'store_name');
SET @ddl_order_sub := IF(@exists_order_sub = 0,
  'ALTER TABLE `aolo_trade`.`order_sub` ADD COLUMN `store_name` VARCHAR(128) NULL COMMENT ''店铺名称快照（下单时固化）'' AFTER `store_id`',
  'SELECT 1');
PREPARE stmt_order_sub FROM @ddl_order_sub;
EXECUTE stmt_order_sub;
DEALLOCATE PREPARE stmt_order_sub;

SET @exists_after_sale := (SELECT COUNT(*) FROM information_schema.COLUMNS
  WHERE TABLE_SCHEMA = 'aolo_trade' AND TABLE_NAME = 'after_sale' AND COLUMN_NAME = 'store_name');
SET @ddl_after_sale := IF(@exists_after_sale = 0,
  'ALTER TABLE `aolo_trade`.`after_sale` ADD COLUMN `store_name` VARCHAR(128) NULL COMMENT ''店铺名称快照（申请时固化）'' AFTER `store_id`',
  'SELECT 1');
PREPARE stmt_after_sale FROM @ddl_after_sale;
EXECUTE stmt_after_sale;
DEALLOCATE PREPARE stmt_after_sale;

-- 显式回写 update_time = update_time：抑制 ON UPDATE CURRENT_TIMESTAMP 自动刷新，保持历史时间语义不变
UPDATE `aolo_trade`.`order_sub` os
JOIN `aolo_account`.`store` s ON s.id = os.store_id
SET os.store_name = s.store_name,
    os.update_time = os.update_time
WHERE (os.store_name IS NULL OR os.store_name = '') AND s.store_name IS NOT NULL;

UPDATE `aolo_trade`.`after_sale` a
JOIN `aolo_account`.`store` s ON s.id = a.store_id
SET a.store_name = s.store_name,
    a.update_time = a.update_time
WHERE (a.store_name IS NULL OR a.store_name = '') AND s.store_name IS NOT NULL;

-- ============================================================
-- 5. BFF 只读视图层（aolo_bff）：admin-bff 看板/导出只读聚合统一经视图读取，不直连各域 schema
-- ============================================================
CREATE OR REPLACE VIEW `aolo_bff`.`merchant` AS SELECT * FROM `aolo_account`.`merchant`;
CREATE OR REPLACE VIEW `aolo_bff`.`merchant_apply` AS SELECT * FROM `aolo_account`.`merchant_apply`;
CREATE OR REPLACE VIEW `aolo_bff`.`product` AS SELECT * FROM `aolo_product`.`product`;
CREATE OR REPLACE VIEW `aolo_bff`.`product_sku` AS SELECT * FROM `aolo_product`.`product_sku`;
CREATE OR REPLACE VIEW `aolo_bff`.`category` AS SELECT * FROM `aolo_product`.`category`;
CREATE OR REPLACE VIEW `aolo_bff`.`order_main` AS SELECT * FROM `aolo_trade`.`order_main`;
CREATE OR REPLACE VIEW `aolo_bff`.`order_sub` AS SELECT * FROM `aolo_trade`.`order_sub`;
CREATE OR REPLACE VIEW `aolo_bff`.`order_item` AS SELECT * FROM `aolo_trade`.`order_item`;
CREATE OR REPLACE VIEW `aolo_bff`.`after_sale` AS SELECT * FROM `aolo_trade`.`after_sale`;
CREATE OR REPLACE VIEW `aolo_bff`.`commission_record` AS SELECT * FROM `aolo_trade`.`commission_record`;
CREATE OR REPLACE VIEW `aolo_bff`.`settlement_bill` AS SELECT * FROM `aolo_trade`.`settlement_bill`;
CREATE OR REPLACE VIEW `aolo_bff`.`settlement_item` AS SELECT * FROM `aolo_trade`.`settlement_item`;
