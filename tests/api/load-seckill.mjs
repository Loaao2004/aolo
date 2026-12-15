import fs from 'node:fs';
import path from 'node:path';
import { performance } from 'node:perf_hooks';
import { config } from './config.mjs';

/**
 * 秒杀并发一致性压测：
 *   创建独立秒杀活动（库存 AOLO_SECKILL_STOCK，默认 5）→ 9 个买家账号并发抢购 →
 *   断言成功数 === 库存、无超卖、每人限购生效 → 取消订单 + 删除活动清理。
 *   AOLO_SECKILL_KEEP=1 时跳过清理；AOLO_SECKILL_REPORT 可改报告路径。
 */
const stock = Math.max(1, Number(process.env.AOLO_SECKILL_STOCK ?? 5));
const perMemberLimit = Math.max(1, Number(process.env.AOLO_SECKILL_LIMIT ?? 1));
const requestsPerMember = Math.max(1, Number(process.env.AOLO_SECKILL_REQUESTS_PER_MEMBER ?? 6));
const keepData = process.env.AOLO_SECKILL_KEEP === '1';
const reportPath = process.env.AOLO_SECKILL_REPORT ?? '.tmp/load-seckill-report.json';
const runId = Date.now().toString(36);

const members = ['buyer01', 'buyer02', 'buyer03', 'buyer04', 'buyer05', 'buyer06', 'buyer07', 'buyer08', 'wbqa01'];

async function call(method, urlPath, { token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const response = await fetch(`${config.baseUrl}${urlPath}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status: response.status, json };
}

function ok(result, label) {
  if (result.status !== 200 || result.json?.code !== 200) {
    throw new Error(`${label}: HTTP ${result.status} ${JSON.stringify(result.json).slice(0, 200)}`);
  }
  return result.json.data;
}

function pad(n) {
  return String(n).padStart(2, '0');
}

function formatDateTime(date) {
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T`
    + `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

function percentile(sorted, ratio) {
  if (sorted.length === 0) return 0;
  const index = Math.min(sorted.length - 1, Math.floor(ratio * sorted.length));
  return Number(sorted[index].toFixed(2));
}

const checks = [];
let activityId = null;
let itemId = null;
let adminToken = '';
const memberTokens = {};
const successes = [];
let report = null;

function check(name, condition, detail) {
  checks.push({ name, passed: !!condition, detail });
  console.log(`[${condition ? 'PASS' : 'FAIL'}] ${name}${detail === undefined ? '' : `: ${detail}`}`);
}

try {
  // 1. 管理员登录 & 选择商品 SKU
  adminToken = ok(await call('POST', '/api/platform/auth/login', {
    body: { username: 'admin', password: 'admin123' },
  }), 'admin login').token;
  const product = ok(await call('GET', '/api/public/products/1'), 'public product 1');
  const sku = (product.skus ?? []).find((item) => item.status === 'NORMAL' || item.stock > 0) ?? product.skus?.[0];
  if (!sku) throw new Error('商品 1 没有可用 SKU');
  const seckillPrice = Number(sku.price ?? product.minPrice ?? 1);

  // 2. 创建独立秒杀活动与商品
  const now = new Date();
  activityId = ok(await call('POST', '/api/platform/seckill/activities', {
    token: adminToken,
    body: {
      name: `LOAD-SECKILL-${runId}`,
      description: '并发超卖验证（load-seckill.mjs 自动创建）',
      startTime: formatDateTime(new Date(now.getTime() - 5 * 60 * 1000)),
      endTime: formatDateTime(new Date(now.getTime() + 60 * 60 * 1000)),
      enabled: true,
    },
  }), 'create activity');
  itemId = ok(await call('POST', `/api/platform/seckill/activities/${activityId}/items`, {
    token: adminToken,
    body: {
      productId: product.id,
      skuId: sku.id,
      seckillPrice,
      seckillStock: stock,
      perMemberLimit,
      sortOrder: 0,
      enabled: true,
    },
  }), 'add item');
  console.log(`Activity=${activityId} Item=${itemId} sku=${sku.id} price=${seckillPrice} stock=${stock} limit=${perMemberLimit}`);

  // 3. 买家登录
  const tokenPairs = await Promise.all(members.map(async (username) => {
    const result = await call('POST', '/api/member/auth/login', { body: { username, password: '123456' } });
    if (result.json?.code === 200 && result.json?.data?.token) {
      return [username, result.json.data.token];
    }
    return [username, null];
  }));
  const activeMembers = tokenPairs.filter(([, token]) => token).map(([name]) => name);
  for (const [name, token] of tokenPairs) {
    if (token) memberTokens[name] = token;
  }
  check('买家账号登录', activeMembers.length >= Math.ceil(stock / perMemberLimit), `ready=${activeMembers.length}`);

  // 4. 并发下单
  const tasks = [];
  activeMembers.forEach((username, memberIndex) => {
    for (let attempt = 0; attempt < requestsPerMember; attempt++) {
      tasks.push({ username, memberIndex, attempt });
    }
  });
  const begin = performance.now();
  const results = await Promise.all(tasks.map(async (task) => {
    const start = performance.now();
    const requestId = `load-sk-${runId}-${task.memberIndex}-${task.attempt}`;
    let result;
    try {
      result = await call('POST', `/api/member/seckill/items/${itemId}/orders`, {
        token: memberTokens[task.username],
        body: { quantity: 1, requestId, remark: 'load-seckill' },
      });
    } catch (error) {
      result = { status: 0, json: { code: -1, msg: error?.message ?? String(error) } };
    }
    const ms = Number((performance.now() - start).toFixed(2));
    return { ...task, requestId, status: result.status, code: result.json?.code, msg: result.json?.msg, orderNo: result.json?.data?.orderNo, ms };
  }));
  const totalMs = performance.now() - begin;

  for (const row of results) {
    if (row.code === 200 && row.orderNo) {
      successes.push(row);
    }
  }
  const failures = results.filter((row) => !(row.code === 200 && row.orderNo));
  const failureGroups = {};
  for (const row of failures) {
    const key = `${row.status}/${row.code}/${row.msg ?? ''}`;
    failureGroups[key] = (failureGroups[key] ?? 0) + 1;
  }

  // 5. 平台侧核对库存与已售
  const detail = ok(await call('GET', `/api/platform/seckill/activities/${activityId}`, { token: adminToken }), 'activity detail');
  const item = (detail.items ?? []).find((row) => row.id === itemId);
  const soldCount = item?.soldCount ?? -1;
  const remainingStock = item?.remainingStock ?? -1;
  const uniqueOrderNos = new Set(successes.map((row) => row.orderNo));
  const successByMember = {};
  for (const row of successes) {
    successByMember[row.username] = (successByMember[row.username] ?? 0) + 1;
  }
  const maxPerMember = Math.max(0, ...Object.values(successByMember));

  check('成功订单数等于秒杀库存', successes.length === stock, `success=${successes.length} stock=${stock}`);
  check('无重复订单号', uniqueOrderNos.size === successes.length, `unique=${uniqueOrderNos.size}`);
  check('平台已售数量等于库存', soldCount === stock, `soldCount=${soldCount}`);
  check('剩余秒杀库存为 0 且非负', remainingStock === 0, `remainingStock=${remainingStock}`);
  check('每人限购生效', maxPerMember <= perMemberLimit, `maxPerMember=${maxPerMember} limit=${perMemberLimit}`);
  check('失败请求均为业务冲突(409)', failures.every((row) => row.code === 409), JSON.stringify(failureGroups));

  const sorted = results.map((row) => row.ms).sort((a, b) => a - b);
  const durationSec = totalMs / 1000;
  const summary = {
    success: successes.length,
    stock,
    failures: failures.length,
    failureGroups,
    rps: Number((results.length / durationSec).toFixed(2)),
    durationMs: Number(totalMs.toFixed(2)),
    latencyMs: {
      average: Number((sorted.reduce((sum, v) => sum + v, 0) / Math.max(sorted.length, 1)).toFixed(2)),
      p50: percentile(sorted, 0.5),
      p95: percentile(sorted, 0.95),
      p99: percentile(sorted, 0.99),
      max: Number((sorted.at(-1) ?? 0).toFixed(2)),
    },
  };
  console.log(`Seckill concurrency: ${results.length} requests across ${activeMembers.length} members, success=${successes.length}, RPS=${summary.rps}, P95=${summary.latencyMs.p95}ms`);
  console.log(`Failure groups: ${JSON.stringify(failureGroups)}`);

  report = {
    startedAt: now.toISOString(),
    baseUrl: config.baseUrl,
    activityId,
    itemId,
    skuId: sku.id,
    stock,
    perMemberLimit,
    requestsPerMember,
    members: activeMembers,
    summary,
    checks,
    passed: checks.every((row) => row.passed),
    leftoverOrders: successes.map((row) => row.orderNo),
  };
} catch (error) {
  console.error(`ERROR: ${error?.message ?? error}`);
  report = { startedAt: new Date().toISOString(), baseUrl: config.baseUrl, error: String(error?.message ?? error), checks, passed: false };
} finally {
  if (!keepData && activityId) {
    console.log('清理中：取消成功订单并删除测试活动...');
    for (const row of successes) {
      const result = await call('POST', `/api/member/orders/${row.orderNo}/cancel`, { token: memberTokens[row.username] });
      if (result.json?.code !== 200) {
        console.warn(`  cancel ${row.orderNo} failed: ${JSON.stringify(result.json).slice(0, 120)}`);
      }
    }
    if (itemId) {
      const deleted = await call('DELETE', `/api/platform/seckill/items/${itemId}`, { token: adminToken });
      console.log(`  delete item ${itemId}: code=${deleted.json?.code}`);
    }
    const deletedActivity = await call('DELETE', `/api/platform/seckill/activities/${activityId}`, { token: adminToken });
    console.log(`  delete activity ${activityId}: code=${deletedActivity.json?.code}`);
    console.log('提示：已取消的秒杀记录与 CLOSED 测试订单保留，可按 docs/perf-report.md 的清理 SQL 删除。');
  }
}

const reportFile = path.resolve(reportPath);
fs.mkdirSync(path.dirname(reportFile), { recursive: true });
fs.writeFileSync(reportFile, JSON.stringify(report, null, 2), 'utf8');
console.log(`Report: ${reportFile}`);
if (!report?.passed) {
  process.exitCode = 1;
}
