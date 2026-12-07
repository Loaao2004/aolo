-- ------------------------------------------------------------
-- V2.0-B 售后：售后单、售后明细、操作日志、退款记录
-- ------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `after_sale`
(
    `id`                       bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `after_sale_no`            varchar(40)    NOT NULL COMMENT '售后单号',
    `main_order_id`            bigint         NOT NULL COMMENT '主订单ID',
    `sub_order_id`             bigint         NOT NULL COMMENT '子订单ID',
    `order_no`                 varchar(40)    NOT NULL COMMENT '主订单号快照',
    `sub_order_no`             varchar(40)    NOT NULL COMMENT '子订单号快照',
    `member_id`                bigint         NOT NULL COMMENT '买家ID',
    `merchant_id`              bigint         NOT NULL COMMENT '商家ID',
    `store_id`                 bigint         NOT NULL COMMENT '店铺ID',
    `type`                     varchar(32)    NOT NULL COMMENT 'REFUND_ONLY / RETURN_REFUND',
    `status`                   varchar(40)    NOT NULL COMMENT '售后状态',
    `reason`                   varchar(255)   NOT NULL COMMENT '售后原因',
    `description`              varchar(1000)  DEFAULT NULL COMMENT '问题描述',
    `images`                   text           DEFAULT NULL COMMENT '凭证图片 JSON 数组',
    `refund_amount`            decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '申请退款金额',
    `return_logistics_company` varchar(64)    DEFAULT NULL COMMENT '退货物流公司',
    `return_logistics_no`      varchar(64)    DEFAULT NULL COMMENT '退货物流单号',
    `return_time`              datetime       DEFAULT NULL COMMENT '买家寄回时间',
    `merchant_remark`          varchar(500)   DEFAULT NULL COMMENT '商家处理备注',
    `merchant_audit_time`      datetime       DEFAULT NULL COMMENT '商家审核时间',
    `receive_time`             datetime       DEFAULT NULL COMMENT '商家确认收货时间',
    `platform_remark`          varchar(500)   DEFAULT NULL COMMENT '平台仲裁备注',
    `platform_audit_time`      datetime       DEFAULT NULL COMMENT '平台仲裁时间',
    `complete_time`            datetime       DEFAULT NULL COMMENT '售后完成时间',
    `cancel_time`              datetime       DEFAULT NULL COMMENT '取消时间',
    `create_time`              datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`              datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_after_sale_no` (`after_sale_no`),
    KEY `idx_sub_order` (`sub_order_id`),
    KEY `idx_member` (`member_id`),
    KEY `idx_merchant` (`merchant_id`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='售后单';

CREATE TABLE IF NOT EXISTS `after_sale_item`
(
    `id`              bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `after_sale_id`   bigint         NOT NULL COMMENT '售后单ID',
    `order_item_id`   bigint         NOT NULL COMMENT '订单项ID',
    `sku_id`          bigint         NOT NULL COMMENT 'SKU ID',
    `product_name`    varchar(200)   NOT NULL COMMENT '商品名称快照',
    `sku_spec`        varchar(255)   DEFAULT NULL COMMENT '规格快照',
    `product_image`   varchar(500)   DEFAULT NULL COMMENT '商品图快照',
    `price`           decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '单价快照',
    `quantity`        int            NOT NULL COMMENT '退货数量',
    `refund_amount`   decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '该项退款金额',
    `create_time`     datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_after_sale_item` (`after_sale_id`, `order_item_id`),
    KEY `idx_after_sale` (`after_sale_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='售后商品明细';

CREATE TABLE IF NOT EXISTS `after_sale_log`
(
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `after_sale_id` bigint       NOT NULL COMMENT '售后单ID',
    `operator_type` varchar(32)  NOT NULL COMMENT 'MEMBER / MERCHANT / PLATFORM / SYSTEM',
    `operator_id`   bigint       DEFAULT NULL COMMENT '操作人ID',
    `action`        varchar(64)  NOT NULL COMMENT '动作',
    `from_status`   varchar(40)  DEFAULT NULL COMMENT '变更前状态',
    `to_status`     varchar(40)  DEFAULT NULL COMMENT '变更后状态',
    `remark`        varchar(500) DEFAULT NULL COMMENT '备注',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_after_sale` (`after_sale_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='售后操作日志';

CREATE TABLE IF NOT EXISTS `refund_record`
(
    `id`                 bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `refund_no`          varchar(40)    NOT NULL COMMENT '退款单号',
    `after_sale_id`      bigint         NOT NULL COMMENT '售后单ID',
    `payment_no`         varchar(40)    DEFAULT NULL COMMENT '原支付单号',
    `channel`            varchar(32)    NOT NULL COMMENT '支付渠道',
    `amount`             decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '退款金额',
    `status`             varchar(32)    NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / SUCCESS / FAILED',
    `request_no`         varchar(64)    NOT NULL COMMENT '渠道退款请求号（幂等）',
    `external_refund_no` varchar(64)    DEFAULT NULL COMMENT '渠道退款单号',
    `reason`             varchar(255)   DEFAULT NULL COMMENT '退款原因',
    `error_msg`          varchar(500)   DEFAULT NULL COMMENT '失败原因',
    `refund_time`        datetime       DEFAULT NULL COMMENT '退款成功时间',
    `create_time`        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`        datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_refund_no` (`refund_no`),
    UNIQUE KEY `uk_request_no` (`request_no`),
    KEY `idx_after_sale` (`after_sale_id`),
    KEY `idx_payment` (`payment_no`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='退款记录';
