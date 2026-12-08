-- ------------------------------------------------------------
-- V2.1-D 秒杀 / 限时购
-- ------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `seckill_activity`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `name`        varchar(100) NOT NULL COMMENT '活动名称',
    `description` varchar(500)  DEFAULT NULL COMMENT '活动说明',
    `start_time`  datetime     NOT NULL COMMENT '开始时间',
    `end_time`    datetime     NOT NULL COMMENT '结束时间',
    `status`      varchar(32)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
    `create_by`   bigint        DEFAULT NULL COMMENT '创建人（平台用户ID）',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_status_time` (`status`, `start_time`, `end_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='秒杀活动';

CREATE TABLE IF NOT EXISTS `seckill_item`
(
    `id`               bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `activity_id`      bigint         NOT NULL COMMENT '活动ID',
    `product_id`       bigint         NOT NULL COMMENT '商品ID',
    `sku_id`           bigint         NOT NULL COMMENT 'SKU ID',
    `seckill_price`    decimal(10, 2) NOT NULL COMMENT '秒杀价',
    `seckill_stock`    int            NOT NULL DEFAULT 0 COMMENT '秒杀库存',
    `sold_count`       int            NOT NULL DEFAULT 0 COMMENT '已售数量',
    `per_member_limit` int            NOT NULL DEFAULT 1 COMMENT '每人限购数量',
    `sort_order`       int            NOT NULL DEFAULT 0 COMMENT '排序，越小越靠前',
    `status`           varchar(32)    NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
    `create_time`      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`      datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_activity_sku` (`activity_id`, `sku_id`),
    KEY `idx_activity_status_sort` (`activity_id`, `status`, `sort_order`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='秒杀商品';

CREATE TABLE IF NOT EXISTS `seckill_record`
(
    `id`           bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `activity_id`  bigint         NOT NULL COMMENT '活动ID',
    `item_id`      bigint         NOT NULL COMMENT '秒杀商品ID',
    `member_id`    bigint         NOT NULL COMMENT '买家ID',
    `order_no`     varchar(64)    NOT NULL COMMENT '主订单号',
    `request_id`   varchar(64)    NOT NULL COMMENT '幂等请求ID',
    `quantity`     int            NOT NULL COMMENT '购买数量',
    `unit_price`   decimal(10, 2) NOT NULL COMMENT '成交单价',
    `total_amount` decimal(10, 2) NOT NULL COMMENT '成交金额',
    `status`       varchar(32)    NOT NULL DEFAULT 'VALID' COMMENT 'VALID / CANCELLED',
    `create_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    UNIQUE KEY `uk_request_id` (`request_id`),
    KEY `idx_item_member` (`item_id`, `member_id`),
    KEY `idx_member_create` (`member_id`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='秒杀成交记录';
