import fs from 'node:fs';
import path from 'node:path';
import { config } from './config.mjs';

/**
 * T-1216 回归：售后 SLA 阈值配置 + 通知 WebSocket 实时推送。
 *   1) SLA 配置：默认 24/48、PUT 校验（400）、12/36 联动列表 slaLevel、500/600 全 NORMAL、1/2 全 OVERDUE、恢复 24/48；
 *   2) 权限：临时平台审核员（t1216audit，可重跑；测后禁用）GET 200 / PUT 403；
 *   3) WebSocket：无/错 token close 4401；三端 token 握手 + ping/pong；
 *      商家提现申请 → 平台 WS 收 WITHDRAW_APPLY（unreadCount 与 REST 一致）；驳回 → 商家 WS 收 WITHDRAW_REJECTED。
 * 注意：脚本会写入测试提现/通知并创建（禁用）临时平台账号 t1216audit；本地跑完可用备份恢复或 sync-local-db.ps1。
 */
const reportPath = process.env.AOLO_SLA_WS_REPORT ?? '.tmp/sla-ws-report.json';
const apiBase = config.baseUrl;
// 方案 B：WS 由独立 notify 服务提供；经 Nginx（如 AOLO_BASE_URL=http://localhost:5173）时同源自动可用，
// 直连单体（CI/本地 8082）时需用 AOLO_WS_BASE_URL 指向 notify（如 http://127.0.0.1:8083）。
const wsBase = (process.env.AOLO_WS_BASE_URL ?? apiBase).replace(/^http/, 'ws');
const AUDITOR_USERNAME = 't1216audit';
const AUDITOR_PASSWORD = '123456';
const results = [];

async function call(method, urlPath, { token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const response = await fetch(`${apiBase}${urlPath}`, {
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
    throw new Error(`${label}: HTTP ${result.status} code ${result.json?.code} msg=${result.json?.msg}`);
  }
  return result.json.data;
}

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

async function login(portal, username, password) {
  const result = await call('POST', `/api/${portal}/auth/login`, { body: { username, password } });
  if (result.json?.code !== 200 || !result.json?.data?.token) {
    throw new Error(`login ${portal}/${username} failed: HTTP ${result.status} ${JSON.stringify(result.json).slice(0, 200)}`);
  }
  return result.json.data.token;
}

function openWs(token) {
  const url = `${wsBase}/api/ws/notify${token ? `?token=${encodeURIComponent(token)}` : ''}`;
  return new Promise((resolve, reject) => {
    const ws = new WebSocket(url);
    const state = { ws, messages: [], opened: false, closeCode: undefined };
    const timer = setTimeout(() => {
      try {
        ws.close();
      } catch {
        /* ignore */
      }
      reject(new Error('ws open timeout'));
    }, 4000);
    ws.addEventListener('open', () => {
      state.opened = true;
      clearTimeout(timer);
      resolve(state);
    });
    ws.addEventListener('message', (ev) => {
      try {
        state.messages.push(JSON.parse(ev.data));
      } catch {
        state.messages.push(String(ev.data));
      }
    });
    ws.addEventListener('close', (ev) => {
      state.closeCode = ev.code;
      if (!state.opened) {
        clearTimeout(timer);
        resolve(state);
      }
    });
    ws.addEventListener('error', () => {});
  });
}

function waitClose(state, ms = 4000) {
  return new Promise((resolve, reject) => {
    if (state.closeCode !== undefined) return resolve(state.closeCode);
    const start = Date.now();
    const timer = setInterval(() => {
      if (state.closeCode !== undefined) {
        clearInterval(timer);
        resolve(state.closeCode);
      } else if (Date.now() - start > ms) {
        clearInterval(timer);
        reject(new Error('waitClose timeout'));
      }
    }, 30);
  });
}

function waitFor(state, predicate, ms = 5000) {
  return new Promise((resolve, reject) => {
    const start = Date.now();
    const tick = () => {
      const hit = state.messages.find(predicate);
      if (hit) return resolve(hit);
      if (Date.now() - start > ms) {
        return reject(new Error(`waitFor timeout, got=${JSON.stringify(state.messages).slice(0, 300)}`));
      }
      setTimeout(tick, 50);
    };
    tick();
  });
}

/** 校验待处理售后列表的 slaLevel 与阈值一致（全部为 expected 或按阈值推导）。 */
async function checkPendingSla(adminToken, rule) {
  let checked = 0;
  const counts = {};
  for (const status of ['PENDING_MERCHANT', 'PLATFORM_PENDING']) {
    const page = ok(
      await call('GET', `/api/platform/after-sales?status=${status}&pageNum=1&pageSize=100`, { token: adminToken }),
      `after-sales ${status}`,
    );
    for (const row of page.list || []) {
      if (typeof row.pendingHours !== 'number') continue;
      const expected = rule(row.pendingHours);
      assert(row.slaLevel === expected, `${row.afterSaleNo} pendingHours=${row.pendingHours} 期望 ${expected} 实际 ${row.slaLevel}`);
      checked += 1;
      counts[expected] = (counts[expected] ?? 0) + 1;
    }
  }
  assert(checked > 0, '没有待处理售后样本（需要种子售后数据）');
  return `checked=${checked} ${JSON.stringify(counts)}`;
}

const adminToken = await login('platform', 'admin', 'admin123');
const merchantToken = await login('merchant', 'merchant01', '123456');
const buyerToken = await login('member', 'buyer01', '123456');
let auditorId = null;

try {
  await run('SLA 配置默认 24/48（平台 + 商家只读）', async () => {
    const platform = ok(await call('GET', '/api/platform/after-sales/sla-config', { token: adminToken }), 'platform get');
    assert(platform.warnHours === 24 && platform.overdueHours === 48, `platform=${JSON.stringify(platform)}`);
    const merchant = ok(await call('GET', '/api/merchant/after-sales/sla-config', { token: merchantToken }), 'merchant get');
    assert(merchant.warnHours === 24 && merchant.overdueHours === 48, `merchant=${JSON.stringify(merchant)}`);
    return '24/48';
  });

  await run('PUT 校验：超时 ≤ 预警 / 越界 → 400', async () => {
    const invalid = [
      [{ warnHours: 30, overdueHours: 30 }, '超时=预警'],
      [{ warnHours: 0, overdueHours: 48 }, 'warn=0'],
      [{ warnHours: 10, overdueHours: 721 }, 'overdue=721'],
    ];
    for (const [body, label] of invalid) {
      const r = await call('PUT', '/api/platform/after-sales/sla-config', { token: adminToken, body });
      assert(r.json?.code === 400, `${label} 期望 code 400，实际 HTTP ${r.status} code=${r.json?.code}`);
    }
    return `${invalid.length} 组非法参数均 400`;
  });

  await run('PUT 12/36 生效并联动售后列表 slaLevel', async () => {
    const updated = ok(
      await call('PUT', '/api/platform/after-sales/sla-config', {
        token: adminToken,
        body: { warnHours: 12, overdueHours: 36 },
      }),
      'put 12/36',
    );
    assert(updated.warnHours === 12 && updated.overdueHours === 36, `响应=${JSON.stringify(updated)}`);
    assert(updated.updateBy === 1 && !!updated.updateTime, `updateBy/updateTime=${JSON.stringify(updated)}`);
    const merchant = ok(await call('GET', '/api/merchant/after-sales/sla-config', { token: merchantToken }), 'merchant get');
    assert(merchant.warnHours === 12 && merchant.overdueHours === 36, `merchant=${JSON.stringify(merchant)}`);
    const detail = await checkPendingSla(adminToken, (h) => (h >= 36 ? 'OVERDUE' : h >= 12 ? 'WARN' : 'NORMAL'));
    return detail;
  });

  await run('阈值放大 500/600 → 待处理全部 NORMAL', async () => {
    ok(
      await call('PUT', '/api/platform/after-sales/sla-config', {
        token: adminToken,
        body: { warnHours: 500, overdueHours: 600 },
      }),
      'put 500/600',
    );
    return checkPendingSla(adminToken, () => 'NORMAL');
  });

  await run('阈值收紧 1/2 → 待处理全部 OVERDUE', async () => {
    ok(
      await call('PUT', '/api/platform/after-sales/sla-config', {
        token: adminToken,
        body: { warnHours: 1, overdueHours: 2 },
      }),
      'put 1/2',
    );
    return checkPendingSla(adminToken, () => 'OVERDUE');
  });

  await run('恢复默认 24/48', async () => {
    const updated = ok(
      await call('PUT', '/api/platform/after-sales/sla-config', {
        token: adminToken,
        body: { warnHours: 24, overdueHours: 48 },
      }),
      'restore 24/48',
    );
    assert(updated.warnHours === 24 && updated.overdueHours === 48, `restore=${JSON.stringify(updated)}`);
    return '24/48';
  });

  await run('SLA 权限：审核员 GET 200 / PUT 403（配置未被改动）', async () => {
    const created = await call('POST', '/api/platform/accounts', {
      token: adminToken,
      body: { username: AUDITOR_USERNAME, password: AUDITOR_PASSWORD, roleKey: 'PLATFORM_AUDITOR' },
    });
    if (created.json?.code === 200) {
      auditorId = created.json.data;
    } else {
      const page = ok(
        await call('GET', `/api/platform/accounts?keyword=${AUDITOR_USERNAME}&pageNum=1&pageSize=10`, { token: adminToken }),
        'find auditor',
      );
      const row = (page.list || []).find((item) => item.username === AUDITOR_USERNAME);
      assert(!!row, `创建临时审核员失败: code=${created.json?.code} msg=${created.json?.msg}`);
      auditorId = row.id;
      if (row.roleKey !== 'PLATFORM_AUDITOR') {
        ok(
          await call('PUT', `/api/platform/accounts/${auditorId}/role`, {
            token: adminToken,
            body: { roleKey: 'PLATFORM_AUDITOR' },
          }),
          'set auditor role',
        );
      }
      if (row.status !== 'NORMAL') {
        ok(
          await call('PUT', `/api/platform/accounts/${auditorId}/status`, {
            token: adminToken,
            body: { status: 'NORMAL' },
          }),
          'enable auditor',
        );
      }
    }
    const auditorToken = await login('platform', AUDITOR_USERNAME, AUDITOR_PASSWORD);
    const got = ok(await call('GET', '/api/platform/after-sales/sla-config', { token: auditorToken }), 'auditor get');
    assert(got.warnHours === 24 && got.overdueHours === 48, `auditor get=${JSON.stringify(got)}`);
    const put = await call('PUT', '/api/platform/after-sales/sla-config', {
      token: auditorToken,
      body: { warnHours: 8, overdueHours: 16 },
    });
    assert(put.json?.code === 403, `auditor PUT 期望 403，实际 HTTP ${put.status} code=${put.json?.code}`);
    const adminGet = ok(await call('GET', '/api/platform/after-sales/sla-config', { token: adminToken }), 'admin get');
    assert(adminGet.warnHours === 24 && adminGet.overdueHours === 48, 'auditor PUT 不应生效');
    return `auditorId=${auditorId}`;
  });

  await run('WS 无 token / 错 token → close 4401', async () => {
    const none = await openWs('');
    const code1 = none.opened ? await waitClose(none) : none.closeCode;
    assert(code1 === 4401, `no token close=${code1}`);
    const bad = await openWs('invalid-token-t1216');
    const code2 = bad.opened ? await waitClose(bad) : bad.closeCode;
    assert(code2 === 4401, `bad token close=${code2}`);
    return `no-token=${code1}, bad-token=${code2}`;
  });

  await run('WS 三端 token 握手 + ping/pong', async () => {
    const roles = [
      ['platform', adminToken],
      ['merchant', merchantToken],
      ['member', buyerToken],
    ];
    for (const [role, token] of roles) {
      const state = await openWs(token);
      assert(state.opened, `${role} 握手失败`);
      state.ws.send(JSON.stringify({ type: 'ping' }));
      await waitFor(state, (m) => m.type === 'pong', 3000);
      state.ws.close();
    }
    return 'platform/merchant/member 均 pong';
  });

  await run('WS 推送：提现申请 → 平台收 WITHDRAW_APPLY；驳回 → 商家收 WITHDRAW_REJECTED', async () => {
    const platformWs = await openWs(adminToken);
    const merchantWs = await openWs(merchantToken);
    assert(platformWs.opened && merchantWs.opened, 'WS 未连接');
    const platformUnreadBefore = ok(
      await call('GET', '/api/platform/notifications/unread-count', { token: adminToken }),
      'platform unread before',
    );
    const merchantUnreadBefore = ok(
      await call('GET', '/api/merchant/notifications/unread-count', { token: merchantToken }),
      'merchant unread before',
    );
    const applyId = ok(
      await call('POST', '/api/merchant/withdrawals', {
        token: merchantToken,
        body: { amount: 10.0, accountName: '极客数码', accountNo: '6222000011112222', bankName: '招商银行' },
      }),
      'withdraw apply',
    );
    const push = await waitFor(
      platformWs,
      (m) => m.type === 'notification' && m.notification?.type === 'WITHDRAW_APPLY',
      5000,
    );
    assert(push.unreadCount === platformUnreadBefore + 1, `platform push unread=${push.unreadCount}, 期望 ${platformUnreadBefore + 1}`);
    assert(!!push.notification?.bizNo, 'push notification 缺 bizNo');
    const platformUnreadAfter = ok(
      await call('GET', '/api/platform/notifications/unread-count', { token: adminToken }),
      'platform unread after',
    );
    assert(platformUnreadAfter === push.unreadCount, `REST unread=${platformUnreadAfter} vs push=${push.unreadCount}`);

    ok(
      await call('POST', `/api/platform/withdrawals/${applyId}/audit`, {
        token: adminToken,
        body: { action: 'REJECT', remark: 'T-1216 回归：账户信息不完整' },
      }),
      'reject withdrawal',
    );
    const merchantPush = await waitFor(
      merchantWs,
      (m) => m.type === 'notification' && m.notification?.type === 'WITHDRAW_REJECTED',
      5000,
    );
    assert(
      merchantPush.unreadCount === merchantUnreadBefore + 1,
      `merchant push unread=${merchantPush.unreadCount}, 期望 ${merchantUnreadBefore + 1}`,
    );
    platformWs.ws.close();
    merchantWs.ws.close();
    return `applyId=${applyId}; platform ${platformUnreadBefore}→${push.unreadCount}; merchant ${merchantUnreadBefore}→${merchantPush.unreadCount}`;
  });
} finally {
  if (auditorId) {
    try {
      const disabled = await call('PUT', `/api/platform/accounts/${auditorId}/status`, {
        token: adminToken,
        body: { status: 'DISABLED' },
      });
      if (disabled.json?.code !== 200) {
        console.log(`[WARN] 临时审核员禁用失败: ${JSON.stringify(disabled.json).slice(0, 120)}`);
      }
    } catch (e) {
      console.log(`[WARN] 临时审核员禁用异常: ${e?.message ?? e}`);
    }
  }
}

const failed = results.filter((r) => !r.passed);
fs.mkdirSync(path.dirname(reportPath), { recursive: true });
fs.writeFileSync(reportPath, JSON.stringify({ summary: { total: results.length, passed: results.length - failed.length, failed: failed.length }, results }, null, 2));
console.log(`\nSLA & WS suite: ${results.length - failed.length} passed, ${failed.length} failed`);
console.log(`Report: ${path.resolve(reportPath)}`);
process.exit(failed.length > 0 ? 1 : 0);
