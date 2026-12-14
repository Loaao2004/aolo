-- 售后演示数据补齐（2026-12-14）：种子单直接落到 WAIT_BUYER_RETURN / PLATFORM_PENDING，缺商家处理动作与 merchant_audit_time。
-- 幂等：只处理 merchant_audit_time IS NULL 且缺少商家日志的单。

-- 1) 待买家退货：补「商家同意」日志（申请后 1 天）
INSERT INTO `after_sale_log` (`after_sale_id`, `operator_type`, `operator_id`, `action`, `from_status`, `to_status`, `remark`, `create_time`)
SELECT a.id, 'MERCHANT', NULL, 'APPROVE', 'PENDING_MERCHANT', 'WAIT_BUYER_RETURN', '同意退货退款',
       DATE_ADD(a.create_time, INTERVAL 1 DAY)
FROM `after_sale` a
WHERE a.status = 'WAIT_BUYER_RETURN'
  AND a.merchant_audit_time IS NULL
  AND NOT EXISTS (SELECT 1 FROM `after_sale_log` l
                  WHERE l.after_sale_id = a.id AND l.operator_type = 'MERCHANT');

-- 2) 平台介入中：补「商家拒绝」+「买家申请介入」日志
INSERT INTO `after_sale_log` (`after_sale_id`, `operator_type`, `operator_id`, `action`, `from_status`, `to_status`, `remark`, `create_time`)
SELECT a.id, 'MERCHANT', NULL, 'REJECT', 'PENDING_MERCHANT', 'MERCHANT_REJECTED', '商品已使用，影响二次销售',
       DATE_ADD(a.create_time, INTERVAL 1 DAY)
FROM `after_sale` a
WHERE a.status = 'PLATFORM_PENDING'
  AND a.merchant_audit_time IS NULL
  AND NOT EXISTS (SELECT 1 FROM `after_sale_log` l
                  WHERE l.after_sale_id = a.id AND l.operator_type = 'MERCHANT');

INSERT INTO `after_sale_log` (`after_sale_id`, `operator_type`, `operator_id`, `action`, `from_status`, `to_status`, `remark`, `create_time`)
SELECT a.id, 'MEMBER', NULL, 'REQUEST_ARBITRATION', 'MERCHANT_REJECTED', 'PLATFORM_PENDING', '申请平台介入',
       COALESCE(a.update_time, DATE_ADD(a.create_time, INTERVAL 2 DAY))
FROM `after_sale` a
WHERE a.status = 'PLATFORM_PENDING'
  AND a.merchant_audit_time IS NULL
  AND NOT EXISTS (SELECT 1 FROM `after_sale_log` l
                  WHERE l.after_sale_id = a.id AND l.action = 'REQUEST_ARBITRATION');

-- 3) 用商家日志回填 merchant_audit_time（全量兜底，含历史单）
--    显式自赋 update_time，避免 ON UPDATE CURRENT_TIMESTAMP 冲掉「最新状态时间」，
--    否则平台队列会按脚本执行时刻重新排序（曾把老单顶到最前）。
UPDATE `after_sale` a
    JOIN (SELECT after_sale_id, MIN(create_time) t
          FROM `after_sale_log`
          WHERE operator_type = 'MERCHANT' AND action IN ('REJECT', 'APPROVE')
          GROUP BY after_sale_id) l ON l.after_sale_id = a.id
SET a.merchant_audit_time = l.t,
    a.update_time         = a.update_time
WHERE a.merchant_audit_time IS NULL;
