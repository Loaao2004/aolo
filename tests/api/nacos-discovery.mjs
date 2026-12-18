import fs from 'node:fs';
import path from 'node:path';

/**
 * Phase 4.2 Nacos 单机注册发现回归：
 *   Nacos 就绪 → 5 个下游服务在 Nacos 注册健康实例 → 网关发现指标五路由 >= 1 →
 *   经网关五路由接口 200 → 网关请求指标 upstream 标签等于 Nacos 实例 ip:port（证明实际走发现实例）。
 * 环境变量：AOLO_NACOS_URL（默认 http://127.0.0.1:8848）、AOLO_BASE_URL（默认 http://127.0.0.1:8081）、
 *          AOLO_GATEWAY_ORIGIN（默认 http://127.0.0.1:8081）、AOLO_NACOS_REPORT（默认 .tmp/nacos-discovery-report.json）。
 */
const nacosUrl = (process.env.AOLO_NACOS_URL ?? 'http://127.0.0.1:8848').replace(/\/$/, '');
const baseUrl = (process.env.AOLO_BASE_URL ?? 'http://127.0.0.1:8081').replace(/\/$/, '');
const gatewayOrigin = (process.env.AOLO_GATEWAY_ORIGIN ?? 'http://127.0.0.1:8081').replace(/\/$/, '');
const reportPath = process.env.AOLO_NACOS_REPORT ?? '.tmp/nacos-discovery-report.json';
const startedAt = new Date().toISOString();
const results = [];

const GROUP = 'DEFAULT_GROUP';
const NAMESPACE = 'public';
const SERVICES = [
  { route: 'account', service: 'aolo-account-service', port: 8084 },
  { route: 'product', service: 'aolo-product-service', port: 8085 },
  { route: 'trade', service: 'aolo-trade-service', port: 8086 },
  { route: 'backend', service: 'aolo-backend', port: 8082 },
  { route: 'notify', service: 'aolo-notify-service', port: 8083 },
];

function assert(condition, message) {
  if (!condition) throw new Error(message);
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

async function fetchText(url, options) {
  const response = await fetch(url, options);
  const text = await response.text();
  return { status: response.status, text };
}

async function fetchJson(url, options) {
  const { status, text } = await fetchText(url, options);
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status, json, text };
}

async function callGateway(method, urlPath, { token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const { status, text } = await fetchText(`${baseUrl}${urlPath}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status, json, text };
}

async function login(portal, username, password) {
  const result = await callGateway('POST', `/api/${portal}/auth/login`, { body: { username, password } });
  if (result.json?.code !== 200 || !result.json?.data?.token) {
    throw new Error(`login ${portal}/${username} failed: HTTP ${result.status} ${JSON.stringify(result.json).slice(0, 160)}`);
  }
  return result.json.data.token;
}

function flagEnabled(value) {
  return value !== false && value !== 'false';
}

async function listHealthyInstances(service) {
  const url = `${nacosUrl}/nacos/v1/ns/instance/list?serviceName=${encodeURIComponent(service)}`
    + `&groupName=${encodeURIComponent(GROUP)}&namespaceId=${encodeURIComponent(NAMESPACE)}&healthyOnly=true`;
  const { status, json, text } = await fetchJson(url);
  assert(status === 200, `Nacos 实例列表 HTTP ${status}: ${text.slice(0, 160)}`);
  const hosts = json?.hosts ?? json?.data?.hosts ?? json?.data?.instances ?? null;
  assert(Array.isArray(hosts), `Nacos 实例列表响应缺少 hosts: ${text.slice(0, 160)}`);
  return hosts;
}

function parseMetricSamples(prometheusText, metricName) {
  const samples = [];
  for (const rawLine of prometheusText.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line.startsWith(`${metricName}{`) && !line.startsWith(`${metricName} `)) {
      continue;
    }
    const braceStart = line.indexOf('{');
    if (braceStart >= 0) {
      const braceEnd = line.indexOf('}');
      if (braceEnd < 0) continue;
      const labelText = line.slice(braceStart + 1, braceEnd);
      const valuePart = line.slice(braceEnd + 1).trim().split(/\s+/)[0];
      const value = Number(valuePart);
      if (Number.isNaN(value)) continue;
      const labels = {};
      const re = /([a-zA-Z_][a-zA-Z0-9_]*)="((?:[^"\\]|\\.)*)"/g;
      let match;
      while ((match = re.exec(labelText)) !== null) {
        labels[match[1]] = match[2];
      }
      samples.push({ labels, value });
    } else {
      const value = Number(line.slice(metricName.length).trim().split(/\s+/)[0]);
      if (!Number.isNaN(value)) samples.push({ labels: {}, value });
    }
  }
  return samples;
}

async function gatewayPrometheus() {
  const { status, text } = await fetchText(`${gatewayOrigin}/actuator/prometheus`);
  assert(status === 200, `网关 /actuator/prometheus HTTP ${status}`);
  return text;
}

async function waitFor(check, timeoutMs = 20000, intervalMs = 1000) {
  const deadline = Date.now() + timeoutMs;
  let lastError;
  while (Date.now() <= deadline) {
    try {
      return await check();
    } catch (error) {
      lastError = error;
      await new Promise((resolve) => setTimeout(resolve, intervalMs));
    }
  }
  throw lastError ?? new Error('waitFor 超时');
}

const registeredHosts = {};

await run('Nacos 单机就绪（readiness 返回 OK）', async () => {
  const { status, text } = await fetchText(`${nacosUrl}/nacos/v1/console/health/readiness`);
  const body = text.trim();
  assert(status === 200, `readiness HTTP ${status}: ${body.slice(0, 120)}`);
  assert(/OK/i.test(body), `readiness 响应非 OK: ${body.slice(0, 120)}`);
  return `HTTP 200 ${body.slice(0, 40)} @ ${nacosUrl}`;
});

await run('5 个下游服务均已在 Nacos 注册健康实例（端口与实例状态正确）', async () => {
  const details = [];
  for (const item of SERVICES) {
    const hosts = await waitFor(async () => {
      const list = await listHealthyInstances(item.service);
      if (list.length === 0) throw new Error(`${item.service} 暂无注册实例`);
      return list;
    }, 20000, 1000);
    const healthyHosts = hosts.filter((host) => flagEnabled(host.healthy) && flagEnabled(host.enabled));
    assert(healthyHosts.length >= 1, `${item.service} 没有 healthy+enabled 实例: ${JSON.stringify(hosts).slice(0, 200)}`);
    for (const host of healthyHosts) {
      assert(typeof host.ip === 'string' && host.ip.length > 0, `${item.service} 实例缺少 ip`);
      assert(Number(host.port) === item.port, `${item.service} 实例端口期望 ${item.port} 实际 ${host.port}`);
    }
    registeredHosts[item.route] = healthyHosts.map((host) => ({ ip: host.ip, port: Number(host.port) }));
    details.push(`${item.service}=${healthyHosts.map((h) => `${h.ip}:${h.port}`).join('|')}`);
  }
  return details.join('; ');
});

await run('网关发现指标 aolo_gateway_discovered_instances 五路由均 >= 1', async () => {
  return waitFor(async () => {
    const text = await gatewayPrometheus();
    const samples = parseMetricSamples(text, 'aolo_gateway_discovered_instances');
    const byRoute = new Map(samples.map((sample) => [sample.labels.route, sample.value]));
    const details = [];
    for (const item of SERVICES) {
      const value = byRoute.get(item.route);
      assert(value !== undefined && value >= 1, `route=${item.route} 发现实例数=${value ?? 'missing'}`);
      details.push(`${item.route}=${value}`);
    }
    return details.join(' ');
  }, 20000, 1000);
});

await run('经网关访问五路由接口均返回 200', async () => {
  const buyerToken = await login('member', 'buyer01', '123456');
  const probes = [
    { route: 'account', method: 'GET', path: '/api/member/profile', token: buyerToken },
    { route: 'product', method: 'GET', path: '/api/public/home' },
    { route: 'trade', method: 'GET', path: '/api/public/banners' },
    { route: 'backend', method: 'GET', path: '/api/public/health' },
    { route: 'notify', method: 'GET', path: '/api/member/notifications?pageNum=1&pageSize=10', token: buyerToken },
  ];
  const details = [];
  for (const probe of probes) {
    const result = await callGateway(probe.method, probe.path, { token: probe.token });
    assert(result.status === 200, `${probe.route} ${probe.path} HTTP ${result.status}: ${result.text.slice(0, 120)}`);
    if (result.json && result.json.code !== undefined) {
      assert(result.json.code === 200, `${probe.route} ${probe.path} code=${result.json.code}: ${result.text.slice(0, 120)}`);
    }
    details.push(`${probe.route}=200`);
  }
  return details.join(' ');
});

await run('网关请求指标 upstream 标签为 Nacos 实例 ip:port（证明确实走发现实例而非静态主机名）', async () => {
  return waitFor(async () => {
    const text = await gatewayPrometheus();
    const samples = parseMetricSamples(text, 'aolo_gateway_requests_total');
    const byRoute = new Map();
    for (const sample of samples) {
      const route = sample.labels.route;
      const upstream = sample.labels.upstream;
      if (!route || !upstream || !sample.labels.status) continue;
      if (!byRoute.has(route)) byRoute.set(route, new Set());
      byRoute.get(route).add(upstream);
    }
    const details = [];
    for (const item of SERVICES) {
      const expected = new Set(registeredHosts[item.route].map((host) => `${host.ip}:${host.port}`));
      const actual = byRoute.get(item.route) ?? new Set();
      const matched = [...expected].filter((candidate) => actual.has(candidate));
      assert(matched.length >= 1,
        `route=${item.route} 网关 upstream 标签未命中 Nacos 实例（期望 ${[...expected].join(',')}，实际 ${[...actual].join(',') || '无'}）`);
      details.push(`${item.route}->${matched[0]}`);
    }
    return details.join(' ');
  }, 20000, 1000);
});

const summary = {
  total: results.length,
  passed: results.filter((item) => item.passed).length,
  failed: results.filter((item) => !item.passed).length,
};
const reportFile = path.resolve(reportPath);
fs.mkdirSync(path.dirname(reportFile), { recursive: true });
fs.writeFileSync(reportFile, JSON.stringify({
  startedAt,
  nacosUrl,
  baseUrl,
  gatewayOrigin,
  summary,
  results,
}, null, 2), 'utf8');
console.log(`SUMMARY ${summary.passed}/${summary.total} passed; failed=${summary.failed}`);
console.log(`Report: ${reportFile}`);
if (summary.failed > 0) {
  process.exitCode = 1;
}
