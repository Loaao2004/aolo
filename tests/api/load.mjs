import fs from 'node:fs';
import path from 'node:path';
import { performance } from 'node:perf_hooks';
import { config } from './config.mjs';

const totalRequests = Math.max(1, Number(process.env.AOLO_LOAD_REQUESTS ?? 200));
const concurrency = Math.max(1, Number(process.env.AOLO_LOAD_CONCURRENCY ?? 20));
const reportPath = process.env.AOLO_LOAD_REPORT ?? '.tmp/load-report.json';

const paths = [
  '/api/public/health',
  '/api/public/home',
  '/api/public/categories/tree',
  '/api/public/products?pageNum=1&pageSize=10&sort=latest',
  '/api/public/products/1',
];

const durations = [];
let errors = 0;
let nextIndex = 0;

async function worker() {
  while (true) {
    const index = nextIndex++;
    if (index >= totalRequests) {
      return;
    }
    const url = `${config.baseUrl}${paths[index % paths.length]}`;
    const start = performance.now();
    try {
      const response = await fetch(url);
      await response.arrayBuffer();
      if (!response.ok) {
        errors++;
      }
    } catch {
      errors++;
    } finally {
      durations.push(performance.now() - start);
    }
  }
}

const startedAt = new Date();
const begin = performance.now();

// 预热，避免把首连/类加载耗时算入压测
for (const item of paths) {
  try {
    await fetch(`${config.baseUrl}${item}`);
  } catch {
    // 预热失败留给正式请求统计
  }
}

await Promise.all(Array.from({ length: concurrency }, () => worker()));
const durationMs = performance.now() - begin;

durations.sort((a, b) => a - b);
const percentile = (ratio) => {
  if (durations.length === 0) {
    return 0;
  }
  const index = Math.min(durations.length - 1, Math.floor(ratio * durations.length));
  return Number(durations[index].toFixed(2));
};
const average = durations.length === 0
  ? 0
  : Number((durations.reduce((sum, value) => sum + value, 0) / durations.length).toFixed(2));

const report = {
  startedAt: startedAt.toISOString(),
  baseUrl: config.baseUrl,
  requests: totalRequests,
  concurrency,
  durationMs: Number(durationMs.toFixed(2)),
  requestsPerSecond: Number((totalRequests / (durationMs / 1000)).toFixed(2)),
  errors,
  latencyMs: {
    average,
    p50: percentile(0.5),
    p95: percentile(0.95),
    p99: percentile(0.99),
    max: Number((durations.at(-1) ?? 0).toFixed(2)),
  },
  paths,
};

const reportFile = path.resolve(reportPath);
fs.mkdirSync(path.dirname(reportFile), { recursive: true });
fs.writeFileSync(reportFile, JSON.stringify(report, null, 2), 'utf8');

console.log(`Load test: ${totalRequests} requests / concurrency ${concurrency}, errors ${errors}`);
console.log(`RPS ${report.requestsPerSecond}, avg ${report.latencyMs.average}ms, p95 ${report.latencyMs.p95}ms, p99 ${report.latencyMs.p99}ms`);
console.log(`Report: ${reportFile}`);

if (errors > 0) {
  process.exitCode = 1;
}
