import fs from 'node:fs';
import path from 'node:path';
import { performance } from 'node:perf_hooks';
import { config } from './config.mjs';

/**
 * 场景化压测：
 *   AOLO_LOAD_SCENARIO=public|dashboard|checkout
 *   AOLO_LOAD_REQUESTS / AOLO_LOAD_CONCURRENCY / AOLO_LOAD_MAX_P95_MS / AOLO_LOAD_REPORT
 */
const scenario = process.env.AOLO_LOAD_SCENARIO ?? 'public';
const defaults = { public: 200, dashboard: 100, checkout: 10 };
const totalRequests = Math.max(1, Number(process.env.AOLO_LOAD_REQUESTS ?? defaults[scenario] ?? 100));
const concurrency = Math.max(1, Number(process.env.AOLO_LOAD_CONCURRENCY ?? (scenario === 'checkout' ? 1 : 20)));
const reportPath = process.env.AOLO_LOAD_REPORT ?? '.tmp/load-report.json';
const maxP95 = Number(process.env.AOLO_LOAD_MAX_P95_MS ?? 0);
const runId = Date.now().toString(36);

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

async function loginAs(portal, username, password) {
  const result = await call('POST', `/api/${portal}/auth/login`, { body: { username, password } });
  if (result.json?.code !== 200 || !result.json?.data?.token) {
    throw new Error(`login ${portal}/${username} failed: HTTP ${result.status} ${JSON.stringify(result.json).slice(0, 200)}`);
  }
  return result.json.data.token;
}

function expectOk(result, label) {
  if (result.status !== 200 || result.json?.code !== 200) {
    throw new Error(`${label}: HTTP ${result.status} code ${result.json?.code} ${JSON.stringify(result.json).slice(0, 200)}`);
  }
  return result.json.data;
}

async function buildTasks() {
  if (scenario === 'dashboard') {
    const [admin, merchant, buyer] = await Promise.all([
      loginAs('platform', 'admin', 'admin123'),
      loginAs('merchant', 'merchant01', '123456'),
      loginAs('member', 'buyer01', '123456'),
    ]);
    return [
      { label: 'platform dashboard', path: '/api/platform/dashboard/overview', token: admin },
      { label: 'platform category-share', path: '/api/platform/dashboard/category-share?range=7d', token: admin },
      { label: 'merchant dashboard', path: '/api/merchant/dashboard/overview', token: merchant },
      { label: 'merchant orders', path: '/api/merchant/orders?pageNum=1&pageSize=10', token: merchant },
      { label: 'member orders', path: '/api/member/orders?pageNum=1&pageSize=10', token: buyer },
    ];
  }
  if (scenario === 'checkout') {
    const token = await loginAs('member', 'wbqa01', '123456');
    const addresses = expectOk(await call('GET', '/api/member/addresses', { token }), 'addresses');
    const addressId = addresses.find((item) => item.isDefault)?.id ?? addresses[0]?.id;
    if (!addressId) throw new Error('wbqa01 缺少收货地址');
    return { token, addressId };
  }
  return [
    { label: 'health', path: '/api/public/health' },
    { label: 'home', path: '/api/public/home' },
    { label: 'categories tree', path: '/api/public/categories/tree' },
    { label: 'products list', path: '/api/public/products?pageNum=1&pageSize=10&sort=latest' },
    { label: 'product detail', path: '/api/public/products/1' },
  ];
}

// 结算链路：加购 → 下单 → 取消（每轮完整闭环，测单笔下单耗时）
async function runCheckoutOnce(setup, index) {
  const { token, addressId } = setup;
  const added = expectOk(
    await call('POST', '/api/member/cart/items', { token, body: { skuId: config.trade.skuId, quantity: 1 } }),
    'add cart',
  );
  const cartItemId = added.cartItemId ?? added.itemId ?? added.id;
  if (cartItemId) {
    expectOk(
      await call('PUT', `/api/member/cart/items/${cartItemId}`, { token, body: { quantity: 1, checked: true } }),
      'check cart',
    );
  }
  const order = expectOk(
    await call('POST', '/api/member/orders', {
      token,
      body: { requestId: `load-ck-${runId}-${index}`, addressId, remark: 'load-checkout' },
    }),
    'create order',
  );
  expectOk(await call('POST', `/api/member/orders/${order.orderNo}/cancel`, { token }), 'cancel order');
  return order.orderNo;
}

const durations = [];
const errorMessages = [];
let errors = 0;
let nextIndex = 0;
let setup = null;

const startedAt = new Date();
const begin = performance.now();
let totalCount = totalRequests;

if (scenario === 'checkout') {
  setup = await buildTasks();
  totalCount = totalRequests;
  const workers = Array.from({ length: concurrency }, () => (async () => {
    while (true) {
      const index = nextIndex++;
      if (index >= totalCount) return;
      const start = performance.now();
      try {
        await runCheckoutOnce(setup, index);
      } catch (error) {
        errors++;
        if (errorMessages.length < 5) errorMessages.push(error?.message ?? String(error));
      } finally {
        durations.push(performance.now() - start);
      }
    }
  })());
  await Promise.all(workers);
} else {
  const tasks = await buildTasks();
  // 预热
  for (const task of tasks) {
    try {
      await call('GET', task.path, { token: task.token });
    } catch {
      // 预热失败留给正式统计
    }
  }
  const workers = Array.from({ length: concurrency }, () => (async () => {
    while (true) {
      const index = nextIndex++;
      if (index >= totalCount) return;
      const task = tasks[index % tasks.length];
      const start = performance.now();
      try {
        const result = await call('GET', task.path, { token: task.token });
        const bizCode = result.json?.code;
        if (result.status !== 200 || (bizCode !== undefined && bizCode !== 200)) {
          errors++;
          if (errorMessages.length < 5) {
            errorMessages.push(`${task.label}: HTTP ${result.status} code ${result.json?.code}`);
          }
        }
      } catch (error) {
        errors++;
        if (errorMessages.length < 5) errorMessages.push(`${task.label}: ${error?.message ?? error}`);
      } finally {
        durations.push(performance.now() - start);
      }
    }
  })());
  await Promise.all(workers);
}

const durationMs = performance.now() - begin;
durations.sort((a, b) => a - b);
const percentile = (ratio) => {
  if (durations.length === 0) return 0;
  const index = Math.min(durations.length - 1, Math.floor(ratio * durations.length));
  return Number(durations[index].toFixed(2));
};
const average = durations.length === 0
  ? 0
  : Number((durations.reduce((sum, value) => sum + value, 0) / durations.length).toFixed(2));
const latencyMs = {
  average,
  p50: percentile(0.5),
  p95: percentile(0.95),
  p99: percentile(0.99),
  max: Number((durations.at(-1) ?? 0).toFixed(2)),
};
const passed = errors === 0 && (maxP95 <= 0 || latencyMs.p95 <= maxP95);

const report = {
  scenario,
  startedAt: startedAt.toISOString(),
  baseUrl: config.baseUrl,
  requests: totalCount,
  concurrency,
  durationMs: Number(durationMs.toFixed(2)),
  requestsPerSecond: Number((totalCount / (durationMs / 1000)).toFixed(2)),
  errors,
  errorMessages,
  latencyMs,
  threshold: { maxP95Ms: maxP95 },
  passed,
};

const reportFile = path.resolve(reportPath);
fs.mkdirSync(path.dirname(reportFile), { recursive: true });
fs.writeFileSync(reportFile, JSON.stringify(report, null, 2), 'utf8');

console.log(`Load[${scenario}]: ${totalCount} requests / concurrency ${concurrency}, errors ${errors}`);
console.log(`RPS ${report.requestsPerSecond}, avg ${latencyMs.average}ms, p95 ${latencyMs.p95}ms, p99 ${latencyMs.p99}ms, max ${latencyMs.max}ms`);
console.log(`Report: ${reportFile}`);

if (!passed) {
  process.exitCode = 1;
}
