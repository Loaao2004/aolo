-- T-1215 资金演示数据初始化（幂等）：商家账户 + 存量 SETTLED 佣金聚合为历史已打款结算单并入账
SET NAMES utf8mb4;

-- 1) 每个商家一个资金账户
INSERT INTO merchant_account (merchant_id)
SELECT m.id FROM merchant m
WHERE NOT EXISTS (SELECT 1 FROM merchant_account a WHERE a.merchant_id = m.id);

-- 2) 存量已结算佣金按商家生成一张历史结算单（PAID）
INSERT INTO settlement_bill
  (bill_no, merchant_id, period_start, period_end, order_count, order_amount, commission_amount,
   settlement_amount, adjustment_amount, payable_amount, status, audit_remark, audit_time, paid_time, create_time, update_time)
SELECT CONCAT('BILL-HIS-', cr.merchant_id), cr.merchant_id,
       DATE(MIN(COALESCE(os.receive_time, os.update_time))), DATE(MAX(COALESCE(cr.settle_time, cr.update_time))),
       COUNT(*), SUM(cr.order_amount), SUM(cr.commission_amount), SUM(cr.order_amount - cr.commission_amount),
       0.00, SUM(cr.order_amount - cr.commission_amount), 'PAID', '历史已结算佣金期初汇总', NOW(), NOW(), NOW(), NOW()
FROM commission_record cr
JOIN order_sub os ON os.id = cr.order_sub_id
WHERE cr.status = 'SETTLED'
  AND NOT EXISTS (SELECT 1 FROM settlement_bill b WHERE b.bill_no = CONCAT('BILL-HIS-', cr.merchant_id))
GROUP BY cr.merchant_id;

-- 3) 历史结算单明细
INSERT INTO settlement_item
  (bill_id, commission_record_id, order_sub_id, order_sub_no, order_amount, commission_amount, settlement_amount, create_time)
SELECT b.id, cr.id, cr.order_sub_id, os.sub_order_no, cr.order_amount, cr.commission_amount,
       cr.order_amount - cr.commission_amount, NOW()
FROM commission_record cr
JOIN order_sub os ON os.id = cr.order_sub_id
JOIN settlement_bill b ON b.bill_no = CONCAT('BILL-HIS-', cr.merchant_id)
WHERE cr.status = 'SETTLED' AND cr.settlement_id IS NULL;

-- 4) 回填佣金记录归属结算单
UPDATE commission_record cr
JOIN settlement_bill b ON b.bill_no = CONCAT('BILL-HIS-', cr.merchant_id)
SET cr.settlement_id = b.id
WHERE cr.status = 'SETTLED' AND cr.settlement_id IS NULL;

-- 5) 入账（可提现余额 + 累计收入）
UPDATE merchant_account a
JOIN settlement_bill b ON b.merchant_id = a.merchant_id AND b.bill_no LIKE 'BILL-HIS-%'
SET a.available_amount = a.available_amount + b.payable_amount,
    a.total_income = a.total_income + b.payable_amount
WHERE NOT EXISTS (
  SELECT 1 FROM merchant_wallet_log l WHERE l.ref_no = b.bill_no AND l.type = 'SETTLEMENT_IN'
);

-- 6) 入账流水
INSERT INTO merchant_wallet_log (merchant_id, type, amount, balance_after, ref_no, remark, create_time)
SELECT b.merchant_id, 'SETTLEMENT_IN', b.payable_amount, a.available_amount, b.bill_no,
       '历史已结算佣金期初入账', NOW()
FROM settlement_bill b
JOIN merchant_account a ON a.merchant_id = b.merchant_id
WHERE b.bill_no LIKE 'BILL-HIS-%'
  AND NOT EXISTS (
    SELECT 1 FROM (SELECT ref_no, type FROM merchant_wallet_log WHERE type = 'SETTLEMENT_IN') t
    WHERE t.ref_no = b.bill_no
  );
