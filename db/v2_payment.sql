-- ------------------------------------------------------------
-- V2.0-A 支付：支付记录扩展 + 回调日志
-- ------------------------------------------------------------

ALTER TABLE `payment`
    ADD COLUMN `external_trade_no` varchar(64) DEFAULT NULL COMMENT '渠道交易号' AFTER `channel`,
    ADD COLUMN `notify_time` datetime DEFAULT NULL COMMENT '渠道异步通知时间' AFTER `callback_time`,
    ADD KEY `idx_external_trade_no` (`external_trade_no`);

CREATE TABLE IF NOT EXISTS `payment_notify_log`
(
    `id`                bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `channel`           varchar(32) NOT NULL COMMENT '支付渠道',
    `payment_no`        varchar(40)  DEFAULT NULL COMMENT '支付单号',
    `external_trade_no` varchar(64)  DEFAULT NULL COMMENT '渠道交易号',
    `notify_status`     varchar(32) NOT NULL COMMENT 'RECEIVED / PROCESSED / IGNORED / FAILED',
    `raw_body`          text         DEFAULT NULL COMMENT '原始通知参数',
    `error_msg`         varchar(500) DEFAULT NULL COMMENT '失败原因',
    `create_time`       datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_payment_no` (`payment_no`),
    KEY `idx_external_trade_no` (`external_trade_no`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='支付回调日志';
