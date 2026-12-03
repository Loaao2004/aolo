-- ============================================================
-- Aolo 多商户电商平台 V1 数据库表结构
-- MySQL 8.0+
--
-- 使用前先在 MySQL 中创建数据库：
--   CREATE DATABASE `aolo` DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
--   USE `aolo`;
--
-- 命名约定：
-- 1. 数据库名：aolo
-- 2. 表名不加大写项目前缀，保持语义清晰
-- 3. Java 包名：com.aolo
-- 4. 前端目录：aolo-web / aolo-merchant / aolo-platform
--
-- 说明：
-- 1. 不使用物理外键，关联完整性由应用层保证。
-- 2. 账号、订单、支付、佣金、库存预占不使用逻辑删除。
-- 3. 商品、商家、店铺、分类使用 deleted 逻辑删除。
-- 4. 店铺“一个商家一个店铺”由应用层保证，因为逻辑删除后仍需要保留历史店铺。
-- 5. 平台超级管理员种子账号在建项目时用 BCryptPasswordEncoder 生成密码后插入。
-- ============================================================

-- ------------------------------------------------------------
-- 1. 买家
-- ------------------------------------------------------------
CREATE TABLE `member`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`    varchar(64)  NOT NULL COMMENT '登录账号',
    `password`    varchar(100) NOT NULL COMMENT 'BCrypt 密码',
    `nickname`    varchar(64)  NOT NULL DEFAULT '' COMMENT '昵称',
    `avatar`      varchar(500) NOT NULL DEFAULT '' COMMENT '头像',
    `phone`       varchar(20)           DEFAULT NULL COMMENT '手机号',
    `status`      varchar(32)  NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / DISABLED / CANCELLED',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='买家';

-- ------------------------------------------------------------
-- 2. 买家收货地址
-- ------------------------------------------------------------
CREATE TABLE `member_address`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `member_id`   bigint       NOT NULL COMMENT '买家ID',
    `receiver`    varchar(64)  NOT NULL COMMENT '收货人',
    `phone`       varchar(20)  NOT NULL COMMENT '联系电话',
    `province`    varchar(64)  NOT NULL COMMENT '省',
    `city`        varchar(64)  NOT NULL COMMENT '市',
    `district`    varchar(64)  NOT NULL COMMENT '区',
    `detail`      varchar(255) NOT NULL COMMENT '详细地址',
    `is_default`  tinyint      NOT NULL DEFAULT 0 COMMENT '是否默认 0否 1是',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_member` (`member_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='买家收货地址';

-- ------------------------------------------------------------
-- 3. 平台账号
-- ------------------------------------------------------------
CREATE TABLE `platform_user`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `username`    varchar(64)  NOT NULL COMMENT '登录账号',
    `password`    varchar(100) NOT NULL COMMENT 'BCrypt 密码',
    `role_key`    varchar(64)  NOT NULL COMMENT 'SUPER_ADMIN / PLATFORM_ADMIN',
    `status`      varchar(32)  NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / DISABLED',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='平台账号';

-- ------------------------------------------------------------
-- 4. 商家账号（商家管理员、经理、员工）
-- ------------------------------------------------------------
CREATE TABLE `merchant_user`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `merchant_id` bigint       NOT NULL COMMENT '商家ID',
    `username`    varchar(64)  NOT NULL COMMENT '登录账号',
    `password`    varchar(100) NOT NULL COMMENT 'BCrypt 密码',
    `role_key`    varchar(64)  NOT NULL COMMENT 'MERCHANT_ADMIN / MERCHANT_MANAGER / MERCHANT_STAFF',
    `status`      varchar(32)  NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / DISABLED',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_username` (`username`),
    KEY `idx_merchant` (`merchant_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商家账号';

-- ------------------------------------------------------------
-- 5. 商家入驻申请
-- ------------------------------------------------------------
CREATE TABLE `merchant_apply`
(
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `apply_no`      varchar(40)  NOT NULL COMMENT '申请单号',
    `merchant_name` varchar(100) NOT NULL COMMENT '商家名称',
    `contact_name`  varchar(64)  NOT NULL COMMENT '联系人',
    `contact_phone` varchar(20)  NOT NULL COMMENT '联系电话',
    `username`      varchar(64)  NOT NULL COMMENT '期望登录账号',
    `password`      varchar(100) NOT NULL COMMENT 'BCrypt 密码',
    `license_no`    varchar(64)  NOT NULL DEFAULT '' COMMENT '营业执照号',
    `license_image` varchar(500) NOT NULL DEFAULT '' COMMENT '营业执照图片',
    `status`        varchar(32)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED',
    `audit_remark`  varchar(500) NOT NULL DEFAULT '' COMMENT '审核备注',
    `audit_time`    datetime              DEFAULT NULL COMMENT '审核时间',
    `reviewer_id`   bigint                DEFAULT NULL COMMENT '审核人 platform_user.id',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_apply_no` (`apply_no`),
    KEY `idx_status_time` (`status`, `create_time`),
    KEY `idx_username` (`username`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商家入驻申请';

-- ------------------------------------------------------------
-- 6. 商家
-- ------------------------------------------------------------
CREATE TABLE `merchant`
(
    `id`            bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `merchant_no`   varchar(32)  NOT NULL COMMENT '商家编号',
    `merchant_name` varchar(100) NOT NULL COMMENT '商家名称',
    `contact_name`  varchar(64)  NOT NULL DEFAULT '' COMMENT '联系人',
    `contact_phone` varchar(20)  NOT NULL DEFAULT '' COMMENT '联系电话',
    `license_no`    varchar(64)  NOT NULL DEFAULT '' COMMENT '营业执照号',
    `license_image` varchar(500) NOT NULL DEFAULT '' COMMENT '营业执照图片',
    `owner_user_id` bigint                DEFAULT NULL COMMENT '商家创建人 merchant_user.id',
    `status`        varchar(32)  NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / APPROVED / REJECTED / DISABLED',
    `audit_remark`  varchar(500) NOT NULL DEFAULT '' COMMENT '审核备注',
    `audit_time`    datetime              DEFAULT NULL COMMENT '审核时间',
    `create_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`       tinyint      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_merchant_no` (`merchant_no`),
    KEY `idx_status_time` (`status`, `create_time`),
    KEY `idx_owner` (`owner_user_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商家';

-- ------------------------------------------------------------
-- 7. 店铺（商家审核通过后由商家创建）
-- ------------------------------------------------------------
CREATE TABLE `store`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `merchant_id` bigint       NOT NULL COMMENT '商家ID',
    `store_name`  varchar(100) NOT NULL COMMENT '店铺名称',
    `logo`        varchar(500) NOT NULL DEFAULT '' COMMENT '店铺Logo',
    `description` varchar(500) NOT NULL DEFAULT '' COMMENT '店铺简介',
    `status`      varchar(32)  NOT NULL DEFAULT 'OPEN' COMMENT 'OPEN / CLOSED',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     tinyint      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    KEY `idx_merchant` (`merchant_id`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='店铺（一商家一店铺由应用层保证）';

-- ------------------------------------------------------------
-- 8. 商品分类（三级）
-- ------------------------------------------------------------
CREATE TABLE `category`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `parent_id`   bigint       NOT NULL DEFAULT 0 COMMENT '父分类ID，一级为0',
    `name`        varchar(64)  NOT NULL COMMENT '分类名称',
    `level`       tinyint      NOT NULL COMMENT '层级 1/2/3',
    `path`        varchar(255) NOT NULL COMMENT '路径，如 1/10/100',
    `icon`        varchar(500) NOT NULL DEFAULT '' COMMENT '图标',
    `sort`        int          NOT NULL DEFAULT 0 COMMENT '排序',
    `status`      varchar(32)  NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / DISABLED',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`     tinyint      NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    KEY `idx_parent` (`parent_id`),
    KEY `idx_path` (`path`),
    KEY `idx_level_status` (`level`, `status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品分类';

-- ------------------------------------------------------------
-- 9. 商品 SPU
-- ------------------------------------------------------------
CREATE TABLE `product`
(
    `id`           bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `store_id`     bigint         NOT NULL COMMENT '店铺ID',
    `merchant_id`  bigint         NOT NULL COMMENT '商家ID，冗余',
    `category_id`  bigint         NOT NULL COMMENT '三级叶子分类ID',
    `name`         varchar(200)   NOT NULL COMMENT '商品名称',
    `subtitle`     varchar(255)   NOT NULL DEFAULT '' COMMENT '副标题',
    `main_image`   varchar(500)   NOT NULL DEFAULT '' COMMENT '主图',
    `detail_html`  longtext COMMENT '商品详情HTML',
    `min_price`    decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT 'SKU最低价',
    `max_price`    decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT 'SKU最高价',
    `audit_status` varchar(32)    NOT NULL DEFAULT 'DRAFT' COMMENT 'DRAFT / PENDING / APPROVED / REJECTED',
    `audit_remark` varchar(500)   NOT NULL DEFAULT '' COMMENT '审核备注',
    `audit_time`   datetime                DEFAULT NULL COMMENT '审核时间',
    `sale_status`  varchar(32)    NOT NULL DEFAULT 'OFF_SHELF' COMMENT 'OFF_SHELF / ON_SALE',
    `on_sale_time` datetime                DEFAULT NULL COMMENT '上架时间',
    `create_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    `deleted`      tinyint        NOT NULL DEFAULT 0 COMMENT '逻辑删除 0否 1是',
    PRIMARY KEY (`id`),
    KEY `idx_store_sale_time` (`store_id`, `sale_status`, `on_sale_time`),
    KEY `idx_category_sale_time` (`category_id`, `sale_status`, `on_sale_time`),
    KEY `idx_sale_time` (`sale_status`, `on_sale_time`),
    KEY `idx_audit` (`audit_status`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品SPU';

-- ------------------------------------------------------------
-- 10. 商品 SKU
-- ------------------------------------------------------------
CREATE TABLE `product_sku`
(
    `id`           bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `product_id`   bigint         NOT NULL COMMENT '商品ID',
    `sku_code`     varchar(64)    NOT NULL COMMENT 'SKU编码',
    `spec_json`    json                    DEFAULT NULL COMMENT '规格JSON',
    `spec_text`    varchar(255)   NOT NULL DEFAULT '' COMMENT '规格展示文本',
    `price`        decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '价格',
    `stock`        int            NOT NULL DEFAULT 0 COMMENT '实际库存',
    `locked_stock` int            NOT NULL DEFAULT 0 COMMENT '预占库存',
    `status`       varchar(32)    NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / DISABLED',
    `create_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`  datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_product_code` (`product_id`, `sku_code`),
    CONSTRAINT `chk_stock` CHECK (`stock` >= 0 AND `locked_stock` >= 0 AND `locked_stock` <= `stock`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品SKU';

-- ------------------------------------------------------------
-- 11. 商品图片
-- ------------------------------------------------------------
CREATE TABLE `product_image`
(
    `id`           bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `product_id`   bigint       NOT NULL COMMENT '商品ID',
    `url`          varchar(500) NOT NULL COMMENT '图片地址',
    `object_key`   varchar(255) NOT NULL DEFAULT '' COMMENT '存储对象键',
    `storage_type` varchar(16)  NOT NULL DEFAULT 'LOCAL' COMMENT 'LOCAL / OSS',
    `sort`         int          NOT NULL DEFAULT 0 COMMENT '排序',
    `create_time`  datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_product` (`product_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='商品图片';

-- ------------------------------------------------------------
-- 12. 购物车
-- ------------------------------------------------------------
CREATE TABLE `cart_item`
(
    `id`          bigint   NOT NULL AUTO_INCREMENT COMMENT '主键',
    `member_id`   bigint   NOT NULL COMMENT '买家ID',
    `store_id`    bigint   NOT NULL COMMENT '店铺ID，冗余分组',
    `product_id`  bigint   NOT NULL COMMENT '商品ID',
    `sku_id`      bigint   NOT NULL COMMENT 'SKU ID',
    `quantity`    int      NOT NULL DEFAULT 1 COMMENT '数量',
    `checked`     tinyint  NOT NULL DEFAULT 1 COMMENT '是否勾选 0否 1是',
    `create_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_member_sku` (`member_id`, `sku_id`),
    KEY `idx_store` (`store_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='购物车项';

-- ------------------------------------------------------------
-- 13. 主订单
-- ------------------------------------------------------------
CREATE TABLE `order_main`
(
    `id`                bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `order_no`          varchar(32)    NOT NULL COMMENT '业务订单号',
    `request_id`        varchar(64)    NOT NULL COMMENT '幂等请求号',
    `member_id`         bigint         NOT NULL COMMENT '买家ID',
    `total_amount`      decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '商品总额',
    `shipping_fee`      decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '运费',
    `pay_amount`        decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '应付金额',
    `status`            varchar(32)    NOT NULL DEFAULT 'UNPAID' COMMENT 'UNPAID / PAID / COMPLETED / CLOSED',
    `pay_time`          datetime                DEFAULT NULL COMMENT '支付时间',
    `close_time`        datetime                DEFAULT NULL COMMENT '关闭时间',
    `cancel_reason`     varchar(255)   NOT NULL DEFAULT '' COMMENT '取消原因',
    `receiver_name`     varchar(64)    NOT NULL COMMENT '收货人快照',
    `receiver_phone`    varchar(20)    NOT NULL COMMENT '联系电话快照',
    `receiver_province` varchar(64)    NOT NULL COMMENT '省快照',
    `receiver_city`     varchar(64)    NOT NULL COMMENT '市快照',
    `receiver_district` varchar(64)    NOT NULL COMMENT '区快照',
    `receiver_detail`   varchar(255)   NOT NULL COMMENT '详细地址快照',
    `remark`            varchar(255)   NOT NULL DEFAULT '' COMMENT '买家备注',
    `create_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_no` (`order_no`),
    UNIQUE KEY `uk_request_id` (`request_id`),
    KEY `idx_member_status` (`member_id`, `status`, `create_time`),
    KEY `idx_status_time` (`status`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='主订单';

-- ------------------------------------------------------------
-- 14. 店铺子订单
-- ------------------------------------------------------------
CREATE TABLE `order_sub`
(
    `id`                bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `sub_order_no`      varchar(40)    NOT NULL COMMENT '子订单号',
    `main_order_id`     bigint         NOT NULL COMMENT '主订单ID',
    `store_id`          bigint         NOT NULL COMMENT '店铺ID',
    `merchant_id`       bigint         NOT NULL COMMENT '商家ID，冗余',
    `total_amount`      decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '商品金额',
    `shipping_fee`      decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '运费',
    `pay_amount`        decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '应付金额',
    `status`            varchar(32)    NOT NULL DEFAULT 'UNPAID' COMMENT 'UNPAID / TO_SHIP / SHIPPED / COMPLETED / CANCELLED',
    `logistics_company` varchar(64)    NOT NULL DEFAULT '' COMMENT '物流公司',
    `logistics_no`      varchar(64)    NOT NULL DEFAULT '' COMMENT '物流单号',
    `ship_time`         datetime                DEFAULT NULL COMMENT '发货时间',
    `receive_time`      datetime                DEFAULT NULL COMMENT '收货时间',
    `cancel_reason`     varchar(255)   NOT NULL DEFAULT '' COMMENT '取消原因',
    `create_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_sub_order_no` (`sub_order_no`),
    KEY `idx_main` (`main_order_id`),
    KEY `idx_store_status` (`store_id`, `status`, `create_time`),
    KEY `idx_merchant_status` (`merchant_id`, `status`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='店铺子订单';

-- ------------------------------------------------------------
-- 15. 订单项（快照，不可修改）
-- ------------------------------------------------------------
CREATE TABLE `order_item`
(
    `id`            bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `order_sub_id`  bigint         NOT NULL COMMENT '子订单ID',
    `main_order_id` bigint         NOT NULL COMMENT '主订单ID，冗余',
    `product_id`    bigint         NOT NULL COMMENT '商品ID',
    `sku_id`        bigint         NOT NULL COMMENT 'SKU ID',
    `product_name`  varchar(200)   NOT NULL COMMENT '商品名称快照',
    `sku_spec`      varchar(255)   NOT NULL DEFAULT '' COMMENT '规格快照',
    `product_image` varchar(500)   NOT NULL DEFAULT '' COMMENT '图片快照',
    `price`         decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '下单单价',
    `quantity`      int            NOT NULL DEFAULT 1 COMMENT '数量',
    `total_amount`  decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '小计',
    `create_time`   datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    PRIMARY KEY (`id`),
    KEY `idx_sub` (`order_sub_id`),
    KEY `idx_sku` (`sku_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='订单项快照';

-- ------------------------------------------------------------
-- 16. 库存预占
-- ------------------------------------------------------------
CREATE TABLE `stock_reservation`
(
    `id`             bigint      NOT NULL AUTO_INCREMENT COMMENT '主键',
    `reservation_no` varchar(40) NOT NULL COMMENT '预占单号',
    `main_order_id`  bigint      NOT NULL COMMENT '主订单ID',
    `sub_order_id`   bigint      NOT NULL COMMENT '子订单ID',
    `order_item_id`  bigint      NOT NULL COMMENT '订单项ID',
    `sku_id`         bigint      NOT NULL COMMENT 'SKU ID',
    `quantity`       int         NOT NULL COMMENT '预占数量',
    `status`         varchar(32) NOT NULL DEFAULT 'LOCKED' COMMENT 'LOCKED / DEDUCTED / RELEASED / EXCEPTION',
    `expire_time`    datetime    NOT NULL COMMENT '预占过期时间',
    `create_time`    datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    datetime    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_item` (`order_item_id`),
    KEY `idx_status_expire` (`status`, `expire_time`),
    KEY `idx_main` (`main_order_id`),
    KEY `idx_sku_status` (`sku_id`, `status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='库存预占';

-- ------------------------------------------------------------
-- 17. 支付记录
-- ------------------------------------------------------------
CREATE TABLE `payment`
(
    `id`            bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `payment_no`    varchar(40)    NOT NULL COMMENT '支付单号',
    `main_order_id` bigint         NOT NULL COMMENT '主订单ID',
    `amount`        decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '支付金额',
    `channel`       varchar(32)    NOT NULL DEFAULT 'MOCK' COMMENT 'MOCK / ALIPAY / WECHAT',
    `status`        varchar(32)    NOT NULL DEFAULT 'UNPAID' COMMENT 'UNPAID / PAID / CANCELLED / FAILED',
    `pay_time`      datetime                DEFAULT NULL COMMENT '支付时间',
    `callback_time` datetime                DEFAULT NULL COMMENT '回调时间',
    `create_time`   datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`   datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_payment_no` (`payment_no`),
    KEY `idx_main` (`main_order_id`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='支付记录';

-- ------------------------------------------------------------
-- 18. 平台佣金规则
-- ------------------------------------------------------------
CREATE TABLE `commission_rule`
(
    `id`             bigint        NOT NULL AUTO_INCREMENT COMMENT '主键',
    `rate`           decimal(5, 4) NOT NULL DEFAULT 0.0500 COMMENT '佣金比例',
    `status`         varchar(32)   NOT NULL DEFAULT 'NORMAL' COMMENT 'NORMAL / DISABLED',
    `effective_time` datetime              DEFAULT NULL COMMENT '生效时间',
    `create_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`    datetime      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_status` (`status`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='平台佣金规则';

-- ------------------------------------------------------------
-- 19. 佣金记录
-- ------------------------------------------------------------
CREATE TABLE `commission_record`
(
    `id`                bigint         NOT NULL AUTO_INCREMENT COMMENT '主键',
    `order_sub_id`      bigint         NOT NULL COMMENT '子订单ID',
    `merchant_id`       bigint         NOT NULL COMMENT '商家ID',
    `store_id`          bigint         NOT NULL COMMENT '店铺ID',
    `order_amount`      decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '计佣基数',
    `rate`              decimal(5, 4)  NOT NULL DEFAULT 0.0000 COMMENT '佣金比例快照',
    `commission_amount` decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '佣金金额',
    `status`            varchar(32)    NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING / SETTLED',
    `settle_time`       datetime                DEFAULT NULL COMMENT '结算时间',
    `create_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time`       datetime       NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    UNIQUE KEY `uk_order_sub` (`order_sub_id`),
    KEY `idx_merchant_status` (`merchant_id`, `status`, `create_time`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='佣金记录';

-- ============================================================
-- 一期不建、后续版本再补的表：
--   merchant_audit_log   商家审核历史
--   product_audit_log    商品审核历史
--   role_apply           商家管理员提升申请
--   banner               首页轮播图管理
--   operation_log        后台操作日志
-- ============================================================
