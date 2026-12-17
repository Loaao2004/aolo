import fs from 'node:fs';
import path from 'node:path';
import { config } from './config.mjs';

/**
 * T-1215 资金闭环回归：
 *   商家资金总览/结算单/导出 → 提现申请/驳回/通过/打款 → 真实下单支付发货确认收货
 *   → 平台生成结算单/驳回/重新生成/通过/打款入账 → 售后退款冲减已结算佣金
 *   → 站内通知已读 → SLA 字段 → 权限（员工不可提现/跨商家不可见/旧 settle 接口已下线）。
 * 注意：脚本会写入测试订单/结算单/余额变动，本地跑完后可用 scripts/sync-local-db.ps1 还原演示基线。
 */
const reportPath = process.env.AOLO_FUNDS_REPORT ?? '.tmp/funds-report.json';
const results = [];

async function call(method, urlPath, { token, body, raw } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const response = await fetch(`${config.baseUrl}${urlPath}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  if (raw) {
    const buffer = Buffer.from(await response.arrayBuffer());
    return { status: response.status, buffer, headers: response.headers, json: null };
  }
  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status: response.status, json, headers: response.headers };
}

async function login(portal, username, password) {
  const result = await call('POST', `/api/${portal}/auth/login`, { body: { username, password } });
  if (result.json?.code !== 200 || !result.json?.data?.token) {
    throw new Error(`login ${portal}/${username} failed: ${JSON.stringify(result.json).slice(0, 200)}`);
  }
  return result.json.data.token;
}

function ok(result, label) {
  if (result.status !== 200 || result.json?.code !== 200) {
    throw new Error(`${label}: HTTP ${result.status} code ${result.json?.code} msg=${result.json?.msg}`);
  }
  return result.json.data;
}

function assert(condition, message) {
  if (!condition) throw new Error(message);
}

/**
 * Phase 3.2 起通知经 Outbox → Redis Stream → notify 异步落库（最终一致，通常 <300ms），
 * 通知断言需轮询等待收敛后再校验。
 */
async function waitFor(check, timeoutMs = 4000, label = '等待通知事件收敛超时') {
  const deadline = Date.now() + timeoutMs;
  let lastError;
  while (Date.now() < deadline) {
    try {
      const value = await check();
      if (value) return value;
    } catch (e) {
      lastError = e;
    }
    await new Promise((resolve) => setTimeout(resolve, 100));
  }
  throw new Error(lastError ? `${label}: ${lastError.message}` : label);
}

async function run(name, fn) {
  const start = Date.now();
  try {
    const detail = await fn();
    results.push({ name, passed: true, detail, durationMs: Date.now() - start });
    console.log(`[PASS] ${name}${detail ? `: ${detail}` : ''}`);
  } catch (error) {
    results.push({ name, passed: false, detail: error?.message ?? String(error), durationMs: Date.now() - start });
    console.log(`[FAIL] ${name}: ${error?.message ?? error}`);
  }
}

function pad(n) {
  return String(n).padStart(2, '0');
}

function isoDate(d) {
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
}

const adminToken = await login('platform', 'admin', 'admin123');
const merchantToken = await login('merchant', 'merchant01', '123456');
const merchant2Token = await login('merchant', 'merchant02', '123456');
const staffToken = await login('merchant', 'sub01', '123456');
const buyerToken = await login('member', 'wbqa01', '123456');
const runId = Date.now().toString(36);
const today = isoDate(new Date());
const ctx = {};

await run('商家资金总览字段完整且历史已结算已入账', async () => {
  const data = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview');
  assert(typeof data.availableAmount === 'number', 'availableAmount 缺失');
  assert(data.availableAmount > 0, `availableAmount=${data.availableAmount}`);
  assert(data.totalIncome >= data.availableAmount, `totalIncome=${data.totalIncome}`);
  for (const key of ['frozenAmount', 'pendingSettlementAmount', 'totalWithdrawn', 'monthIncome']) {
    assert(typeof data[key] === 'number', `${key} 缺失`);
  }
  ctx.beforeOverview = data;
  return `available=${data.availableAmount}, frozen=${data.frozenAmount}, pending=${data.pendingSettlementAmount}`;
});

await run('商家结算单列表/详情含历史已打款单', async () => {
  const page = ok(await call('GET', '/api/merchant/settlements?pageNum=1&pageSize=5', { token: merchantToken }), 'settlements');
  assert(Array.isArray(page.list) && page.list.length > 0, '无结算单');
  const paid = page.list.find((row) => row.status === 'PAID');
  assert(!!paid, '缺少历史 PAID 结算单');
  const detail = ok(await call('GET', `/api/merchant/settlements/${paid.id}`, { token: merchantToken }), 'detail');
  assert(Array.isArray(detail.items) && detail.items.length > 0, '明细为空');
  assert(!!detail.merchantName, '缺少商家名');
  ctx.historyBillId = paid.id;
  return `bill=${paid.billNo}, items=${detail.items.length}`;
});

await run('商家对账单 xlsx 导出', async () => {
  const result = await call('GET', `/api/merchant/settlements/export?periodStart=2026-01-01&periodEnd=2026-12-31`, {
    token: merchantToken,
    raw: true,
  });
  assert(result.status === 200, `HTTP ${result.status}`);
  assert(String(result.headers.get('content-type')).includes('spreadsheetml'), `content-type=${result.headers.get('content-type')}`);
  assert(result.buffer.length > 1000, `size=${result.buffer.length}`);
  assert(result.buffer.slice(0, 2).toString() === 'PK', '不是合法 xlsx');
  return `bytes=${result.buffer.length}`;
});

await run('提现申请 → 平台驳回 → 余额/流水/通知回滚', async () => {
  const before = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview before');
  const applyId = ok(await call('POST', '/api/merchant/withdrawals', {
    token: merchantToken,
    body: { amount: 10.00, accountName: '极客数码', accountNo: '6222000011112222', bankName: '招商银行' },
  }), 'apply');
  assert(typeof applyId === 'number', `applyId=${applyId}`);
  const frozen = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview frozen');
  assert(Math.abs(frozen.availableAmount - (before.availableAmount - 10)) < 0.001,
    `available ${before.availableAmount} -> ${frozen.availableAmount}`);
  assert(Math.abs(frozen.frozenAmount - (before.frozenAmount + 10)) < 0.001, `frozen=${frozen.frozenAmount}`);

  const duplicate = await call('POST', '/api/merchant/withdrawals', {
    token: merchantToken,
    body: { amount: 5, accountName: 'a', accountNo: '1', bankName: 'b' },
  });
  assert(duplicate.json?.code === 409, `重复申请应 409，实际 ${duplicate.json?.code}`);

  const platformPending = ok(await call('GET', '/api/platform/withdrawals?status=PENDING&pageNum=1&pageSize=10', {
    token: adminToken,
  }), 'platform withdrawals');
  const row = platformPending.list.find((item) => item.id === applyId);
  assert(!!row, '平台列表缺少新申请');
  assert(!!row.merchantName, '平台列表缺少商家名');

  ok(await call('POST', `/api/platform/withdrawals/${applyId}/audit`, {
    token: adminToken,
    body: { action: 'REJECT', remark: '测试驳回：账户信息不完整' },
  }), 'reject');

  const after = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview after');
  assert(Math.abs(after.availableAmount - before.availableAmount) < 0.001, `available 未回滚: ${after.availableAmount}`);
  assert(Math.abs(after.frozenAmount - before.frozenAmount) < 0.001, `frozen 未回滚: ${after.frozenAmount}`);

  const logs = ok(await call('GET', '/api/merchant/finance/logs?pageNum=1&pageSize=20', { token: merchantToken }), 'logs');
  const types = logs.list.map((item) => item.type);
  assert(types.includes('WITHDRAW_APPLY') && types.includes('WITHDRAW_REJECT'), `流水类型=${types.join(',')}`);

  const rejected = await waitFor(async () => {
    const notifications = ok(await call('GET', '/api/merchant/notifications?pageNum=1&pageSize=20', { token: merchantToken }), 'notifs');
    return notifications.list.find((item) => item.type === 'WITHDRAW_REJECTED' && !item.readFlag) ?? null;
  }, 4000, '缺少提现驳回通知');
  const unreadBefore = ok(await call('GET', '/api/merchant/notifications/unread-count', { token: merchantToken }), 'unread');
  assert(unreadBefore > 0, `unread=${unreadBefore}`);
  ok(await call('POST', `/api/merchant/notifications/${rejected.id}/read`, { token: merchantToken }), 'mark read');
  await waitFor(async () => {
    const unreadAfter = ok(await call('GET', '/api/merchant/notifications/unread-count', { token: merchantToken }), 'unread2');
    return unreadAfter === unreadBefore - 1;
  }, 2000, `unread 未按预期从 ${unreadBefore} 减 1`);
  return `applyId=${applyId}`;
});

await run('提现申请 → 审核通过 → 确认打款 → 累计提现增加', async () => {
  const before = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview before');
  const applyId = ok(await call('POST', '/api/merchant/withdrawals', {
    token: merchantToken,
    body: { amount: 20.00, accountName: '极客数码', accountNo: '6222000011112222', bankName: '招商银行' },
  }), 'apply2');
  ok(await call('POST', `/api/platform/withdrawals/${applyId}/audit`, {
    token: adminToken,
    body: { action: 'APPROVE', remark: '资料齐全' },
  }), 'approve');
  const approved = ok(await call('GET', `/api/merchant/withdrawals/${applyId}`, { token: merchantToken }), 'detail');
  assert(approved.status === 'APPROVED', `status=${approved.status}`);
  ok(await call('POST', `/api/platform/withdrawals/${applyId}/pay`, {
    token: adminToken,
    body: { voucherNo: `WD-PAY-${runId}`, remark: '模拟打款' },
  }), 'pay');
  const after = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview after');
  assert(Math.abs(after.availableAmount - (before.availableAmount - 20)) < 0.001, `available ${after.availableAmount}`);
  assert(Math.abs(after.frozenAmount - before.frozenAmount) < 0.001, `frozen=${after.frozenAmount}`);
  assert(Math.abs(after.totalWithdrawn - (before.totalWithdrawn + 20)) < 0.001, `totalWithdrawn=${after.totalWithdrawn}`);
  const logs = ok(await call('GET', '/api/merchant/finance/logs?type=WITHDRAW_PAID&pageNum=1&pageSize=5', { token: merchantToken }), 'logs2');
  assert(logs.list.some((item) => item.refNo === approved.applyNo), '缺少 WITHDRAW_PAID 流水');
  return `applyNo=${approved.applyNo}`;
});

await run('员工子账号不可申请提现（403）', async () => {
  const response = await call('POST', '/api/merchant/withdrawals', {
    token: staffToken,
    body: { amount: 10, accountName: 'a', accountNo: '1', bankName: 'b' },
  });
  assert(response.status === 403, `HTTP ${response.status}`);
});

await run('真实订单：下单→支付→发货→确认收货→佣金 PENDING', async () => {
  // 清空购物车后加入测试 SKU
  const cart = ok(await call('GET', '/api/member/cart', { token: buyerToken }), 'cart');
  for (const store of cart.stores ?? []) {
    for (const item of store.items ?? []) {
      await call('DELETE', `/api/member/cart/items/${item.id}`, { token: buyerToken });
    }
  }
  const added = ok(await call('POST', '/api/member/cart/items', {
    token: buyerToken,
    body: { skuId: config.trade.skuId, quantity: 1 },
  }), 'add cart');
  const cartItemId = added.cartItemId ?? added.itemId ?? added.id;
  ok(await call('PUT', `/api/member/cart/items/${cartItemId}`, {
    token: buyerToken,
    body: { quantity: 1, checked: true },
  }), 'check cart');
  const addresses = ok(await call('GET', '/api/member/addresses', { token: buyerToken }), 'addresses');
  const addressId = addresses.find((item) => item.isDefault)?.id ?? addresses[0]?.id;
  const order = ok(await call('POST', '/api/member/orders', {
    token: buyerToken,
    body: { requestId: `fund-${runId}`, addressId, remark: 'fund-test' },
  }), 'order');
  ok(await call('POST', `/api/member/orders/${order.orderNo}/pay`, { token: buyerToken }), 'pay');
  const detail = ok(await call('GET', `/api/member/orders/${order.orderNo}`, { token: buyerToken }), 'detail');
  const sub = detail.subs?.[0];
  assert(!!sub?.subOrderNo, '缺少子订单');
  const itemId = sub.items?.[0]?.id;
  assert(!!itemId, '缺少订单项');
  ok(await call('POST', `/api/merchant/orders/${sub.subOrderNo}/ship`, {
    token: merchantToken,
    body: { logisticsCompany: '顺丰速运', logisticsNo: `SF${runId}` },
  }), 'ship');
  ok(await call('POST', `/api/member/orders/${order.orderNo}/subs/${sub.subOrderNo}/confirm`, { token: buyerToken }), 'confirm');
  ctx.order = { orderNo: order.orderNo, subOrderNo: sub.subOrderNo, itemId, payAmount: order.payAmount ?? detail.payAmount };
  return `order=${order.orderNo}, sub=${sub.subOrderNo}`;
});

await run('生成结算单 → 驳回回退 → 重新生成 → 审核通过 → 打款入账', async () => {
  const { subOrderNo } = ctx.order;
  const first = ok(await call('POST', '/api/platform/settlements/generate', {
    token: adminToken,
    body: { periodStart: today, periodEnd: today },
  }), 'generate1');
  assert(first >= 1, `首次生成数量=${first}`);

  const list = ok(await call('GET', `/api/platform/settlements?status=PENDING_AUDIT&merchantId=1&periodStart=${today}&periodEnd=${today}&pageNum=1&pageSize=20`, {
    token: adminToken,
  }), 'bills');
  const bill = list.list.find((row) => row.merchantId === 1);
  assert(!!bill, '未找到 merchant01 的结算单');
  const detail = ok(await call('GET', `/api/platform/settlements/${bill.id}`, { token: adminToken }), 'bill detail');
  const item = detail.items.find((row) => row.orderSubNo === subOrderNo);
  assert(!!item, '结算单明细缺少测试子订单');
  assert(item.settlementAmount > 0 && item.orderAmount > item.commissionAmount, `金额异常: ${JSON.stringify(item)}`);
  ctx.billId = bill.id;
  ctx.billNo = bill.billNo;
  ctx.item = item;

  // 幂等：同账期重复生成返回 0
  const again = ok(await call('POST', '/api/platform/settlements/generate', {
    token: adminToken,
    body: { periodStart: today, periodEnd: today },
  }), 'generate-dup');
  assert(again === 0, `重复生成应返回 0，实际 ${again}`);

  // 驳回 → 佣金记录回退 PENDING
  ok(await call('POST', `/api/platform/settlements/${bill.id}/audit`, {
    token: adminToken,
    body: { action: 'REJECT', remark: '测试驳回' },
  }), 'reject bill');
  const rejectedDetail = ok(await call('GET', `/api/platform/settlements/${bill.id}`, { token: adminToken }), 'rejected detail');
  assert(rejectedDetail.status === 'REJECTED', `status=${rejectedDetail.status}`);
  const recordsAfterReject = ok(await call('GET', `/api/platform/commission-records?status=PENDING&merchantId=1&pageNum=1&pageSize=200`, {
    token: adminToken,
  }), 'commission records');
  const back = recordsAfterReject.list.find((row) => row.id === item.commissionRecordId);
  assert(!!back, '驳回后佣金记录未回到 PENDING');

  // 重新生成同账期 → 通过 → 打款
  const regenerated = ok(await call('POST', '/api/platform/settlements/generate', {
    token: adminToken,
    body: { periodStart: today, periodEnd: today },
  }), 'regenerate');
  assert(regenerated >= 1, `重新生成数量=${regenerated}`);
  const list2 = ok(await call('GET', `/api/platform/settlements?status=PENDING_AUDIT&merchantId=1&periodStart=${today}&periodEnd=${today}&pageNum=1&pageSize=20`, {
    token: adminToken,
  }), 'bills2');
  const bill2 = list2.list.find((row) => row.merchantId === 1);
  assert(!!bill2 && bill2.id !== bill.id, '重新生成未创建新结算单');
  const detail2 = ok(await call('GET', `/api/platform/settlements/${bill2.id}`, { token: adminToken }), 'detail2');
  ctx.bill = bill2;
  ctx.item2 = detail2.items.find((row) => row.orderSubNo === subOrderNo);
  assert(!!ctx.item2, '新结算单缺少测试明细');

  ok(await call('POST', `/api/platform/settlements/${bill2.id}/audit`, {
    token: adminToken,
    body: { action: 'APPROVE', remark: '确认无误' },
  }), 'approve bill');
  const before = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview before pay');
  ok(await call('POST', `/api/platform/settlements/${bill2.id}/pay`, {
    token: adminToken,
    body: { voucherNo: `STL-PAY-${runId}`, remark: '模拟打款' },
  }), 'pay bill');
  const after = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview after pay');
  const paid = ok(await call('GET', `/api/platform/settlements/${bill2.id}`, { token: adminToken }), 'paid detail');
  assert(paid.status === 'PAID', `bill status=${paid.status}`);
  assert(Math.abs(after.availableAmount - before.availableAmount - paid.payableAmount) < 0.01,
    `余额 ${before.availableAmount} -> ${after.availableAmount}, payable=${paid.payableAmount}`);
  assert(Math.abs(after.totalIncome - before.totalIncome - paid.payableAmount) < 0.01, `totalIncome=${after.totalIncome}`);
  ctx.payable = paid.payableAmount;
  const records = ok(await call('GET', `/api/platform/commission-records?status=SETTLED&merchantId=1&pageNum=1&pageSize=200`, {
    token: adminToken,
  }), 'settled records');
  assert(records.list.some((row) => row.id === ctx.item2.commissionRecordId), '佣金记录未置 SETTLED');
  return `bill=${bill2.billNo}, payable=${paid.payableAmount}`;
});

await run('商家不可查看他人结算单（404）', async () => {
  const response = await call('GET', `/api/merchant/settlements/${ctx.billId}`, { token: merchant2Token });
  assert(response.json?.code === 404 || response.status === 404, `expected 404, got ${response.status}/${response.json?.code}`);
});

await run('打款后售后退款：佣金 REVERSED + 余额冲减 REFUND_ADJUST', async () => {
  const { subOrderNo, itemId } = ctx.order;
  const before = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview before refund');
  const apply = ok(await call('POST', '/api/member/after-sales', {
    token: buyerToken,
    body: {
      subOrderNo,
      type: 'REFUND_ONLY',
      reason: '资金闭环回归退款',
      description: 'payout-refund reversal test',
      items: [{ orderItemId: itemId, quantity: 1 }],
    },
  }), 'apply after-sale');
  ok(await call('POST', `/api/merchant/after-sales/${apply.afterSaleNo}/approve`, {
    token: merchantToken,
    body: { remark: '同意退款' },
  }), 'approve after-sale');
  ctx.refundAfterSaleNo = apply.afterSaleNo;
  const after = ok(await call('GET', '/api/merchant/finance/overview', { token: merchantToken }), 'overview after refund');
  const expectedDeduct = ctx.item2.settlementAmount;
  assert(Math.abs((before.availableAmount - after.availableAmount) - expectedDeduct) < 0.01,
    `冲减 ${before.availableAmount} -> ${after.availableAmount}, expected=${expectedDeduct}`);
  const logs = ok(await call('GET', '/api/merchant/finance/logs?type=REFUND_ADJUST&pageNum=1&pageSize=5', { token: merchantToken }), 'refund logs');
  assert(logs.list.length > 0, '缺少 REFUND_ADJUST 流水');
  const reversed = ok(await call('GET', `/api/platform/commission-records?status=REVERSED&merchantId=1&pageNum=1&pageSize=50`, {
    token: adminToken,
  }), 'reversed records');
  assert(reversed.list.some((row) => row.id === ctx.item2.commissionRecordId), '佣金记录未 REVERSED');
  return `afterSale=${apply.afterSaleNo}, deduct=${expectedDeduct}`;
});

await run('买家售后通知 + 全部已读', async () => {
  await waitFor(async () => {
    const page = ok(await call('GET', '/api/member/notifications?pageNum=1&pageSize=50', { token: buyerToken }), 'member notifs wait');
    return page.list.some((item) => item.type === 'AFTER_SALE_AUDIT'
      && (!ctx.refundAfterSaleNo || item.bizNo === ctx.refundAfterSaleNo)
      && !item.readFlag);
  }, 4000, '缺少售后审核通知');
  const unread = ok(await call('GET', '/api/member/notifications/unread-count', { token: buyerToken }), 'member unread');
  assert(unread > 0, `unread=${unread}`);
  const page = ok(await call('GET', '/api/member/notifications?unreadOnly=true&pageNum=1&pageSize=20', { token: buyerToken }), 'member notifs');
  assert(page.list.some((item) => item.type === 'AFTER_SALE_AUDIT'), '缺少售后审核通知');
  ok(await call('POST', '/api/member/notifications/read-all', { token: buyerToken }), 'read all');
  await waitFor(async () => {
    const after = ok(await call('GET', '/api/member/notifications/unread-count', { token: buyerToken }), 'member unread2');
    return after === 0;
  }, 2000, 'read-all 后 unread 未归零');
});

await run('售后列表/详情返回 SLA 字段（slaLevel/pendingHours）', async () => {
  const list = ok(await call('GET', '/api/platform/after-sales?pageNum=1&pageSize=10', { token: adminToken }), 'platform after-sales');
  assert(Array.isArray(list.list) && list.list.length > 0, '列表为空');
  for (const row of list.list) {
    assert(typeof row.slaLevel === 'string', `slaLevel 缺失: ${row.afterSaleNo}`);
    assert(['NORMAL', 'WARN', 'OVERDUE'].includes(row.slaLevel), `slaLevel=${row.slaLevel}`);
    assert(Object.prototype.hasOwnProperty.call(row, 'pendingHours'), 'pendingHours 字段缺失');
  }
  const withHours = list.list.find((row) => row.pendingHours !== null && row.pendingHours !== undefined);
  assert(!!withHours, '未出现待处理/待裁决的 SLA 样本');
  const detail = ok(await call('GET', `/api/platform/after-sales/${withHours.afterSaleNo}`, { token: adminToken }), 'detail');
  assert(detail.slaLevel === withHours.slaLevel, '详情与列表 slaLevel 不一致');
  return `sample=${withHours.afterSaleNo}:${withHours.slaLevel}@${withHours.pendingHours}h`;
});

await run('旧单条佣金 settle 接口已下线', async () => {
  const response = await call('POST', '/api/platform/commission-records/1/settle', { token: adminToken });
  assert(response.status === 404 || response.status === 405 || response.json?.code === 404,
    `expected 404, got HTTP ${response.status} code ${response.json?.code}`);
});

await run('平台新菜单/资金总览可用', async () => {
  const menus = ok(await call('GET', '/api/platform/rbac/menus/mine', { token: adminToken }), 'menus');
  const keys = menus.map((row) => row.menuKey ?? row.menu_key ?? row.key);
  assert(keys.includes('settlements') && keys.includes('withdrawals'), `菜单=${keys.join(',')}`);
  const overview = ok(await call('GET', '/api/platform/finance/overview', { token: adminToken }), 'platform overview');
  for (const key of ['pendingSettlementCount', 'pendingWithdrawalCount', 'monthCommissionIncome', 'pendingCommissionAmount', 'paidOutAmount']) {
    assert(Object.prototype.hasOwnProperty.call(overview, key), `缺字段 ${key}`);
  }
  return `menus=${keys.length}`;
});

const failed = results.filter((item) => !item.passed);
const report = {
  startedAt: new Date().toISOString(),
  baseUrl: config.baseUrl,
  summary: { total: results.length, passed: results.length - failed.length, failed: failed.length },
  results,
};
const reportFile = path.resolve(reportPath);
fs.mkdirSync(path.dirname(reportFile), { recursive: true });
fs.writeFileSync(reportFile, JSON.stringify(report, null, 2), 'utf8');
console.log(`Funds suite: ${report.summary.passed} passed, ${failed.length} failed`);
console.log(`Report: ${reportFile}`);
if (failed.length > 0) {
  process.exitCode = 1;
}
