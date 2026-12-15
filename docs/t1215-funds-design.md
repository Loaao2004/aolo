# T-1215 交易与资金闭环设计草案

> 范围：商家资金中心（佣金/结算单/对账单/提现/流水）＋ 平台结算与提现审核 ＋ 售后 SLA 超时与站内通知。
> 状态：**§10 决策已确认；后端 `T-1215-02` 已完成**（DDL/接口/权限/通知/SLA/自动确认收货/测试 14 项）；待 DSH 商家端 `T-1215-03`、WB 平台端 `T-1215-04` 与验收 `T-1215-05`。owner：Trae（后端/契约）→ DSH（商家端）、WB（平台端 + QA）。
> 关联：佣金现状见 `aolo-trade/commission`；退款冲减见 `RefundService#reverseCommission`；权限见 `ApiPermissionService`、`platform_menu`；导出复用 `admin/export`。

## 1. 现状盘点（已具备）

| 能力 | 现状 |
|---|---|
| 佣金规则 | `commission_rule` 全局单条（默认 5%，`PUT /api/platform/commission-rule`） |
| 佣金记录 | `commission_record` 按子订单唯一；支付成功时 `createRecordsForOrder` 生成 PENDING；现有 360 条：PENDING 144 / SETTLED 163 / CANCELLED 48 / REVERSED 5，佣金合计 42,424.38 元 |
| 退款联动 | 全额退款：PENDING→CANCELLED、已结→REVERSED，金额置 0；部分退款：按剩余比例更新 `commission_amount` |
| 结算 | 仅平台单条手动 `POST /api/platform/commission-records/{id}/settle`（PENDING→SETTLED），无账期、无结算单、无批量 |
| 商家查看 | `GET /api/merchant/commissions`（白名单免权限，含商家端佣金页面尚未接入） |
| 售后 SLA | `AfterSaleTimeoutTask`（PENDING_MERCHANT 超过 7 天自动同意，`app.after-sale.auto-approve-days`）；`latestStatusTime` 已下发，等待时长目前前端自算 |
| 通知 | 无站内通知表；仅有支付回调日志 `payment_notify_log` |
| 权限 | 平台 17 个菜单/按钮（`platform_menu`，菜单级授权）；商家 7 个权限点（`MERCHANT_ADMIN` 7 / `MANAGER` 5 / `STAFF` 1） |

**缺口**：无商家钱包/余额；无账期结算单与审核打款流；无提现申请/审核；无资金流水与对账单下载；退款只改佣金记录、缺账务调整；无售后超时提醒；无站内通知。

## 2. 目标（T-1215 交付物）

1. **商家资金中心**：资金总览（可提现/待结算/累计收入/累计提现）、结算单列表+详情、佣金明细、提现申请+记录、对账单 xlsx、资金流水。
2. **平台结算与提现审核**：按账期批量生成结算单 → 审核 → 确认打款（人工确认 + 凭证号）；提现审核 → 打款/驳回；平台资金总览；佣金规则沿用；**废弃旧单条 settle 接口**。
3. **自动确认收货**：新增定时任务「发货后 T+7 自动确认收货」（买家未手动确认时），作为可结算前置条件。
4. **售后 SLA**：后端下发 `pendingHours` / `slaLevel`（NORMAL / WARN / OVERDUE），超时提醒进通知中心。
5. **站内通知**：买/卖/平台三端通知列表 + 未读数 + 已读；关键事件接线（售后、结算、提现）。
6. **权限与菜单**：平台新增 2 菜单 + 2 按钮权限；商家新增提现权限点；SQL 迁移 + 预置角色授权。

## 3. 业务规则（核心决策）

### 3.1 账期与结算单
- **可结算条件**：子订单已确认收货/完成（`COMPLETED`），且佣金记录 `PENDING`，且该子订单无进行中售后（PENDING_MERCHANT / WAIT_BUYER_RETURN / PLATFORM_PENDING / REFUNDING）。
- **生成方式**：平台按账期（自然周：周一 00:00 ~ 周日 23:59）批量生成；提供手动触发接口便于演示，另加定时任务每周一凌晨自动生成上一账期（幂等：同商家同账期唯一）。
- **结算单**：一张结算单 = 一个商家 × 一个账期；汇总：`order_count`、`order_amount`（Σ子订单实付）、`commission_amount`（Σ佣金）、`settlement_amount = order_amount - commission_amount`（商家应得）、`adjustment_amount`（往期退款调整，可为负）、`payable_amount = settlement_amount + adjustment_amount`。
- **状态机**：`PENDING_AUDIT`（待平台审核）→ `APPROVED`（审核通过待打款）/ `REJECTED`（驳回，明细回退 PENDING 可重新生成）→ `PAID`（平台确认打款，余额入账 + 流水 + 通知）。
- **明细锁定**：`commission_record` 增加 `settlement_id`，结算单生成时明细状态 PENDING→SETTLING（`settlement_id` 指向结算单）；驳回 → 回 SETTLING→PENDING、`settlement_id=NULL`；打款 → SETTLING→SETTLED、写 `settle_time`。
- **旧单条 settle 接口（已决策废弃）**：删除 `POST /api/platform/commission-records/{id}/settle` 及 `CommissionService#settle`，佣金记录仅能通过结算单流转（PENDING→SETTLING→SETTLED/CANCELLED/REVERSED）；平台端如有「结算」按钮入口同步移除（佣金管理页保留查询+规则配置）。
- **自动确认收货（已决策）**：新增定时任务（如 `AutoConfirmReceiptTask`），`SHIPPED` 子订单在发货（`ship_time`/更新时间）后满 7 天且无进行中售后 → 自动置 `COMPLETED` 并写订单日志；买家仍可提前手动确认。自动确认后佣金满足可结算条件。
- **退款冲减**：
  - 结算单生成后、打款前发生退款导致 `REVERSED`：审核前重新汇总该结算单（移除/扣减对应明细金额）；已审核未打款则打款金额按最新 `REVERSED` 冲减。
  - 打款后发生退款：所属佣金已 `REVERSED`（金额 0）→ 生成一条负向 `merchant_wallet_log`（`REFUND_ADJUST`，金额 = -原结算额），从 `available_amount` 扣减；若余额不足则记账为负余额，在下一张结算单的 `adjustment_amount` 中体现（不阻塞退款）。

### 3.2 商家余额、流水与提现
- **账户表** `merchant_account`（与 `merchant` 1:1）：`available_amount`（可提现）、`frozen_amount`（提现冻结）、`total_income`（累计结算收入）、`total_withdrawn`（累计提现）。
- **流水表** `merchant_wallet_log`：每次余额变化一条，`type` ∈ `SETTLEMENT_IN` / `WITHDRAW_APPLY` / `WITHDRAW_REJECT` / `WITHDRAW_PAID` / `REFUND_ADJUST`，记录带符号 `amount` 与 `balance_after`（可提现余额快照）。
- **提现规则**：
  - 单笔 ≥ 1.00 元且 ≤ 可提现余额；金额两位小数；同商家同时最多 1 笔 `PENDING` 申请（防重复提交，`uk_pending` 用业务校验 + 唯一索引）。
  - 申请：`available -= amount; frozen += amount`（条件更新 `WHERE available_amount >= ?`，失败返回 409 余额不足）→ 记 `withdraw_apply` 流水 → 状态 `PENDING`。
  - 平台通过：`PENDING → APPROVED`（待打款）。
  - 平台打款：`APPROVED → PAID`，`frozen -= amount; total_withdrawn += amount`，记 `withdraw_paid` 流水，写 `paid_time`、`pay_voucher`（打款凭证号/备注），通知商家。
  - 平台驳回：`PENDING/APPROVED → REJECTED`，`frozen -= amount; available += amount`，记 `withdraw_reject` 流水，写 `reject_reason`，通知商家。
  - 演示环境**不接真实银行/微信付款**：平台「确认打款」= 人工确认 + 凭证号/备注。
- **并发安全**：余额变动全部走条件 UPDATE / 行锁（`SELECT ... FOR UPDATE`）；`withdrawal_apply.apply_no`、`settlement_bill.bill_no` 唯一；结算单生成幂等（`uk_merchant_period`）。

### 3.3 权限与菜单（RBAC）
- 平台新增菜单（`platform_menu`）：
  - `settlements` 结算管理 path `/settlements`，权限 `platform:settlement:view`，type MENU，sort 95；
  - `withdrawals` 提现审核 path `/withdrawals`，权限 `platform:withdrawal:view`，type MENU，sort 98；
  - 按钮：`settlement-audit` 结算审核/打款 `platform:settlement:audit`（BUTTON）；`withdrawal-audit` 提现审核/打款 `platform:withdrawal:audit`（BUTTON）。
  - 预置角色授权：`SUPER_ADMIN` 全部；运营/财务类角色按现网角色表补授权（迁移 SQL 中按 `role_key` 判断，避免漏项）。
- `ApiPermissionService` 新增规则：
  - `/api/platform/settlements`（GET `platform:settlement:view`；POST `/generate` 用 `platform:settlement:audit`；`/*/audit`、`/*/pay` 用 `platform:settlement:audit`）
  - `/api/platform/withdrawals/**`（GET `platform:withdrawal:view`；`audit`/`pay` 用 `platform:withdrawal:audit`）
  - `/api/platform/notifications/**` 与 `/api/platform/dashboard/**` 同级归 `platform:dashboard:view` 或独立 `platform:notification:view`（建议独立按钮权限，默认菜单已含）。
- 商家侧：查询类（`GET /api/merchant/finance/**`、`/api/merchant/settlements`、`/api/merchant/withdrawals`）加入 `MERCHANT_WHITELIST`（所有商家角色可看）；提现申请 `POST /api/merchant/withdrawals` 需新增权限 `merchant:finance:withdraw`（`MERCHANT_ADMIN` 拥有，`MANAGER`/`STAFF` 无）。
- 买家/商家/平台通知接口：各自登录态即可访问（加入相应白名单或规则）。

### 3.4 售后 SLA 超时
- 不在库中存时间戳，按 `latestStatusTime` 动态计算：
  - 商家待处理（PENDING_MERCHANT）：> 24h `WARN`（通知商家催办 + 平台列表标黄）；> 48h `OVERDUE`（再催办一次 + 平台加急标识）；> 7 天自动同意（沿用 `AfterSaleTimeoutTask`）。
  - 平台待裁决（PLATFORM_PENDING）：> 24h `WARN`（通知平台运营）；> 48h `OVERDUE`。
  - 其他状态：`NORMAL`。
- 接口：售后列表/详情 VO 增加 `pendingHours`（BigDecimal/1 位小数）、`slaLevel`；平台/商家/买家现有字段不动。
- 定时任务：扩展现有 `AfterSaleTimeoutTask` 增加 SLA 扫描，按节点写通知（去重键 `after-sale:{afterSaleNo}:{status}:{WARN|OVERDUE}`）。
- 前端：商家端/平台端列表与详情直接渲染 `slaLevel` 与 `pendingHours`（「已等待 X 小时」，>24h 红），不再自行算时间。

### 3.5 站内通知
- 表结构见 §4；事件接线：
  | 事件 | 接收方 | type |
  |---|---|---|
  | 买家申请售后 | 商家 | AFTER_SALE_APPLY |
  | 商家同意/拒绝 | 买家 | AFTER_SALE_AUDIT |
  | 平台裁决 | 买家 + 商家 | AFTER_SALE_ARBITRATE |
  | 售后 SLA 催办/逾期 | 商家 / 平台 | AFTER_SALE_SLA |
  | 结算单生成 | 商家 | SETTLEMENT_CREATED |
  | 结算单打款 | 商家 | SETTLEMENT_PAID |
  | 提现通过/驳回/打款 | 商家 | WITHDRAW_* |
- 接口（三端统一风格）：
  - `GET /api/{member|merchant|platform}/notifications?pageNum&pageSize&unreadOnly=false` → `PageResult` + 顶层或 `unreadCount`（另提供 `GET .../unread-count`）；
  - `POST /api/{...}/notifications/{id}/read`、`POST /api/{...}/notifications/read-all`。
- 前端：三端顶栏铃铛 + 未读角标 + 通知列表（分页、单条已读、全部已读）；轮询 60s 刷新未读数。
- 不做（二期）：短信/邮件/WebSocket 实时推送。

## 4. 数据模型（DDL 草案 → `db/v2_fund.sql`）

```sql
-- 商家资金账户（与 merchant 1:1）
CREATE TABLE merchant_account (
  id BIGINT NOT NULL AUTO_INCREMENT,
  merchant_id BIGINT NOT NULL,
  available_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  frozen_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_income DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  total_withdrawn DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  version INT NOT NULL DEFAULT 0,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id), UNIQUE KEY uk_merchant (merchant_id)
) COMMENT='商家资金账户';

-- 商家资金流水
CREATE TABLE merchant_wallet_log (
  id BIGINT NOT NULL AUTO_INCREMENT,
  merchant_id BIGINT NOT NULL,
  type VARCHAR(32) NOT NULL COMMENT 'SETTLEMENT_IN/WITHDRAW_APPLY/WITHDRAW_REJECT/WITHDRAW_PAID/REFUND_ADJUST',
  amount DECIMAL(12,2) NOT NULL COMMENT '带符号：入账为正，出账/冻结为负',
  balance_after DECIMAL(12,2) NOT NULL COMMENT '变动后可提现余额',
  ref_no VARCHAR(64) DEFAULT NULL COMMENT '关联单号（结算单/提现单/退款单）',
  remark VARCHAR(200) DEFAULT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  KEY idx_merchant_time (merchant_id, create_time),
  KEY idx_ref_no (ref_no)
) COMMENT='商家资金流水';

-- 结算单
CREATE TABLE settlement_bill (
  id BIGINT NOT NULL AUTO_INCREMENT,
  bill_no VARCHAR(40) NOT NULL,
  merchant_id BIGINT NOT NULL,
  period_start DATE NOT NULL,
  period_end DATE NOT NULL,
  order_count INT NOT NULL DEFAULT 0,
  order_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  commission_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  settlement_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  adjustment_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  payable_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING_AUDIT' COMMENT 'PENDING_AUDIT/APPROVED/REJECTED/PAID',
  audit_remark VARCHAR(200) DEFAULT NULL,
  audit_time DATETIME DEFAULT NULL,
  paid_time DATETIME DEFAULT NULL,
  pay_voucher VARCHAR(100) DEFAULT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_bill_no (bill_no),
  UNIQUE KEY uk_merchant_period (merchant_id, period_start, period_end),
  KEY idx_status_time (status, create_time)
) COMMENT='商家结算单';

-- 结算单明细
CREATE TABLE settlement_item (
  id BIGINT NOT NULL AUTO_INCREMENT,
  bill_id BIGINT NOT NULL,
  commission_record_id BIGINT NOT NULL,
  order_sub_id BIGINT NOT NULL,
  order_sub_no VARCHAR(40) DEFAULT NULL,
  order_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  commission_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  settlement_amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_commission_record (commission_record_id),
  KEY idx_bill (bill_id)
) COMMENT='结算单明细';

-- 提现申请
CREATE TABLE withdrawal_apply (
  id BIGINT NOT NULL AUTO_INCREMENT,
  apply_no VARCHAR(40) NOT NULL,
  merchant_id BIGINT NOT NULL,
  amount DECIMAL(12,2) NOT NULL,
  account_name VARCHAR(64) NOT NULL,
  account_no VARCHAR(64) NOT NULL,
  bank_name VARCHAR(64) NOT NULL,
  status VARCHAR(32) NOT NULL DEFAULT 'PENDING' COMMENT 'PENDING/APPROVED/PAID/REJECTED',
  reject_reason VARCHAR(200) DEFAULT NULL,
  audit_time DATETIME DEFAULT NULL,
  paid_time DATETIME DEFAULT NULL,
  pay_voucher VARCHAR(100) DEFAULT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  update_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_apply_no (apply_no),
  KEY idx_merchant_status (merchant_id, status),
  KEY idx_status_time (status, create_time)
) COMMENT='商家提现申请';

-- 站内通知
CREATE TABLE notification (
  id BIGINT NOT NULL AUTO_INCREMENT,
  receiver_type VARCHAR(16) NOT NULL COMMENT 'MEMBER/MERCHANT/PLATFORM',
  receiver_id BIGINT NOT NULL,
  type VARCHAR(40) NOT NULL,
  title VARCHAR(100) NOT NULL,
  content VARCHAR(500) DEFAULT NULL,
  biz_type VARCHAR(32) DEFAULT NULL,
  biz_no VARCHAR(64) DEFAULT NULL,
  read_flag TINYINT(1) NOT NULL DEFAULT 0,
  dedupe_key VARCHAR(120) DEFAULT NULL,
  create_time DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_dedupe (dedupe_key),
  KEY idx_receiver_read (receiver_type, receiver_id, read_flag, create_time)
) COMMENT='站内通知';

-- 佣金记录扩展
ALTER TABLE commission_record
  ADD COLUMN settlement_id BIGINT NULL COMMENT '所属结算单ID' AFTER merchant_id,
  ADD KEY idx_settlement_id (settlement_id);
-- 状态值扩展（无需改列定义）：PENDING / SETTLING / SETTLED / CANCELLED / REVERSED

-- 平台菜单与权限
INSERT INTO platform_menu (parent_id, menu_key, name, path, permission, type, icon, sort_order, status) VALUES
 (0,'settlements','结算管理','/settlements','platform:settlement:view','MENU','wallet',95,'ENABLED'),
 (0,'withdrawals','提现审核','/withdrawals','platform:withdrawal:view','MENU','bank',98,'ENABLED'),
 (0,'settlement-audit','结算审核打款',NULL,'platform:settlement:audit','BUTTON',NULL,96,'ENABLED'),
 (0,'withdrawal-audit','提现审核打款',NULL,'platform:withdrawal:audit','BUTTON',NULL,99,'ENABLED');
-- platform_role_menu：给 SUPER_ADMIN 及运营/财务角色授权上述 4 项（迁移脚本按 role_key 授权，重复执行幂等）
```

**演示数据初始化**（放进后端启动初始化或 `docker/mysql-init` 迁移脚本）：
- 为 36 个商家各建 `merchant_account`；
- 存量 163 条 `SETTLED` 佣金：按商家聚合，生成历史结算单（`status=PAID`，账期按 `settle_time` 所在自然周，或合并为一张「历史期初结算单」）并写入 `merchant_account` 的 `total_income` 与 `available_amount` 及一条 `SETTLEMENT_IN` 流水；存量 `PENDING` 144 条进入待结算（不计余额）。
- 目标：演示账号 `merchant01` 登录资金中心即有可提现余额与结算历史，可完整走提现流程。

## 5. 接口契约（草案；实现后同步 `docs/openapi-all.json` 与 `docs/api-v1.md`）

### 商家端
| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/merchant/finance/overview` | 资金总览：`availableAmount/frozenAmount/pendingSettlementAmount/totalIncome/totalWithdrawn/monthIncome` |
| GET | `/api/merchant/finance/logs?type&pageNum&pageSize` | 资金流水分页 |
| GET | `/api/merchant/settlements?status&periodStart&periodEnd&pageNum&pageSize` | 结算单分页 |
| GET | `/api/merchant/settlements/{id}` | 结算单详情 + `items[]`（仅本人） |
| GET | `/api/merchant/settlements/export?periodStart&periodEnd` | 对账单 xlsx（复用 POI 导出，文件名 UTF-8） |
| GET | `/api/merchant/withdrawals?status&pageNum&pageSize` | 提现记录分页 |
| POST | `/api/merchant/withdrawals` | `{amount, accountName, accountNo, bankName}`；权限 `merchant:finance:withdraw` |
| GET | `/api/merchant/commissions` | 既有，资金中心「佣金明细」沿用 |

### 平台端
| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/platform/finance/overview` | 平台资金总览：`pendingSettlementCount/pendingWithdrawalCount/monthCommissionIncome/pendingCommissionAmount/paidOutAmount` |
| POST | `/api/platform/settlements/generate` | `{periodStart, periodEnd}` 批量生成（幂等；跳过无明细商家） |
| GET | `/api/platform/settlements?status&merchantId&keyword&periodStart&periodEnd&pageNum&pageSize` | 结算单分页 |
| GET | `/api/platform/settlements/{id}` | 结算单详情 + `items[]` |
| POST | `/api/platform/settlements/{id}/audit` | `{action: APPROVE/REJECT, remark}`；驳回必填备注，明细回退 PENDING |
| POST | `/api/platform/settlements/{id}/pay` | `{voucherNo, remark}`；入账 + 流水 + 通知 |
| GET | `/api/platform/withdrawals?status&keyword&pageNum&pageSize` | 提现分页 |
| GET | `/api/platform/withdrawals/{id}` | 提现详情 |
| POST | `/api/platform/withdrawals/{id}/audit` | `{action: APPROVE/REJECT, remark}` |
| POST | `/api/platform/withdrawals/{id}/pay` | `{voucherNo, remark}` |

### 通知 & 售后（三端）
| 方法 | 路径 | 说明 |
|---|---|---|
| GET | `/api/{member\|merchant\|platform}/notifications?unreadOnly&pageNum&pageSize` | 通知分页（每端按各自登录态） |
| GET | `/api/{member\|merchant\|platform}/notifications/unread-count` | 未读数 |
| POST | `/api/{member\|merchant\|platform}/notifications/{id}/read` | 单条已读（仅本人） |
| POST | `/api/{member\|merchant\|platform}/notifications/read-all` | 全部已读 |
| — | 售后列表/详情 | 新增 `pendingHours`、`slaLevel`（NORMAL/WARN/OVERDUE），不改既有字段 |

## 6. 页面清单与前端任务

### 商家端（DSH，T-1215-03）
1. **资金中心**（`/finance`，新增菜单）：4 张指标卡（可提现金额、待结算、累计收入、累计提现）+ 近 30 天收支趋势/构成（可复用 SVG 图表组件）+ 最近流水 + 「申请提现」「全部提现」入口。
2. **结算单**：列表（账期、订单数、订单额、佣金、应结金额、状态、操作）+ 详情抽屉/页（明细表）+ 对账单导出按钮（调用 `/settlements/export`，`responseType: blob`，复用 `utils/download.ts`）。
3. **提现**：申请弹窗/页（可提现金额、金额校验、账户信息、全部提现）+ 提现记录（状态、驳回原因、打款时间/凭证）。
4. **佣金明细**：资金中心 tab 或独立页（复用现有 `/api/merchant/commissions` 字段）。
5. **通知**：顶栏铃铛 + 角标 + 列表（分页、单条已读、全部已读、60s 轮询未读数）。
6. 设计按 `design/merchant-v33` 暖米色 token；验收 1440 + 390 截图、无横向溢出、无 console 错误；`npm run build` 通过。

### 平台端（WB，T-1215-04）
1. **结算管理**（`/settlements`，新菜单 `platform:settlement:view`）：筛选（账期区间/状态/商家/关键字）+「生成结算单」弹窗（选账期）+ 表格（结算单号、商家、账期、订单数、订单额、佣金、调整、应结、状态、操作）+ 审核（通过/驳回）与确认打款弹窗（凭证号/备注）+ 详情抽屉（明细表）。按钮按 `platform:settlement:audit` 控制。
2. **提现审核**（`/withdrawals`，新菜单 `platform:withdrawal:view`）：筛选（状态/关键字）+ 表格（申请单号、商家、金额、收款账户、状态、申请时间、操作）+ 通过/驳回/确认打款弹窗 + 详情。按钮按 `platform:withdrawal:audit`。
3. **资金总览**：结算/提现页顶部汇总条（待审核结算单数、待审核提现数、本月平台佣金收入、待结算佣金余额）或独立卡片。
4. **通知**：顶栏铃铛 + 角标 + 列表（售后超时催办、提现/结算提醒；60s 轮询未读数）。
5. 角色权限矩阵自动带入新菜单（16 → 20 项），回归 1440/1280/1024/900 无整页溢出。

### 买家端
- 仅通知中心（铃铛 + 列表，复用同一套接口；若范围紧可放二期，见 §10）。

## 7. 任务拆分（T-1215 看板，待用户确认后生效）

| 任务 | owner | 级别 | 依赖 | 验收标准 |
|---|---|---|---|---|
| `T-1215-02` 后端资金域（DDL/菜单权限 → 结算单 → 余额/流水/提现 → 通知中心 → SLA 字段 → 导出 → 初始化脚本 + OpenAPI） | Trae | P1 | — | `tests/api/funds.mjs` 全过（生成结算单→审核→打款→余额/流水→提现申请→驳回/通过→打款→对账；退款冲减；幂等重复生成；越权 403/404）；`run.mjs` 38/38、`--write` 46/46 不退化；`security.mjs` 补资金接口用例通过；OpenAPI 同步 |
| `T-1215-03` 商家端资金中心 + 通知 | DSH | P1 | 02 接口 | 上述 6 项页面/组件完成；1440+390 截图无溢出；提现全流程可在 UI 走通；导出 xlsx 可下载；回归矩阵全过；不碰 Docker |
| `T-1215-04` 平台端结算管理 + 提现审核 + 通知 | WB | P1 | 02 接口 | 2 新菜单 + 资金总览 + 通知完成；角色权限矩阵含新项（20 项）；审核/打款后列表与汇总同步刷新；1440/1280/1024/900 无溢出；接口回归与浏览器实测记录 |
| `T-1215-05` 资金全链路验收 + 回归 | WB（QA） | P1 | 03、04 | 端到端脚本：下单→支付→确认收货→生成结算单→审核→打款→提现→审核→打款，余额/流水/通知逐项核对；退款冲减用例；三端冒烟；缺陷清单归零 |
| `T-1215-06`（可选，P2） | 待定 | P2 | 05 | 平台资金月报导出、提现账户管理、SLA 阈值配置化、买家端通知（若二期） |

## 8. 风险与规避

1. **退款与已打款结算冲突**：REVERSED 佣金不能逆向改已入账余额为正 → 走负向 `REFUND_ADJUST` 流水 + 下期 `adjustment_amount`；验收必须覆盖「打款后全额退款」。
2. **重复结算/重复提现**：结算单 `uk_merchant_period` + 明细 `uk_commission_record`；提现同商家同时仅 1 笔 PENDING 校验 + `apply_no` 唯一；余额变动条件 UPDATE 防并发扣成负数。
3. **权限漏配**：平台新接口必须在 `ApiPermissionService` 配规则，否则默认 `platform:route:unmapped` 403；新菜单必须同步 `platform_role_menu` 授权，否则 WB 角色矩阵页看不到。
4. **历史数据初始化**：存量 163 条 SETTLED 需聚合入账（否则商家余额为 0 但历史有已结算记录，对账不平）；脚本幂等可重跑。
5. **金额精度**：统一 `DECIMAL(12,2)` + `HALF_UP`；比率 `DECIMAL(5,4)`；前端展示两位小数。
6. **演示边界**：打款为人工确认状态流转，不接真实银行；不对公账户校验收款信息真实性；文档与 UI 均需明示「模拟打款」。

## 9. 兼容与迁移

- 现有 `commission_record` 字段与单条 settle 接口保留；新增字段有默认 NULL，不影响旧查询。
- 旧 `REFUND` 流程（`RefundService`）在 T-1215-02 中补写「已 SETTLED → 生成 REFUND_ADJUST 流水」钩子；未结（PENDING）保持 CANCELLED。
- 新表全部 `IF NOT EXISTS` 风格迁移，兼容已初始化库（`db/v2_fund.sql` 通过 `docker/mysql-init` 或启动 Flyway 风格脚本执行；本项目沿用 `db/v2_*.sql` + 手工/初始化执行方式，需同步 `01-schema.sh`）。
- `docs/openapi-all.json`、`docs/api-v1.md`、三份 readme 同步更新。

## 10. 已确认决策（2026-12-15 用户拍板）

1. **可结算时点**：新增「发货后 T+7 自动确认收货」定时任务（买家未手动确认时自动完成），确认收货/订单完成后可结算；账期默认自然周。
2. **打款方式**：平台人工「确认打款 + 凭证号/备注」（演示环境模拟打款，不接真实银行/微信，不做打款清单导出）。
3. **通知范围**：站内通知本期覆盖 **买家 + 商家 + 平台三端**；短信/邮件/WebSocket 推送放二期。
4. **旧单条 settle 接口**：**直接废弃**（删除 `POST /api/platform/commission-records/{id}/settle` 及 `CommissionService#settle`，结算只走结算单；平台佣金页移除单条结算入口）。
