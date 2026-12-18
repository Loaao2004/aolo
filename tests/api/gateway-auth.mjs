import fs from 'node:fs';
import path from 'node:path';
import http from 'node:http';
import https from 'node:https';

/**
 * Phase 4.1 网关统一鉴权回归：
 * 三端无/畸形/跨端 token 401（统一响应体 + X-Trace-Id）、公开/登录/注册白名单、登出后即时失效、
 * OPTIONS 预检、静态资源、下游 403 语义保留、内部接口不暴露、可疑路径防绕过、网关健康与指标。
 * AOLO_BASE_URL 指向网关（默认 http://127.0.0.1:8081；也可经 5173 Nginx，但路径绕过用例建议直连网关）。
 */
const baseUrl = (process.env.AOLO_BASE_URL ?? 'http://127.0.0.1:8081').replace(/\/$/, '');
const gatewayOrigin = (process.env.AOLO_GATEWAY_ORIGIN ?? 'http://127.0.0.1:8081').replace(/\/$/, '');
const reportPath = process.env.AOLO_GATEWAY_AUTH_REPORT ?? '.tmp/gateway-auth-report.json';
const results = [];

const TRACE_RE = /^[A-Za-z0-9_-]{8,64}$/;

async function call(method, urlPath, { token, headers: extraHeaders, body } = {}) {
  const headers = { ...(extraHeaders ?? {}) };
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const response = await fetch(`${baseUrl}${urlPath}`, {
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
  return { status: response.status, json, text, headers: response.headers };
}

async function callOrigin(base, method, urlPath, { headers: extraHeaders } = {}) {
  const response = await fetch(`${base}${urlPath}`, { method, headers: extraHeaders ?? {} });
  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status: response.status, json, text, headers: response.headers };
}

/** 原始 HTTP 请求：保留未归一化 path（用于路径绕过 / OPTIONS 预检测试）。 */
function rawCall(method, rawPath, headers = {}) {
  return new Promise((resolve, reject) => {
    const target = new URL(baseUrl);
    const lib = target.protocol === 'https:' ? https : http;
    const req = lib.request(
      {
        hostname: target.hostname,
        port: target.port || (target.protocol === 'https:' ? 443 : 80),
        method,
        path: rawPath,
        headers,
      },
      (res) => {
        const chunks = [];
        res.on('data', (chunk) => chunks.push(chunk));
        res.on('end', () => {
          const text = Buffer.concat(chunks).toString('utf8');
          let json = null;
          if (text) {
            try {
              json = JSON.parse(text);
            } catch {
              json = null;
            }
          }
          resolve({ status: res.statusCode, json, text, headers: res.headers });
        });
      },
    );
    req.on('error', reject);
    req.end();
  });
}

async function login(portal, username, password) {
  const result = await call('POST', `/api/${portal}/auth/login`, { body: { username, password } });
  if (result.json?.code !== 200 || !result.json?.data?.token) {
    throw new Error(`login ${portal}/${username} failed: HTTP ${result.status} ${JSON.stringify(result.json).slice(0, 160)}`);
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

const buyerToken = await login('member', 'buyer01', '123456');
const merchantToken = await login('merchant', 'merchant01', '123456');
const adminToken = await login('platform', 'admin', 'admin123');
const staffToken = await login('merchant', 'sub01', '123456');

await run('未登录访问三端受保护接口均由网关返回 401（统一响应体 + X-Trace-Id）', async () => {
  const paths = ['/api/member/cart', '/api/merchant/orders', '/api/platform/dashboard/overview'];
  for (const p of paths) {
    const res = await call('GET', p);
    assert(res.status === 401, `${p} expected 401, got HTTP ${res.status}`);
    assert(res.json?.code === 401, `${p} body code=${res.json?.code}`);
    assert(res.json?.msg === '未登录或 Token 失效', `${p} msg=${res.json?.msg}`);
    assert(res.json?.data === null, `${p} data not null`);
    const traceId = res.headers.get('x-trace-id');
    assert(TRACE_RE.test(traceId ?? ''), `${p} missing/invalid X-Trace-Id: ${traceId}`);
  }
  return paths.join(', ');
});

await run('畸形 Authorization 请求头均返回 401', async () => {
  const variants = ['Bearer', 'Bearer   ', 'Basic abc', 'Token abc', 'Bearer a b', '   '];
  for (const auth of variants) {
    const res = await call('GET', '/api/member/cart', { headers: { Authorization: auth } });
    assert(res.status === 401, `Authorization="${auth}" expected 401, got HTTP ${res.status}`);
    assert(res.json?.code === 401, `Authorization="${auth}" code=${res.json?.code}`);
  }
  return `${variants.length} variants all 401`;
});

await run('跨端 Token 访问其他端受保护接口均返回 401', async () => {
  const combos = [
    ['member', buyerToken, '/api/platform/dashboard/overview'],
    ['platform', adminToken, '/api/member/cart'],
    ['merchant', merchantToken, '/api/platform/dashboard/overview'],
    ['member', buyerToken, '/api/merchant/orders'],
  ];
  for (const [portal, token, p] of combos) {
    const res = await call('GET', p, { token });
    assert(res.status === 401, `${portal} token -> ${p} expected 401, got HTTP ${res.status} ${JSON.stringify(res.json).slice(0, 100)}`);
  }
  return `${combos.length} cross-end combos all 401`;
});

await run('三端合法 Token 经网关访问各自 profile 返回 200', async () => {
  const cases = [
    ['member', buyerToken, '/api/member/profile'],
    ['merchant', merchantToken, '/api/merchant/profile'],
    ['platform', adminToken, '/api/platform/profile'],
  ];
  for (const [portal, token, p] of cases) {
    const res = await call('GET', p, { token });
    assert(res.status === 200 && res.json?.code === 200, `${portal} ${p} expected 200/200, got HTTP ${res.status} code=${res.json?.code}`);
    const traceId = res.headers.get('x-trace-id');
    assert(TRACE_RE.test(traceId ?? ''), `${portal} ${p} missing/invalid X-Trace-Id: ${traceId}`);
  }
  return cases.map((c) => c[2]).join(', ');
});

await run('公开接口无需 Token 可访问（白名单放行）', async () => {
  const health = await call('GET', '/api/public/health');
  assert(health.status === 200 && health.json?.status === 'UP', `/api/public/health expected 200/UP, got HTTP ${health.status} ${health.text.slice(0, 80)}`);
  const paths = ['/api/public/home', '/api/public/products/1', '/api/public/banners'];
  for (const p of paths) {
    const res = await call('GET', p);
    assert(res.status === 200 && res.json?.code === 200, `${p} expected 200/200, got HTTP ${res.status} code=${res.json?.code}`);
  }
  return ['/api/public/health', ...paths].join(', ');
});

await run('登录公开；登出后旧 Token 立即被网关拒绝 401', async () => {
  const fresh = await login('member', 'buyer01', '123456');
  const before = await call('GET', '/api/member/cart', { token: fresh });
  assert(before.status === 200 && before.json?.code === 200, `before logout expected 200/200, got HTTP ${before.status} code=${before.json?.code}`);
  const logout = await call('POST', '/api/member/auth/logout', { token: fresh });
  assert(logout.status === 200 && logout.json?.code === 200, `logout expected 200/200, got HTTP ${logout.status} code=${logout.json?.code}`);
  const after = await call('GET', '/api/member/cart', { token: fresh });
  assert(after.status === 401 && after.json?.code === 401, `after logout expected 401, got HTTP ${after.status} code=${after.json?.code}`);
  const noTokenLogout = await call('POST', '/api/member/auth/logout');
  assert(noTokenLogout.status === 401, `logout without token expected 401, got HTTP ${noTokenLogout.status}`);
  return 'logout 200 -> old token 401; logout without token 401';
});

await run('注册接口属白名单（无 Token 不被 401 拦截）', async () => {
  const res = await call('POST', '/api/member/auth/register', { body: {} });
  assert(res.status !== 401, `register expected not 401, got HTTP ${res.status}`);
  assert(res.json?.code !== 401, `register body code should not be 401, got ${res.json?.code}`);
  return `HTTP ${res.status} code=${res.json?.code}`;
});

await run('OPTIONS 预检请求不被鉴权拦截', async () => {
  const res = await rawCall('OPTIONS', '/api/member/cart', {
    Origin: 'http://127.0.0.1:5173',
    'Access-Control-Request-Method': 'GET',
    'Access-Control-Request-Headers': 'authorization',
  });
  assert(res.status !== 401, `OPTIONS expected not 401, got HTTP ${res.status}`);
  return `HTTP ${res.status}`;
});

await run('静态资源 /demo、/uploads 无需 Token', async () => {
  const demo = await call('GET', '/demo/appliance.svg');
  assert(demo.status === 200, `/demo/appliance.svg expected 200, got HTTP ${demo.status}`);
  const uploads = await call('GET', '/uploads/not-exist-gateway-auth.png');
  assert(uploads.status !== 401, `/uploads missing expected not 401, got HTTP ${uploads.status}`);
  return `demo=${demo.status}, uploads(missing)=${uploads.status}`;
});

await run('下游 403 权限语义保留（员工访问子账号管理）', async () => {
  const res = await call('GET', '/api/merchant/sub-accounts?pageNum=1&pageSize=5', { token: staffToken });
  assert(res.status === 403 && res.json?.code === 403, `expected 403/403, got HTTP ${res.status} code=${res.json?.code}`);
  return `HTTP ${res.status} code=${res.json?.code}`;
});

await run('内部接口 /internal/** 不经网关暴露', async () => {
  const res = await call('GET', '/internal/account/platform/users/active-ids');
  assert(res.status === 404, `expected 404, got HTTP ${res.status}`);
  return `HTTP ${res.status}`;
});

await run('可疑/歧义路径不能绕过网关登录校验', async () => {
  const attempts = [
    '/api/public/../member/cart',
    '/api/public/%2e%2e/member/cart',
    '//api/member/cart',
    '/api/member;x/cart',
    '/api/member%5ccart',
  ];
  const seen = [];
  for (const p of attempts) {
    const res = await rawCall('GET', p);
    seen.push(`${p}=${res.status}`);
    assert(res.status !== 200 && res.json?.code !== 200, `${p} should not be accessible, got HTTP ${res.status} body=${JSON.stringify(res.json).slice(0, 120)}`);
    assert([400, 401, 404].includes(res.status), `${p} expected 400/401/404, got HTTP ${res.status}`);
  }
  return seen.join(' | ');
});

await run('网关健康 UP 且鉴权拒绝指标已暴露', async () => {
  const health = await callOrigin(gatewayOrigin, 'GET', '/actuator/health');
  assert(health.status === 200 && health.json?.status === 'UP', `gateway health expected 200/UP, got HTTP ${health.status} ${health.text.slice(0, 120)}`);
  const prom = await callOrigin(gatewayOrigin, 'GET', '/actuator/prometheus');
  assert(prom.status === 200, `prometheus expected 200, got HTTP ${prom.status}`);
  assert(prom.text.includes('aolo_gateway_auth_rejected_total'), 'missing metric aolo_gateway_auth_rejected_total');
  assert(prom.text.includes('upstream="gateway-auth"'), 'missing gateway-auth request metric');
  return 'health=UP; metrics auth_rejected + gateway-auth present';
});

const failed = results.filter((item) => !item.passed);
const report = {
  startedAt: new Date().toISOString(),
  baseUrl,
  gatewayOrigin,
  summary: { total: results.length, passed: results.length - failed.length, failed: failed.length },
  results,
};
const reportFile = path.resolve(reportPath);
fs.mkdirSync(path.dirname(reportFile), { recursive: true });
fs.writeFileSync(reportFile, JSON.stringify(report, null, 2), 'utf8');
console.log(`\nGateway auth suite: ${report.summary.passed} passed, ${failed.length} failed`);
console.log(`Report: ${reportFile}`);
if (failed.length > 0) {
  process.exitCode = 1;
}
