import fs from 'node:fs';
import path from 'node:path';

/**
 * Phase 4.3 RabbitMQ 通知链路回归（Docker/CI 通用，要求 trade/notify 运行在 AOLO_NOTIFY_TRANSPORT=rabbitmq）：
 *   1) RabbitMQ 管理台可用 + 拓扑（exchange/queue/DLX/重试队列/DLQ）声明正确；
 *   2) Outbox → RabbitMQ 端到端：商家提现申请/平台驳回 → Outbox SENT → MQ 消费 → 平台/商家通知落库（指标/队列确认）；
 *   3) 幂等消费：直发合法信封 → 买家收到通知；重复投递同 dedupeKey → 仅 1 条、duplicate 指标增加；
 *   4) 重试 → DLQ：直发必失败消息（title 超长）→ error/retry 指标、重试耗尽进 DLQ（含 x-retry-count/x-last-error），随后清理 DLQ。
 * 注意：脚本会写入提现/通知数据（Docker 验收后按备份还原；CI 为临时库）；DLQ/重试队列在结束时清理测试消息。
 * 环境变量：AOLO_BASE_URL（默认 http://127.0.0.1:8081）、AOLO_NOTIFY_ORIGIN（默认 http://127.0.0.1:8083）、
 *          AOLO_TRADE_ORIGIN（默认 http://127.0.0.1:8086）、AOLO_RABBITMQ_MGMT_URL（默认 http://127.0.0.1:15672）、
 *          AOLO_RABBITMQ_USER/AOLO_RABBITMQ_PASS（默认 aolo/aolo123456）、AOLO_RABBITMQ_REPORT（默认 .tmp/rabbitmq-notify-report.json）。
 */
const baseUrl = (process.env.AOLO_BASE_URL ?? 'http://127.0.0.1:8081').replace(/\/$/, '');
const notifyOrigin = (process.env.AOLO_NOTIFY_ORIGIN ?? 'http://127.0.0.1:8083').replace(/\/$/, '');
const tradeOrigin = (process.env.AOLO_TRADE_ORIGIN ?? 'http://127.0.0.1:8086').replace(/\/$/, '');
const mgmtUrl = (process.env.AOLO_RABBITMQ_MGMT_URL ?? 'http://127.0.0.1:15672').replace(/\/$/, '');
const rabbitUser = process.env.AOLO_RABBITMQ_USER ?? 'aolo';
const rabbitPass = process.env.AOLO_RABBITMQ_PASS ?? 'aolo123456';
const retryDelayMs = Number(process.env.AOLO_NOTIFY_MQ_RETRY_DELAY_MS ?? 2000);
const maxRetries = Number(process.env.AOLO_NOTIFY_MQ_MAX_RETRIES ?? 3);
const reportPath = process.env.AOLO_RABBITMQ_REPORT ?? '.tmp/rabbitmq-notify-report.json';
const startedAt = new Date().toISOString();
const results = [];

const VHOST = '%2F';
const QUEUE_REQUESTED = 'aolo.notify.requested';
const QUEUE_RETRY = 'aolo.notify.retry';
const QUEUE_DLQ = 'aolo.notify.dlq';
const EXCHANGE = 'aolo.notify.exchange';
const DLX = 'aolo.notify.dlx';
const MGMT_AUTH = `Basic ${Buffer.from(`${rabbitUser}:${rabbitPass}`).toString('base64')}`;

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

async function fetchJson(url, options) {
  const response = await fetch(url, options);
  const text = await response.text();
  let json = null;
  if (text) {
    try {
      json = JSON.parse(text);
    } catch {
      json = null;
    }
  }
  return { status: response.status, json, text };
}

async function callGateway(method, urlPath, { token, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  return fetchJson(`${baseUrl}${urlPath}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

function ok(result, label) {
  if (result.status !== 200 || result.json?.code !== 200) {
    throw new Error(`${label}: HTTP ${result.status} code=${result.json?.code} msg=${result.json?.msg ?? result.text.slice(0, 120)}`);
  }
  return result.json.data;
}

async function login(portal, username, password) {
  const result = await callGateway('POST', `/api/${portal}/auth/login`, { body: { username, password } });
  return ok(result, `login ${portal}/${username}`).token;
}

async function mgmt(method, urlPath, body) {
  const headers = { Authorization: MGMT_AUTH };
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  return fetchJson(`${mgmtUrl}${urlPath}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
}

async function getQueue(name) {
  const result = await mgmt('GET', `/api/queues/${VHOST}/${encodeURIComponent(name)}`);
  assert(result.status === 200 && result.json, `管理台队列 ${name} HTTP ${result.status}: ${result.text.slice(0, 120)}`);
  return result.json;
}

async function getExchange(name) {
  const result = await mgmt('GET', `/api/exchanges/${VHOST}/${encodeURIComponent(name)}`);
  assert(result.status === 200 && result.json, `管理台交换机 ${name} HTTP ${result.status}: ${result.text.slice(0, 120)}`);
  return result.json;
}

async function publishEnvelope(envelope, { routingKey = 'notify.requested', exchange = EXCHANGE, headers = {} } = {}) {
  const result = await mgmt('POST', `/api/exchanges/${VHOST}/${encodeURIComponent(exchange)}/publish`, {
    properties: {
      content_type: 'application/json',
      content_encoding: 'UTF-8',
      delivery_mode: 2,
      headers,
    },
    routing_key: routingKey,
    payload: JSON.stringify(envelope),
    payload_encoding: 'string',
  });
  assert(result.status === 200 && result.json?.routed === true,
    `publish ${exchange}/${routingKey} HTTP ${result.status} ${result.text.slice(0, 160)}`);
  return result.json;
}

async function fetchText(url) {
  const response = await fetch(url);
  const text = await response.text();
  assert(response.status === 200, `GET ${url} HTTP ${response.status}`);
  return text;
}

function metricSum(prometheusText, metricName, labelFilter = {}) {
  let total = 0;
  for (const rawLine of prometheusText.split(/\r?\n/)) {
    const line = rawLine.trim();
    if (!line.startsWith(`${metricName}{`) && !line.startsWith(`${metricName} `)) continue;
    const labels = {};
    let valueText;
    const braceStart = line.indexOf('{');
    if (braceStart >= 0) {
      const braceEnd = line.indexOf('}');
      if (braceEnd < 0) continue;
      const labelText = line.slice(braceStart + 1, braceEnd);
      const re = /([a-zA-Z_][a-zA-Z0-9_]*)="((?:[^"\\]|\\.)*)"/g;
      let match;
      while ((match = re.exec(labelText)) !== null) labels[match[1]] = match[2];
      valueText = line.slice(braceEnd + 1).trim().split(/\s+/)[0];
    } else {
      valueText = line.slice(metricName.length).trim().split(/\s+/)[0];
    }
    const matched = Object.entries(labelFilter).every(([key, value]) => labels[key] === value);
    if (matched) {
      const value = Number(valueText);
      if (!Number.isNaN(value)) total += value;
    }
  }
  return total;
}

async function snapshotMetrics() {
  const [notifyText, tradeText] = await Promise.all([
    fetchText(`${notifyOrigin}/actuator/prometheus`),
    fetchText(`${tradeOrigin}/actuator/prometheus`),
  ]);
  return {
    mqInserted: metricSum(notifyText, 'aolo_notify_mq_consumed_total', { result: 'inserted' }),
    mqDuplicate: metricSum(notifyText, 'aolo_notify_mq_consumed_total', { result: 'duplicate' }),
    mqInvalid: metricSum(notifyText, 'aolo_notify_mq_consumed_total', { result: 'invalid' }),
    mqError: metricSum(notifyText, 'aolo_notify_mq_consumed_total', { result: 'error' }),
    mqRetry: metricSum(notifyText, 'aolo_notify_mq_retry_total'),
    mqDlq: metricSum(notifyText, 'aolo_notify_mq_dlq_total'),
    mqPushOk: metricSum(notifyText, 'aolo_notify_mq_push_total', { result: 'ok' }),
    outboxPublished: metricSum(tradeText, 'aolo_notify_outbox_published_total'),
    outboxPending: metricSum(tradeText, 'aolo_notify_outbox_pending'),
  };
}

async function waitFor(check, timeoutMs = 15000, intervalMs = 500) {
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

function formatLocalDateTime(date = new Date()) {
  const pad = (n) => String(n).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T`
    + `${pad(date.getHours())}:${pad(date.getMinutes())}:${pad(date.getSeconds())}`;
}

async function notifications(token, portal, pageSize = 30) {
  const result = await callGateway('GET', `/api/${portal}/notifications?pageNum=1&pageSize=${pageSize}`, { token });
  const data = ok(result, `${portal} notifications`);
  return data?.list ?? [];
}

async function dlqMessages() {
  const result = await mgmt('POST', `/api/queues/${VHOST}/${encodeURIComponent(QUEUE_DLQ)}/get`, {
    count: 50,
    ackmode: 'ack_requeue_true',
    encoding: 'auto',
  });
  return Array.isArray(result.json) ? result.json : [];
}

async function purgeQueue(name) {
  try {
    await mgmt('DELETE', `/api/queues/${VHOST}/${encodeURIComponent(name)}/contents`);
  } catch {
    // 清理失败不覆盖主断言
  }
}

/**
 * 实时探测队列是否有可投递消息：管理台 /api/queues 的 messages/messages_ready 来自统计聚合快照
 * （默认 collect_statistics_interval≈5s，且队列空闲时陈旧快照可能停留数十秒），不能单独作为即时断言；
 * /get（ack_requeue_true）直接读取队列进程当前消息，不受统计滞后影响。
 */
async function queueHasReadyMessage(name) {
  const result = await mgmt('POST', `/api/queues/${VHOST}/${encodeURIComponent(name)}/get`, {
    count: 1,
    ackmode: 'ack_requeue_true',
    encoding: 'auto',
  });
  assert(result.status === 200, `实时探测队列 ${name} HTTP ${result.status}: ${result.text.slice(0, 120)}`);
  return Array.isArray(result.json) && result.json.length > 0;
}

/**
 * 等待队列真正空闲：实时探测无消息 + 管理台统计收敛为零；
 * 若实时探测已连续为空 8s 而管理台统计仍为陈旧快照，则以实时探测为准放行，避免统计滞后造成偶发误报。
 */
async function waitQueueIdle(name, timeoutMs = 25000, intervalMs = 500) {
  let last;
  let realtimeEmptySince = null;
  await waitFor(async () => {
    const queue = await getQueue(name);
    last = queue;
    const ready = queue.messages_ready ?? 0;
    const unacked = queue.messages_unacknowledged ?? 0;
    if (await queueHasReadyMessage(name)) {
      realtimeEmptySince = null;
      throw new Error(`队列 ${name} 仍有积压消息（实时探测）`);
    }
    if (ready === 0 && unacked === 0) return queue;
    if (realtimeEmptySince === null) realtimeEmptySince = Date.now();
    if (Date.now() - realtimeEmptySince >= 8000) {
      last = { ...queue, statsStale: true };
      return last;
    }
    throw new Error(`队列 ${name} 仍有消息: ready=${ready}, unacked=${unacked}`);
  }, timeoutMs, intervalMs);
  return last;
}

const adminToken = await login('platform', 'admin', 'admin123');
const merchantToken = await login('merchant', 'merchant01', '123456');
const buyerToken = await login('member', 'buyer01', '123456');
const buyerProfile = ok(await callGateway('GET', '/api/member/profile', { token: buyerToken }), 'buyer profile');
const buyerId = buyerProfile.id;
assert(typeof buyerId === 'number', `buyer profile 缺少 id: ${JSON.stringify(buyerProfile).slice(0, 120)}`);
const runId = Date.now().toString(36);
const created = { dlqPurged: false };

try {
  await run('RabbitMQ 管理台可用且通知拓扑（主队列/重试队列/DLQ/交换机）声明正确', async () => {
    const overview = await mgmt('GET', '/api/overview');
    assert(overview.status === 200 && overview.json?.rabbitmq_version,
      `管理台 /api/overview HTTP ${overview.status}: ${overview.text.slice(0, 120)}`);
    const [requested, retry, dlq] = await Promise.all([
      getQueue(QUEUE_REQUESTED), getQueue(QUEUE_RETRY), getQueue(QUEUE_DLQ),
    ]);
    assert(requested.durable === true, '主队列非 durable');
    assert(retry.durable === true, '重试队列非 durable');
    assert(dlq.durable === true, 'DLQ 非 durable');
    assert(requested.arguments?.['x-dead-letter-exchange'] === DLX, `主队列 DLX=${requested.arguments?.['x-dead-letter-exchange']}`);
    assert(requested.arguments?.['x-dead-letter-routing-key'] === 'notify.dead', '主队列 DLK 非 notify.dead');
    assert(retry.arguments?.['x-dead-letter-exchange'] === EXCHANGE, `重试队列 DLX=${retry.arguments?.['x-dead-letter-exchange']}`);
    assert(retry.arguments?.['x-dead-letter-routing-key'] === 'notify.requested', '重试队列 DLK 非 notify.requested');
    const [exchange, dlx] = await Promise.all([getExchange(EXCHANGE), getExchange(DLX)]);
    assert(exchange.type === 'direct' && exchange.durable === true, `主交换机类型/持久化异常: ${exchange.type}/${exchange.durable}`);
    assert(dlx.type === 'direct' && dlx.durable === true, `DLX 类型/持久化异常: ${dlx.type}/${dlx.durable}`);
    return `RabbitMQ ${overview.json.rabbitmq_version}; 主队列/重试队列/DLQ 均 durable`;
  });

  await run('Outbox → RabbitMQ → notify 端到端（提现申请/驳回经 MQ 落库并推送）', async () => {
    const before = await snapshotMetrics();
    const platformMaxBefore = Math.max(0, ...(await notifications(adminToken, 'platform', 10)).map((item) => item.id ?? 0));
    const merchantMaxBefore = Math.max(0, ...(await notifications(merchantToken, 'merchant', 10)).map((item) => item.id ?? 0));
    const ackBefore = (await getQueue(QUEUE_REQUESTED)).message_stats?.ack ?? 0;

    const applyId = ok(await callGateway('POST', '/api/merchant/withdrawals', {
      token: merchantToken,
      body: { amount: 10.0, accountName: '极客数码', accountNo: '6222000011112222', bankName: '招商银行' },
    }), 'withdraw apply');
    assert(applyId, '提现申请未返回 applyId');

    const platformItem = await waitFor(async () => {
      const list = await notifications(adminToken, 'platform', 20);
      const hit = list.find((item) => (item.id ?? 0) > platformMaxBefore && item.type === 'WITHDRAW_APPLY');
      if (!hit) throw new Error('平台尚未收到 WITHDRAW_APPLY 通知');
      return hit;
    }, 10000, 300);
    assert(!!platformItem.bizNo, 'WITHDRAW_APPLY 通知缺少 bizNo');

    ok(await callGateway('POST', `/api/platform/withdrawals/${applyId}/audit`, {
      token: adminToken,
      body: { action: 'REJECT', remark: 'Phase 4.3 MQ 回归：驳回' },
    }), 'reject withdrawal');

    const merchantItem = await waitFor(async () => {
      const list = await notifications(merchantToken, 'merchant', 20);
      const hit = list.find((item) => (item.id ?? 0) > merchantMaxBefore && item.type === 'WITHDRAW_REJECTED');
      if (!hit) throw new Error('商家尚未收到 WITHDRAW_REJECTED 通知');
      return hit;
    }, 10000, 300);

    const after = await waitFor(async () => {
      const snapshot = await snapshotMetrics();
      const ackNow = (await getQueue(QUEUE_REQUESTED)).message_stats?.ack ?? 0;
      if (snapshot.mqInserted < before.mqInserted + 2) throw new Error(`mq inserted 增量不足: ${before.mqInserted}→${snapshot.mqInserted}`);
      if (snapshot.outboxPublished < before.outboxPublished + 2) throw new Error(`outbox published 增量不足: ${before.outboxPublished}→${snapshot.outboxPublished}`);
      if (ackNow < ackBefore + 2) throw new Error(`主队列 ack 增量不足: ${ackBefore}→${ackNow}`);
      if (snapshot.outboxPending > 0) throw new Error(`outbox pending=${snapshot.outboxPending}`);
      return { ...snapshot, ackNow };
    }, 12000, 500);

    const queueAfter = await getQueue(QUEUE_REQUESTED);
    assert((queueAfter.messages_ready ?? 0) === 0 && (queueAfter.messages_unacknowledged ?? 0) === 0,
      `主队列未清空: ready=${queueAfter.messages_ready}, unacked=${queueAfter.messages_unacknowledged}`);
    return `applyId=${applyId}; mq.inserted ${before.mqInserted}→${after.mqInserted}; outbox.published ${before.outboxPublished}→${after.outboxPublished}; queue.ack ${ackBefore}→${after.ackNow}; pending=0`;
  });

  const dedupeKey = `P43-DEDUPE-${runId}`;
  const dedupeBizNo = `P43-DEDUPE-${runId}`;
  const dedupeEventId1 = `p43-e-${runId}-1`;
  const dedupeEventId2 = `p43-e-${runId}-2`;
  const dedupePayload = {
    receiverType: 'MEMBER',
    receiverId: buyerId,
    type: 'P43_TEST',
    title: 'Phase 4.3 MQ 幂等测试',
    content: '直接发布到 RabbitMQ 的通知事件用于验证幂等消费',
    bizType: 'TEST',
    bizNo: dedupeBizNo,
    dedupeKey,
    createTime: formatLocalDateTime(),
  };
  const dedupeEnvelope = {
    eventId: dedupeEventId1,
    eventType: 'NOTIFICATION_REQUESTED',
    payload: JSON.stringify(dedupePayload),
    createdAt: formatLocalDateTime(),
  };

  await run('幂等消费：重复投递同 dedupeKey 仅落库 1 条且 duplicate 指标增加', async () => {
    const before = await snapshotMetrics();
    const publishResult = await publishEnvelope(dedupeEnvelope, { headers: { 'x-event-id': dedupeEventId1 } });
    assert(publishResult.routed === true, '合法消息未被路由');
    const found = await waitFor(async () => {
      const list = await notifications(buyerToken, 'member', 50);
      const hits = list.filter((item) => item.bizNo === dedupeBizNo);
      if (hits.length === 0) throw new Error('买家尚未收到直发 MQ 通知');
      return hits;
    }, 10000, 300);
    assert(found.length === 1, `首条通知应仅 1 条，实际 ${found.length}`);
    assert(found[0].title === 'Phase 4.3 MQ 幂等测试', `通知标题不符: ${found[0].title}`);
    const insertedMetric = await waitFor(async () => {
      const snapshot = await snapshotMetrics();
      if (snapshot.mqInserted < before.mqInserted + 1) throw new Error(`mq.inserted 未增加: ${before.mqInserted}→${snapshot.mqInserted}`);
      return snapshot;
    }, 8000, 300);

    const duplicateEnvelope = { ...dedupeEnvelope, eventId: dedupeEventId2 };
    const publishAgain = await publishEnvelope(duplicateEnvelope, { headers: { 'x-event-id': dedupeEventId2 } });
    assert(publishAgain.routed === true, '重复消息未被路由');
    const afterDuplicate = await waitFor(async () => {
      const snapshot = await snapshotMetrics();
      if (snapshot.mqDuplicate < before.mqDuplicate + 1) {
        throw new Error(`mq.duplicate 未增加: ${before.mqDuplicate}→${snapshot.mqDuplicate}`);
      }
      return snapshot;
    }, 8000, 300);
    await new Promise((resolve) => setTimeout(resolve, 600));
    const finalList = await notifications(buyerToken, 'member', 50);
    const finalHits = finalList.filter((item) => item.bizNo === dedupeBizNo);
    assert(finalHits.length === 1, `重复消息后通知应为 1 条，实际 ${finalHits.length}`);
    assert(duplicateEnvelope.eventId !== dedupeEnvelope.eventId, '重复消息 eventId 应不同');
    return `bizNo=${dedupeBizNo}; 通知条数=1; mq.inserted +${insertedMetric.mqInserted - before.mqInserted}; mq.duplicate ${before.mqDuplicate}→${afterDuplicate.mqDuplicate}`;
  });

  await run('消费重试 → 死信队列（必失败消息重试耗尽进 DLQ，带重试次数与最后错误）', async () => {
    const before = await snapshotMetrics();
    const poisonEventId = `p43-poison-${runId}`;
    const poisonPayload = {
      receiverType: 'MEMBER',
      receiverId: buyerId,
      type: 'P43_POISON',
      title: `毒消息-${runId}-${'超'.repeat(120)}`,
      content: 'title 超过 varchar(100)，每次落库失败，用于验证重试与 DLQ',
      bizType: 'TEST',
      bizNo: `P43-POISON-${runId}`,
      dedupeKey: `P43-POISON-${runId}`,
      createTime: formatLocalDateTime(),
    };
    const poisonEnvelope = {
      eventId: poisonEventId,
      eventType: 'NOTIFICATION_REQUESTED',
      payload: JSON.stringify(poisonPayload),
      createdAt: formatLocalDateTime(),
    };
    const published = await publishEnvelope(poisonEnvelope, { headers: { 'x-event-id': poisonEventId } });
    assert(published.routed === true, '毒消息未被路由');

    const timeoutMs = Math.max(15000, maxRetries * retryDelayMs + 12000);
    const snapshot = await waitFor(async () => {
      const now = await snapshotMetrics();
      const retryDelta = now.mqRetry - before.mqRetry;
      const errorDelta = now.mqError - before.mqError;
      const dlqDelta = now.mqDlq - before.mqDlq;
      if (retryDelta < maxRetries) throw new Error(`mq.retry 增量不足: ${retryDelta}/${maxRetries}`);
      if (errorDelta < maxRetries + 1) throw new Error(`mq.error 增量不足: ${errorDelta}/${maxRetries + 1}`);
      if (dlqDelta < 1) throw new Error(`mq.dlq 未增加: ${dlqDelta}`);
      return { ...now, retryDelta, errorDelta, dlqDelta };
    }, timeoutMs, 500);

    const dlqItem = await waitFor(async () => {
      const list = await dlqMessages();
      const hit = list.find((message) => {
        const headers = message.properties?.headers ?? {};
        if (headers['x-event-id'] === poisonEventId) return true;
        try {
          return JSON.parse(message.payload ?? '{}').eventId === poisonEventId;
        } catch {
          return false;
        }
      });
      if (!hit) throw new Error('DLQ 中尚未出现毒消息');
      return hit;
    }, 8000, 400);
    const headers = dlqItem.properties?.headers ?? {};
    assert(Number(headers['x-retry-count']) === maxRetries,
      `DLQ x-retry-count=${headers['x-retry-count']}，期望 ${maxRetries}`);
    assert(typeof headers['x-last-error'] === 'string' && headers['x-last-error'].length > 0,
      'DLQ 消息缺少 x-last-error');
    assert(typeof headers['x-failed-at'] === 'string' && headers['x-failed-at'].length > 0,
      'DLQ 消息缺少 x-failed-at');

    // 管理台队列统计有数秒聚合滞后，用轮询等待统计收敛到空闲（毒消息进 DLQ 时其重试链实际已结束）
    await waitQueueIdle(QUEUE_RETRY);
    await waitQueueIdle(QUEUE_REQUESTED);
    return `eventId=${poisonEventId}; error +${snapshot.errorDelta}; retry +${snapshot.retryDelta}; dlq +${snapshot.dlqDelta}; DLQ x-retry-count=${headers['x-retry-count']} x-last-error=${String(headers['x-last-error']).slice(0, 48)}`;
  });

  await run('队列健康：主队列/重试队列无积压且 DLQ 清理完成', async () => {
    await purgeQueue(QUEUE_DLQ);
    await purgeQueue(QUEUE_RETRY);
    created.dlqPurged = true;
    await waitQueueIdle(QUEUE_REQUESTED);
    await waitQueueIdle(QUEUE_RETRY);
    await waitQueueIdle(QUEUE_DLQ);
    // 再等待一个完整统计刷新周期后复核，避免「陈旧快照恰好为 0」或循环重试再次堆积
    await new Promise((resolve) => setTimeout(resolve, 6000));
    await waitQueueIdle(QUEUE_REQUESTED);
    await waitQueueIdle(QUEUE_RETRY);
    await waitQueueIdle(QUEUE_DLQ);
    return `主队列/重试队列/DLQ 均空闲（DLQ 测试消息已清理）`;
  });
} finally {
  // 异常退出也清理测试遗留的重试/死信消息（不影响主队列正常消息）
  await purgeQueue(QUEUE_DLQ);
  await purgeQueue(QUEUE_RETRY);
}

const summary = {
  total: results.length,
  passed: results.filter((item) => item.passed).length,
  failed: results.filter((item) => !item.passed).length,
};
const reportFile = path.resolve(reportPath);
fs.mkdirSync(path.dirname(reportFile), { recursive: true });
fs.writeFileSync(reportFile, JSON.stringify({
  startedAt,
  baseUrl,
  notifyOrigin,
  tradeOrigin,
  mgmtUrl,
  retryDelayMs,
  maxRetries,
  summary,
  results,
}, null, 2), 'utf8');
console.log(`SUMMARY ${summary.passed}/${summary.total} passed; failed=${summary.failed}`);
console.log(`Report: ${reportFile}`);
if (summary.failed > 0) {
  process.exitCode = 1;
}
