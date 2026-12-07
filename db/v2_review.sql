-- ------------------------------------------------------------
-- V2.1-B 评价 / 收藏
-- ------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `product_review`
(
    `id`              bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `order_item_id`   bigint        NOT NULL COMMENT '订单项ID',
    `main_order_id`   bigint        NOT NULL COMMENT '主订单ID',
    `sub_order_id`    bigint        NOT NULL COMMENT '子订单ID',
    `product_id`      bigint        NOT NULL COMMENT '商品ID',
    `sku_id`          bigint        NOT NULL COMMENT 'SKU ID',
    `member_id`       bigint        NOT NULL COMMENT '买家ID',
    `merchant_id`     bigint        NOT NULL COMMENT '商家ID',
    `store_id`        bigint        NOT NULL COMMENT '店铺ID',
    `product_name`    varchar(200)  NOT NULL COMMENT '商品名称快照',
    `product_image`   varchar(500)  DEFAULT NULL COMMENT '商品图快照',
    `sku_spec`        varchar(255)  DEFAULT NULL COMMENT '规格快照',
    `rating`          tinyint       NOT NULL COMMENT '评分 1-5',
    `content`         varchar(1000) DEFAULT NULL COMMENT '评价内容',
    `images`          text          DEFAULT NULL COMMENT '评价图片 JSON 数组',
    `anonymous`       tinyint       NOT NULL DEFAULT 0 COMMENT '是否匿名',
    `status`          varchar(32)   NOT NULL DEFAULT 'PUBLISHED' COMMENT 'PUBLISHED / HIDDEN',
    `merchant_reply`  varchar(1000) DEFAULT NULL COMMENT '商家回复',
    `reply_time`      datetime      DEFAULT NULL COMMENT '回复时间',
    `create_time`     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`     datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_item` (`order_item_id`),
    KEY `idx_product_status` (`product_id`, `status`, `create_time`),
    KEY `idx_member` (`member_id`),
    KEY `idx_merchant` (`merchant_id`, `status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品评价';

CREATE TABLE IF NOT EXISTS `product_favorite`
(
    `id`          bigint   NOT NULL AUTO_INCREMENT COMMENT '主键',
    `member_id`   bigint   NOT NULL COMMENT '买家ID',
    `product_id`  bigint   NOT NULL COMMENT '商品ID',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '收藏时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_member_product` (`member_id`, `product_id`),
    KEY `idx_product` (`product_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品收藏';
