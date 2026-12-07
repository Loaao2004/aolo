-- ------------------------------------------------------------
-- V2.1-C 首页 Banner / 推荐位
-- ------------------------------------------------------------

CREATE TABLE IF NOT EXISTS `banner`
(
    `id`          bigint       NOT NULL AUTO_INCREMENT COMMENT '主键',
    `title`       varchar(100) NOT NULL COMMENT '标题',
    `image_url`   varchar(500) NOT NULL COMMENT '图片地址',
    `link_url`    varchar(500)  DEFAULT NULL COMMENT '跳转地址',
    `position`    varchar(32)  NOT NULL DEFAULT 'HOME_TOP' COMMENT '展示位置',
    `sort_order`  int          NOT NULL DEFAULT 0 COMMENT '排序，越小越靠前',
    `status`      varchar(32)  NOT NULL DEFAULT 'ENABLED' COMMENT 'ENABLED / DISABLED',
    `start_time`  datetime      DEFAULT NULL COMMENT '投放开始时间',
    `end_time`    datetime      DEFAULT NULL COMMENT '投放结束时间',
    `create_by`   bigint        DEFAULT NULL COMMENT '创建人（平台用户ID）',
    `create_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    `update_time` datetime     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (`id`),
    KEY `idx_position_status_sort` (`position`, `status`, `sort_order`)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COLLATE = utf8mb4_general_ci COMMENT ='首页 Banner';
