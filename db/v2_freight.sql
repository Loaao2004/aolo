-- ------------------------------------------------------------
-- V2.4 运费模板：每商家固定运费 + 满额包邮
-- ------------------------------------------------------------

ALTER TABLE `store`
    ADD COLUMN `shipping_fee` decimal(12, 2) NOT NULL DEFAULT 0.00 COMMENT '固定运费' AFTER `status`,
    ADD COLUMN `free_shipping_threshold` decimal(12, 2) DEFAULT NULL COMMENT '满额包邮门槛，NULL/0 表示不包邮' AFTER `shipping_fee`;

-- 演示店铺默认 8 元运费、满 99 元包邮；新店铺默认包邮，商家可自行配置
UPDATE `store`
SET `shipping_fee` = 8.00,
    `free_shipping_threshold` = 99.00
WHERE `shipping_fee` = 0.00;
