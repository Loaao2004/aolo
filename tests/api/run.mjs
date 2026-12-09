import fs from 'node:fs';
import path from 'node:path';
import { config } from './config.mjs';
import {
  runAuth,
  runCoupon,
  runDashboard,
  runObservability,
  runProduct,
  runRbac,
  runSeckill,
  runTrade,
} from './modules.mjs';

const results = [];
const startedAt = new Date();

async function record(module, name, fn) {
  const begin = Date.now();
  try {
    await fn();
    results.push({ module, name, status: 'PASS', durationMs: Date.now() - begin });
    console.log(`[PASS] ${module} - ${name}`);
  } catch (error) {
    results.push({
      module,
      name,
      status: 'FAIL',
      durationMs: Date.now() - begin,
      message: error?.message ?? String(error),
    });
    console.error(`[FAIL] ${module} - ${name}: ${error?.message ?? error}`);
  }
}

record.skip = (module, name, reason) => {
  results.push({ module, name, status: 'SKIPPED', reason });
  console.log(`[SKIP] ${module} - ${name}: ${reason}`);
};

const ctx = {
  adminToken: null,
  merchantAdminToken: null,
  merchantManagerToken: null,
  merchantStaffToken: null,
  buyerToken: null,
  writeBuyerToken: null,
  writeOrderNo: null,
  writeSubOrderNo: null,
  writeOrderItemId: null,
  writeAfterSaleNo: null,
};

await runAuth(ctx, record);
await runProduct(ctx, record);
await runObservability(ctx, record);
await runTrade(ctx, record);
await runCoupon(ctx, record);
await runSeckill(ctx, record);
await runRbac(ctx, record);
await runDashboard(ctx, record);

const failed = results.filter((item) => item.status === 'FAIL');
const skipped = results.filter((item) => item.status === 'SKIPPED');
const passed = results.filter((item) => item.status === 'PASS');
const durationMs = Date.now() - startedAt.getTime();

const report = {
  startedAt: startedAt.toISOString(),
  baseUrl: config.baseUrl,
  write: config.write,
  durationMs,
  summary: {
    total: results.length,
    passed: passed.length,
    failed: failed.length,
    skipped: skipped.length,
  },
  results,
};

const reportPath = path.resolve(config.reportPath);
fs.mkdirSync(path.dirname(reportPath), { recursive: true });
fs.writeFileSync(reportPath, JSON.stringify(report, null, 2), 'utf8');

console.log('');
console.log(`API suite: ${passed.length} passed, ${failed.length} failed, ${skipped.length} skipped, ${durationMs}ms`);
console.log(`Report: ${reportPath}`);

if (failed.length > 0) {
  process.exitCode = 1;
}
