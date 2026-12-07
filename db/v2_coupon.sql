-- ------------------------------------------------------------
-- V2.1 优惠券：优惠券定义、会员优惠券、订单折扣字段
-- ------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `coupon`
(
    `id`                bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `coupon_no`         varchar(40)    NOT NULL COMMENT '优惠券编号',
    `name`              varchar(100)   NOT NULL COMMENT '优惠券名称',
    `type`              varchar(32)    NOT NULL DEFAULT 'FULL_REDUCTION' COMMENT 'FULL_REDUCTION 满减券',
    `scope`             varchar(32)    NOT NULL DEFAULT 'PLATFORM' COMMENT 'PLATFORM 平台券 / STORE 店铺券',
    `store_id`          bigint                  DEFAULT NULL COMMENT '店铺券对应店铺ID',
    `threshold_amount`  decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '使用门槛金额',
    `discount_amount`   decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '优惠金额',
    `total_quantity`    int            NOT NULL DEFAULT 0 COMMENT '发放总量',
    `claimed_quantity`  int            NOT NULL DEFAULT 0 COMMENT '已领取数量',
    `per_member_limit`  int            NOT NULL DEFAULT 1 COMMENT '每人限领数量',
    `start_time`        datetime       NOT NULL COMMENT '生效时间',
    `end_time`          datetime       NOT NULL COMMENT '失效时间',
    `status`            varchar(32)    NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / ACTIVE / DISABLED',
    `description`       varchar(500)            DEFAULT NULL COMMENT '说明',
    `create_by`         bigint                  DEFAULT NULL COMMENT '创建人（平台用户ID）',
    `create_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_coupon_no` (`coupon_no`),
    KEY `idx_status_time` (`status`, `start_time`, `end_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='优惠券';

CREATE TABLE IF NOT EXISTS `member_coupon`
(
    `id`                bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `member_coupon_no`  varchar(40)    NOT NULL COMMENT '会员优惠券编号',
    `coupon_id`         bigint         NOT NULL COMMENT '优惠券ID',
    `member_id`         bigint         NOT NULL COMMENT '买家ID',
    `status`            varchar(32)    NOT NULL DEFAULT 'UNUSED' COMMENT 'UNUSED / USED / EXPIRED',
    `receive_time`      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '领取时间',
    `use_time`          datetime                DEFAULT NULL COMMENT '使用时间',
    `order_main_id`     bigint                  DEFAULT NULL COMMENT '使用订单ID',
    `discount_amount`   decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '实际抵扣金额',
    `create_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_member_coupon_no` (`member_coupon_no`),
    UNIQUE KEY `uk_coupon_member` (`coupon_id`, `member_id`),
    KEY `idx_member_status` (`member_id`, `status`),
    KEY `idx_order` (`order_main_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='会员优惠券';

ALTER TABLE `order_main`
    ADD COLUMN `member_coupon_id` bigint         DEFAULT NULL COMMENT '使用的会员优惠券ID' AFTER `pay_amount`,
    ADD COLUMN `discount_amount`  decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '优惠金额' AFTER `member_coupon_id`;
