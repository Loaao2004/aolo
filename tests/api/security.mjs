import fs from 'node:fs';
import path from 'node:path';
import { config } from './config.mjs';

/**
 * 安全回归：跨端 Token 隔离、越权访问、接口限流、上传内容校验。
 * AOLO_BASE_URL 可指向本地/CI 后端；报告默认 .tmp/security-report.json。
 */
const reportPath = process.env.AOLO_SECURITY_REPORT ?? '.tmp/security-report.json';
const results = [];

async function call(method, urlPath, { token, body, headers: extraHeaders } = {}) {
  const headers = { ...(extraHeaders ?? {}) };
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined && !(body instanceof FormData)) headers['Content-Type'] = 'application/json';
  const response = await fetch(`${config.baseUrl}${urlPath}`, {
    method,
    headers,
    body: body === undefined ? undefined : body instanceof FormData ? body : JSON.stringify(body),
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
  return { status: response.status, json, headers: response.headers };
}

async function login(portal, username, password) {
  const result = await call('POST', `/api/${portal}/auth/login`, { body: { username, password } });
  if (result.json?.code !== 200 || !result.json?.data?.token) {
    throw new Error(`login ${portal}/${username} failed: ${JSON.stringify(result.json).slice(0, 200)}`);
  }
  return result.json.data.token;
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

function assert(condition, message) {
  if (!condition) throw new Error(message);
}

const adminToken = await login('platform', 'admin', 'admin123');
const merchantToken = await login('merchant', 'merchant01', '123456');
const merchant2Token = await login('merchant', 'merchant02', '123456');
const staffToken = await login('merchant', 'sub01', '123456');
const buyerToken = await login('member', 'buyer01', '123456');

await run('未登录访问平台接口返回 401', async () => {
  const response = await call('GET', '/api/platform/dashboard/overview');
  assert(response.status === 401, `HTTP ${response.status}`);
});

await run('买家 Token 访问平台接口返回 401', async () => {
  const response = await call('GET', '/api/platform/dashboard/overview', { token: buyerToken });
  assert(response.status === 401, `HTTP ${response.status} / ${JSON.stringify(response.json).slice(0, 120)}`);
});

await run('平台 Token 访问买家接口返回 401', async () => {
  const response = await call('GET', '/api/member/cart', { token: adminToken });
  assert(response.status === 401, `HTTP ${response.status}`);
});

await run('商家 Token 访问平台接口返回 401', async () => {
  const response = await call('GET', '/api/platform/merchants?pageNum=1&pageSize=1', { token: merchantToken });
  assert(response.status === 401, `HTTP ${response.status}`);
});

await run('员工子账号访问子账号管理返回 403', async () => {
  const response = await call('GET', '/api/merchant/sub-accounts?pageNum=1&pageSize=5', { token: staffToken });
  assert(response.status === 403, `HTTP ${response.status}`);
});

await run('商家 A 不能删除商家 B 的商品', async () => {
  const list = await call('GET', '/api/merchant/products?pageNum=1&pageSize=1', { token: merchant2Token });
  assert(list.json?.code === 200, `merchant02 products code=${list.json?.code}`);
  const target = list.json.data?.list?.[0];
  assert(!!target?.id, '商家 B 没有商品，无法验证');
  const attempt = await call('DELETE', `/api/merchant/products/${target.id}`, { token: merchantToken });
  assert(attempt.json?.code === 404 || attempt.status === 403 || attempt.status === 404,
    `expected 404/403, got HTTP ${attempt.status} code ${attempt.json?.code}`);
  const still = await call('GET', `/api/public/products/${target.id}`);
  assert(still.json?.code === 200, `商品被越权删除或不可访问: code=${still.json?.code}`);
  return `productId=${target.id} attempt=${attempt.json?.code}`;
});

await run('商家 A 不能查看商家 B 的订单详情（越权路径）', async () => {
  const shop = await call('GET', '/api/merchant/store', { token: merchant2Token });
  assert(shop.json?.code === 200, `merchant02 store code=${shop.json?.code}`);
  const orders = await call('GET', '/api/merchant/orders?pageNum=1&pageSize=5', { token: merchant2Token });
  const subOrderNo = orders.json?.data?.list?.find((row) => row.subOrderNo)?.subOrderNo;
  if (!subOrderNo) {
    return '商家 B 暂无订单，跳过越权详情校验';
  }
  const detail = await call('GET', `/api/merchant/orders/${subOrderNo}`, { token: merchantToken });
  assert(detail.json?.code === 404 || detail.status === 404 || detail.status === 403,
    `expected 404/403, got HTTP ${detail.status} code ${detail.json?.code}`);
  return `subOrderNo=${subOrderNo} attempt=${detail.json?.code}`;
});

await run('导出接口限流：超过 10 次/分钟返回 429', async () => {
  let okCount = 0;
  let limited = null;
  for (let i = 0; i < 12; i++) {
    const response = await call('GET', '/api/merchant/orders/export', { token: merchantToken });
    if (response.status === 429) {
      limited = response;
      break;
    }
    if (response.status === 200) {
      okCount++;
    } else {
      throw new Error(`unexpected HTTP ${response.status}`);
    }
  }
  assert(limited, `12 次请求均未触发限流（ok=${okCount}）`);
  assert(limited.json?.code === 429, `body code=${limited.json?.code}`);
  assert(limited.headers.get('retry-after'), '缺少 Retry-After 响应头');
  return `ok=${okCount}, then 429 (retry-after=${limited.headers.get('retry-after')}s)`;
});

await run('上传伪造图片（文本内容 + image/png + .png）被拒绝', async () => {
  const form = new FormData();
  form.append('file', new Blob(['this is not a real png'], { type: 'image/png' }), 'fake.png');
  form.append('bizType', 'product');
  const response = await call('POST', '/api/merchant/files/upload', { token: merchantToken, body: form });
  assert(response.json?.code === 400, `expected code 400, got HTTP ${response.status} code ${response.json?.code} msg=${response.json?.msg}`);
  assert(String(response.json?.msg ?? '').includes('不匹配'), `msg=${response.json?.msg}`);
  return response.json.msg;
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
console.log(`Security suite: ${report.summary.passed} passed, ${failed.length} failed`);
console.log(`Report: ${reportFile}`);
if (failed.length > 0) {
  process.exitCode = 1;
}
