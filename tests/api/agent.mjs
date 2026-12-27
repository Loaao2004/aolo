/**
 * 智能 Agent 客服端到端接口回归（经网关 8081）：
 * - 平台超管新增/掩码/测试连接/删除 OpenAI 兼容厂商（脚本内置 mock 模型服务，无需真实 Key）
 * - 游客商品推荐（工具调用 searchProducts + action 链接）、游客问订单（NEED_LOGIN + 去登录按钮）
 * - 登录买家查订单（工具调用 listMyOrders + 真实订单链接）、越权访问他人会话 404
 * - 转人工（按钮/关键词）→ 平台端“用户已要求人工服务”标记与筛选 → 买家恢复智能客服
 * - 多厂商故障切换（高权重故障厂商先被选中、失败后自动切到健康 mock）与连续失败熔断冷却
 * - 回答点赞/点踩反馈闭环、知识库在线新增/编辑/删除/恢复默认/重建索引、RAG 评测集与未命中记录
 * - 无启用厂商提示
 * 运行：node tests/api/agent.mjs
 */
import http from 'node:http';
import fs from 'node:fs';
import path from 'node:path';

const baseUrl = (process.env.AOLO_BASE_URL ?? 'http://127.0.0.1:8081').replace(/\/$/, '');
const mockPort = Number(process.env.AOLO_AGENT_MOCK_PORT ?? 18090);
const mockHost = process.env.AOLO_AGENT_MOCK_HOST ?? 'host.docker.internal';
const mockApiKey = 'mock-key-123456';
const reportPath = process.env.AOLO_AGENT_REPORT ?? '.tmp/agent-report.json';

const results = [];
const createdProviderIds = [];
const pausedProviderIds = [];

function sleep(ms) {
  return new Promise((resolve) => setTimeout(resolve, ms));
}

function check(condition, message) {
  if (!condition) throw new Error(message);
}

async function step(name, fn) {
  const begin = Date.now();
  try {
    await fn();
    results.push({ name, status: 'PASS', durationMs: Date.now() - begin });
    console.log(`[PASS] ${name}`);
  } catch (error) {
    results.push({ name, status: 'FAIL', durationMs: Date.now() - begin, message: error?.message ?? String(error) });
    console.error(`[FAIL] ${name}: ${error?.message ?? error}`);
  }
}

// ==================== mock OpenAI 兼容服务 ====================

const mockState = { calls: 0, authHeaders: [], summaryInjected: 0 };

function startMockProvider() {
  const server = http.createServer(async (req, res) => {
    if (req.method !== 'POST' || !req.url.endsWith('/chat/completions')) {
      res.writeHead(404, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ error: { message: 'not found' } }));
      return;
    }
    let raw = '';
    for await (const chunk of req) raw += chunk;
    let body = {};
    try {
      body = JSON.parse(raw);
    } catch {
      body = {};
    }
    mockState.calls += 1;
    const auth = req.headers.authorization || '';
    mockState.authHeaders.push(auth);
    if (auth !== `Bearer ${mockApiKey}`) {
      res.writeHead(401, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({ error: { message: 'invalid api key' } }));
      return;
    }
    if (!body.stream) {
      res.writeHead(200, { 'Content-Type': 'application/json' });
      res.end(JSON.stringify({
        id: 'mock-chat',
        choices: [{ index: 0, message: { role: 'assistant', content: 'pong' }, finish_reason: 'stop' }],
      }));
      return;
    }

    res.writeHead(200, {
      'Content-Type': 'text/event-stream',
      'Cache-Control': 'no-cache',
      Connection: 'keep-alive',
    });
    const send = (payload) => res.write(`data: ${JSON.stringify(payload)}\n\n`);
    const finish = () => {
      send({ choices: [{ index: 0, delta: {}, finish_reason: 'stop' }] });
      send({ usage: { prompt_tokens: 32, completion_tokens: 16 } });
      res.write('data: [DONE]\n\n');
      res.end();
    };
    const messages = Array.isArray(body.messages) ? body.messages : [];
    const last = messages[messages.length - 1] || {};
    const systemText = String((messages[0] && messages[0].role === 'system' ? messages[0].content : '') || '');

    // 长对话摘要请求：系统提示词带【摘要任务】标记，返回固定摘要文本
    if (systemText.includes('【摘要任务】')) {
      const summaryText = 'MOCK_SUMMARY：用户此前咨询过平台规则与售后问题，客服已给出指引。';
      send({ choices: [{ index: 0, delta: { role: 'assistant', content: '' } }] });
      send({ choices: [{ index: 0, delta: { content: summaryText } }] });
      finish();
      return;
    }
    if (systemText.includes('【历史对话摘要】')) {
      mockState.summaryInjected += 1;
    }

    if (last.role === 'tool') {
      const text = 'MOCK_FINAL：已根据查询结果为您解答，请点击下方按钮查看详情。';
      send({ choices: [{ index: 0, delta: { role: 'assistant', content: '' } }] });
      for (const part of [text.slice(0, 14), text.slice(14)]) {
        send({ choices: [{ index: 0, delta: { content: part } }] });
        await sleep(30);
      }
      finish();
      return;
    }

    const userText = last.role === 'user' ? String(last.content || '') : '';
    if (userText.includes('订单') || userText.includes('退款')) {
      const toolName = userText.includes('退款') ? 'listMyAfterSales' : 'listMyOrders';
      send({
        choices: [{
          index: 0,
          delta: {
            role: 'assistant',
            tool_calls: [{ index: 0, id: 'call_mock_order', type: 'function', function: { name: toolName, arguments: '{}' } }],
          },
        }],
      });
      send({ choices: [{ index: 0, delta: {}, finish_reason: 'tool_calls' }] });
      res.write('data: [DONE]\n\n');
      res.end();
      return;
    }
    if (userText.includes('推荐') || userText.includes('耳机')) {
      send({
        choices: [{
          index: 0,
          delta: {
            role: 'assistant',
            tool_calls: [{ index: 0, id: 'call_mock_product', type: 'function', function: { name: 'searchProducts', arguments: '{"keyword":"耳机"}' } }],
          },
        }],
      });
      send({ choices: [{ index: 0, delta: {}, finish_reason: 'tool_calls' }] });
      res.write('data: [DONE]\n\n');
      res.end();
      return;
    }
    const text = 'MOCK_ANSWER：您好，我是测试模型，已收到您的问题。';
    send({ choices: [{ index: 0, delta: { role: 'assistant', content: '' } }] });
    for (const part of [text.slice(0, 12), text.slice(12)]) {
      send({ choices: [{ index: 0, delta: { content: part } }] });
      await sleep(25);
    }
    finish();
  });
  return new Promise((resolve, reject) => {
    server.once('error', reject);
    server.listen(mockPort, '0.0.0.0', () => resolve(server));
  });
}

// ==================== HTTP / SSE 辅助 ====================

async function api(method, urlPath, { token, guestId, body } = {}) {
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (guestId) headers['X-Guest-Id'] = guestId;
  if (body !== undefined) headers['Content-Type'] = 'application/json';
  const response = await fetch(`${baseUrl}${urlPath}`, {
    method,
    headers,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const text = await response.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : null;
  } catch {
    json = null;
  }
  return { status: response.status, json, text };
}

function parseSseBlock(block) {
  let event = 'message';
  const dataLines = [];
  for (const line of block.split('\n')) {
    if (line.startsWith('event:')) event = line.slice(6).trim();
    else if (line.startsWith('data:')) dataLines.push(line.slice(5).trim());
  }
  if (!dataLines.length) return null;
  let data = null;
  try {
    data = JSON.parse(dataLines.join('\n'));
  } catch {
    data = { text: dataLines.join('\n') };
  }
  return { event, data };
}

/** 发送消息并解析 SSE；若返回 JSON 业务错误（如 404/429/503）则放在 json 字段中。 */
async function chat({ token, guestId, conversationNo, content }) {
  const headers = { 'Content-Type': 'application/json', 'X-Guest-Id': guestId || 'guest-e2e-default' };
  if (token) headers.Authorization = `Bearer ${token}`;
  const response = await fetch(`${baseUrl}/api/agent/conversations/${conversationNo}/messages`, {
    method: 'POST',
    headers,
    body: JSON.stringify({ content }),
  });
  const contentType = response.headers.get('content-type') || '';
  if (contentType.includes('application/json')) {
    const json = await response.json().catch(() => null);
    return { status: response.status, contentType, events: [], json };
  }
  const events = [];
  const reader = response.body.getReader();
  const decoder = new TextDecoder('utf-8');
  let buffer = '';
  while (true) {
    const { done, value } = await reader.read();
    if (done) break;
    buffer += decoder.decode(value, { stream: true });
    buffer = buffer.replace(/\r\n/g, '\n');
    let boundary = buffer.indexOf('\n\n');
    while (boundary >= 0) {
      const parsed = parseSseBlock(buffer.slice(0, boundary));
      if (parsed) events.push(parsed);
      buffer = buffer.slice(boundary + 2);
      boundary = buffer.indexOf('\n\n');
    }
  }
  return { status: response.status, contentType, events, json: null };
}

function concatDelta(events) {
  return events.filter((e) => e.event === 'delta').map((e) => e.data?.text || '').join('');
}

function findEvents(events, name) {
  return events.filter((e) => e.event === name);
}

function allLinks(events) {
  return findEvents(events, 'action').flatMap((e) => (Array.isArray(e.data?.links) ? e.data.links : []));
}

// ==================== 主流程 ====================

const guestId = 'guest-e2e-0001';

async function cleanupTestProviders(adminToken) {
  if (!adminToken) return;
  const listed = await api('GET', '/api/platform/agent/providers', { token: adminToken });
  const rows = listed.json?.data;
  if (!Array.isArray(rows)) return;
  for (const row of rows) {
    if (String(row.name || '').startsWith('E2E Mock')) {
      await api('DELETE', `/api/platform/agent/providers/${row.id}`, { token: adminToken });
    }
  }
}

/** 清理测试期间对知识库的改动：删除 E2E 自定义文档，并还原被人工编辑过的内置文档。 */
async function cleanupTestKb(adminToken) {
  if (!adminToken) return;
  const docs = await api('GET', '/api/platform/agent/kb/documents', { token: adminToken });
  const rows = docs.json?.data?.documents;
  if (!Array.isArray(rows)) return;
  for (const row of rows) {
    if (row.sourceType === 'CUSTOM' && String(row.title || '').startsWith('运费补贴补充规则')) {
      await api('DELETE', `/api/platform/agent/kb/documents/${row.id}`, { token: adminToken }).catch(() => {});
    }
    if (row.sourceKey === 'invoice-rules' && row.manualEdited) {
      await api('POST', `/api/platform/agent/kb/documents/${row.id}/reset`, { token: adminToken }).catch(() => {});
    }
  }
}

/** 测试期间临时停用其他真实厂商，避免请求被随机分流到真实模型导致断言不稳定；测试结束恢复启用。 */
async function pauseOtherProviders(adminToken) {
  const listed = await api('GET', '/api/platform/agent/providers', { token: adminToken });
  const rows = listed.json?.data;
  if (!Array.isArray(rows)) return;
  for (const row of rows) {
    if (row.enabled && !String(row.name || '').startsWith('E2E Mock')) {
      const toggled = await api('POST', `/api/platform/agent/providers/${row.id}/toggle`, { token: adminToken });
      if (toggled.json?.code === 200) pausedProviderIds.push(row.id);
    }
  }
}

async function restorePausedProviders(adminToken) {
  for (const id of [...pausedProviderIds]) {
    await api('POST', `/api/platform/agent/providers/${id}/toggle`, { token: adminToken }).catch(() => {});
  }
  pausedProviderIds.length = 0;
}

let mockServer = null;
let adminToken = null;

try {
  mockServer = await startMockProvider();
  console.log(`[INFO] mock OpenAI provider listening on ${mockPort}`);

  // 1. 平台超管登录并配置模型厂商
  const adminLogin = await api('POST', '/api/platform/auth/login', { body: { username: 'admin', password: 'admin123' } });
  adminToken = adminLogin.json?.data?.token;
  check(Boolean(adminToken), `平台超管登录失败: ${adminLogin.text}`);

  await cleanupTestProviders(adminToken);
  await pauseOtherProviders(adminToken);

  let healthyProviderId = null;
  await step('平台端：新增 OpenAI 兼容厂商并回显掩码 Key', async () => {
    const created = await api('POST', '/api/platform/agent/providers', {
      token: adminToken,
      body: {
        name: 'E2E Mock 主力',
        baseUrl: `http://${mockHost}:${mockPort}/v1`,
        model: 'mock-chat',
        apiKey: mockApiKey,
        weight: 1,
        timeoutMs: 15000,
        enabled: true,
        sortOrder: 0,
      },
    });
    check(created.json?.code === 200, `新增厂商失败: ${created.text}`);
    healthyProviderId = created.json.data.id;
    createdProviderIds.push(healthyProviderId);
    check(created.json.data.apiKeyMask === '****3456', `掩码异常: ${created.json.data.apiKeyMask}`);
    check(!created.text.includes(mockApiKey), '响应不应包含明文 API Key');
    check(!('apiKeyCipher' in created.json.data), '响应不应包含密文字段');
  });

  await step('平台端：厂商列表只返回掩码且不泄露明文', async () => {
    const listed = await api('GET', '/api/platform/agent/providers', { token: adminToken });
    check(listed.json?.code === 200, `查询列表失败: ${listed.text}`);
    const row = listed.json.data.find((p) => p.id === healthyProviderId);
    check(Boolean(row), '列表缺少刚创建厂商');
    check(row.apiKeyMask === '****3456', '列表掩码异常');
    check(!listed.text.includes(mockApiKey), '列表不应包含明文 Key');
    check(!listed.text.includes('apiKeyCipher'), '列表不应包含密文');
  });

  await step('平台端：测试连接成功返回耗时', async () => {
    const tested = await api('POST', `/api/platform/agent/providers/${healthyProviderId}/test`, { token: adminToken });
    check(tested.json?.code === 200 && tested.json.data.ok === true, `测试连接失败: ${tested.text}`);
    check(typeof tested.json.data.latencyMs === 'number', '缺少 latencyMs');
  });

  // MCP Server 协议测试（JSON-RPC 2.0 over Streamable HTTP）
  await step('MCP：initialize / notifications/initialized / tools/list 握手与工具发现', async () => {
    const init = await api('POST', '/api/agent/mcp', {
      guestId,
      body: {
        jsonrpc: '2.0',
        id: 1,
        method: 'initialize',
        params: { protocolVersion: '2025-06-18', capabilities: {}, clientInfo: { name: 'e2e-test', version: '1.0.0' } },
      },
    });
    check(init.json?.jsonrpc === '2.0' && init.json?.result?.serverInfo?.name === 'aolo-mcp-server', `initialize 异常: ${init.text}`);
    check(init.json.result.protocolVersion === '2025-06-18', 'protocolVersion 未协商');
    check(Boolean(init.json.result.capabilities?.tools), 'capabilities 缺少 tools');

    const notif = await fetch(`${baseUrl}/api/agent/mcp`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', 'X-Guest-Id': guestId },
      body: JSON.stringify({ jsonrpc: '2.0', method: 'notifications/initialized' }),
    });
    check(notif.status === 202, `notifications/initialized 应返回 202，实际 ${notif.status}`);

    const listed = await api('POST', '/api/agent/mcp', {
      guestId,
      body: { jsonrpc: '2.0', id: 2, method: 'tools/list', params: {} },
    });
    const tools = listed.json?.result?.tools || [];
    check(tools.length === 10, `MCP 工具数应为 10，实际 ${tools.length}`);
    const search = tools.find((t) => t.name === 'searchProducts');
    check(Boolean(search?.inputSchema?.properties), 'tools/list 缺少 inputSchema');
    check(tools.some((t) => t.name === 'listMyOrders'), 'tools/list 缺少 listMyOrders');
  });

  await step('MCP：tools/call 游客商品搜索与未登录 NEED_LOGIN', async () => {
    const searched = await api('POST', '/api/agent/mcp', {
      guestId,
      body: { jsonrpc: '2.0', id: 3, method: 'tools/call', params: { name: 'searchProducts', arguments: { keyword: '耳机' } } },
    });
    const structured = searched.json?.result?.structuredContent;
    check(structured?.needLogin === false, `商品搜索 structuredContent 异常: ${searched.text.slice(0, 200)}`);
    check(String(structured?.resultForModel).includes('items'), '商品搜索结果缺少 items');
    check(Array.isArray(searched.json.result.content) && searched.json.result.content[0].type === 'text', 'MCP content 格式异常');
    check(Array.isArray(structured.links) && structured.links.some((l) => String(l.url).startsWith('/products')), 'MCP 结果缺少商品链接');

    const orders = await api('POST', '/api/agent/mcp', {
      guestId,
      body: { jsonrpc: '2.0', id: 4, method: 'tools/call', params: { name: 'listMyOrders', arguments: {} } },
    });
    const orderStructured = orders.json?.result?.structuredContent;
    check(orderStructured?.needLogin === true, '游客调用订单工具应返回 needLogin=true');
    check(String(orderStructured?.resultForModel).includes('NEED_LOGIN'), '未登录结果缺少 NEED_LOGIN');

    const unknown = await api('POST', '/api/agent/mcp', {
      guestId,
      body: { jsonrpc: '2.0', id: 5, method: 'tools/call', params: { name: 'notExistsTool', arguments: {} } },
    });
    check(unknown.json?.error?.code === -32602, `未知工具应返回 -32602: ${unknown.text}`);
  });

  await step('MCP：协议错误码（-32601 / -32600 / -32700）与端点限流 429', async () => {
    const unknownMethod = await api('POST', '/api/agent/mcp', {
      guestId,
      body: { jsonrpc: '2.0', id: 6, method: 'resources/list' },
    });
    check(unknownMethod.json?.error?.code === -32601, `未知方法应返回 -32601: ${unknownMethod.text}`);

    const invalid = await api('POST', '/api/agent/mcp', { guestId, body: { jsonrpc: '2.0', id: 7 } });
    check(invalid.json?.error?.code === -32600, `缺少 method 应返回 -32600: ${invalid.text}`);

    const parseErr = await api('POST', '/api/agent/mcp', { guestId, body: [1, 2, 3] });
    check(parseErr.json?.error?.code === -32700, `非对象请求应返回 -32700: ${parseErr.text}`);

    // 限流：用独立游客身份连续 ping，超过每分钟上限后返回 HTTP 429 + JSON-RPC 错误
    const limitGuest = 'guest-e2e-mcp-limit';
    let rateLimited = false;
    for (let i = 0; i < 70; i++) {
      const res = await api('POST', '/api/agent/mcp', {
        guestId: limitGuest,
        body: { jsonrpc: '2.0', id: i + 1, method: 'ping' },
      });
      if (res.status === 429) {
        check(res.json?.error?.code === -32000, `限流响应应为 JSON-RPC 错误: ${res.text}`);
        rateLimited = true;
        break;
      }
    }
    check(rateLimited, 'MCP 端点超过每分钟限流后应返回 429');
    // 其他身份不受影响
    const other = await api('POST', '/api/agent/mcp', { guestId, body: { jsonrpc: '2.0', id: 100, method: 'ping' } });
    check(other.status === 200 && other.json?.result && Object.keys(other.json.result).length === 0,
      `其他身份不应被限流: ${other.status}/${other.text}`);
  });

  // 2. 游客：通用问答（工具调用 + 跳转链接）
  let guestConvNo = null;
  let guestAssistantId = null;
  let memberAssistantId = null;
  await step('游客：新建会话并询问商品推荐（工具调用 + action 商品链接）', async () => {
    const created = await api('POST', '/api/agent/conversations', { guestId });
    check(created.json?.code === 200, `游客建会话失败: ${created.text}`);
    guestConvNo = created.json.data.conversationNo;
    const before = mockState.calls;
    const res = await chat({ guestId, conversationNo: guestConvNo, content: '推荐一款耳机' });
    check(res.events.length > 0, `未收到 SSE 事件（ctype=${res.contentType} status=${res.status}）`);
    const toolEvents = findEvents(res.events, 'tool');
    check(toolEvents.some((e) => e.data?.name === 'searchProducts'), '未触发 searchProducts 工具事件');
    const delta = concatDelta(res.events);
    check(delta.includes('MOCK_FINAL'), `回答内容异常: ${delta}`);
    const done = findEvents(res.events, 'done')[0];
    check(done?.data?.status === 'ACTIVE', 'done 事件状态异常');
    check(done?.data?.providerName === 'E2E Mock 主力', `done 厂商异常: ${JSON.stringify(done?.data)}`);
    check(typeof done?.data?.assistantMessageId === 'number', 'done 事件缺少 assistantMessageId');
    guestAssistantId = done.data.assistantMessageId;
    const links = allLinks(res.events);
    check(links.some((l) => String(l.url).startsWith('/products')), `缺少商品跳转链接: ${JSON.stringify(links)}`);
    check(mockState.calls - before >= 2, '应至少调用模型两轮（工具调用 + 总结）');
  });

  await step('游客：询问订单被要求登录（NEED_LOGIN + 去登录按钮）', async () => {
    const res = await chat({ guestId, conversationNo: guestConvNo, content: '我的订单到哪了' });
    const toolEvents = findEvents(res.events, 'tool');
    check(toolEvents.some((e) => e.data?.name === 'listMyOrders'), '未触发 listMyOrders 工具');
    const links = allLinks(res.events);
    check(links.some((l) => String(l.url).startsWith('/login')), `缺少去登录按钮: ${JSON.stringify(links)}`);
    const done = findEvents(res.events, 'done')[0];
    check(done?.data?.status === 'ACTIVE', 'done 事件缺失');
  });

  await step('游客：历史消息接口返回用户与助手消息', async () => {
    const history = await api('GET', `/api/agent/conversations/${guestConvNo}/messages`, { guestId });
    check(history.json?.code === 200, `查询历史失败: ${history.text}`);
    const roles = history.json.data.messages.map((m) => m.role);
    check(roles.filter((r) => r === 'USER').length === 2, `用户消息数异常: ${JSON.stringify(roles)}`);
    check(roles.includes('ASSISTANT'), '缺少助手消息');
    const withLinks = history.json.data.messages.find((m) => m.role === 'ASSISTANT' && Array.isArray(m.links) && m.links.length > 0);
    check(Boolean(withLinks), '历史消息应保留助手回答的跳转链接');
    check(withLinks.links.some((l) => String(l.url).startsWith('/products')), '历史跳转链接缺少商品路径');
  });

  await step('RAG：规则类问题命中知识库来源并随消息与历史返回；商品推荐不误召回', async () => {
    const created = await api('POST', '/api/agent/conversations', { guestId });
    const convNo = created.json.data.conversationNo;
    const res = await chat({ guestId, conversationNo: convNo, content: '平台规则里售后是怎么规定的' });
    const rag = findEvents(res.events, 'rag')[0];
    check(Boolean(rag), '规则类问题未收到 rag 事件');
    const titles = (rag.data?.sources || []).map((s) => s.title);
    check(titles.includes('售后与退款规则'), `RAG 来源异常: ${JSON.stringify(titles)}`);
    check(concatDelta(res.events).includes('MOCK_ANSWER'), 'RAG 对话回答异常');

    const historyRes = await api('GET', `/api/agent/conversations/${convNo}/messages`, { guestId });
    const lastAssistant = [...historyRes.json.data.messages].reverse().find((m) => m.role === 'ASSISTANT');
    check(Array.isArray(lastAssistant?.sources) && lastAssistant.sources.some((s) => s.title === '售后与退款规则'),
      '买家历史消息未保留 RAG 来源');

    const detail = await api('GET', `/api/platform/agent/conversations/${convNo}`, { token: adminToken });
    const platformAssistant = [...detail.json.data.messages].reverse().find((m) => m.role === 'ASSISTANT');
    check(Array.isArray(platformAssistant?.sources) && platformAssistant.sources.some((s) => s.title === '售后与退款规则'),
      '平台端会话详情缺少 RAG 来源');

    const productRes = await chat({ guestId, conversationNo: convNo, content: '推荐一款耳机' });
    check(findEvents(productRes.events, 'rag').length === 0, '商品推荐问题不应命中规则知识库');
    check(findEvents(productRes.events, 'tool').some((e) => e.data?.name === 'searchProducts'), '商品推荐应走工具调用');
  });

  await step('平台端：Agent 运行总览、知识库文档/分块查看与检索测试', async () => {
    const anon = await api('GET', '/api/platform/agent/overview');
    check(anon.status === 401 || anon.json?.code === 401, `未登录访问运行总览应返回 401: ${anon.status}/${anon.text.slice(0, 80)}`);

    const overview = await api('GET', '/api/platform/agent/overview', { token: adminToken });
    check(overview.json?.code === 200, `运行总览接口失败: ${overview.text}`);
    const o = overview.json.data;
    check(o.kbDocumentCount >= 24, `知识库文档数应 >= 24，实际 ${o.kbDocumentCount}`);
    check(o.kbChunkCount >= 30, `知识库分块数应 >= 30，实际 ${o.kbChunkCount}`);
    check(o.toolCount === 10 && o.mcpEnabled === true && o.ragEnabled === true, '总览 Agent 能力字段异常');
    check(Array.isArray(o.providers) && o.providers.length >= 1, '总览缺少厂商列表');
    check(o.conversationTotal >= 3 && o.assistantCount >= 1, '总览会话/回复统计异常');
    check(Array.isArray(o.recentConversations) && o.recentConversations.length > 0, '总览缺少最近会话');
    check(Array.isArray(o.providerHealth) && o.providerHealth.length >= 1, '总览缺少厂商健康度');
    check(typeof o.providerFailureThreshold === 'number' && typeof o.providerCooldownSeconds === 'number', '总览缺少熔断配置');
    check(typeof o.feedbackUp === 'number' && typeof o.feedbackDown === 'number', '总览缺少反馈统计');
    check(typeof o.ragMissCount === 'number' && Array.isArray(o.ragMissTop), '总览缺少 RAG 未命中统计');

    const docs = await api('GET', '/api/platform/agent/kb/documents', { token: adminToken });
    check(docs.json?.code === 200 && docs.json.data.documents.length >= 24, `知识库文档接口异常: ${docs.text.slice(0, 120)}`);
    check(docs.json.data.totalChunks >= 30, `知识库分块总数异常: ${docs.json.data.totalChunks}`);
    const afterSaleDoc = docs.json.data.documents.find((d) => d.sourceKey === 'after-sale-policy');
    check(Boolean(afterSaleDoc) && afterSaleDoc.chunkCount >= 1, '知识库缺少售后政策文档');
    const chunks = await api('GET', `/api/platform/agent/kb/documents/${afterSaleDoc.id}/chunks`, { token: adminToken });
    check(chunks.json?.code === 200 && chunks.json.data.length === afterSaleDoc.chunkCount, '知识库分块接口异常');
    check(String(chunks.json.data[0].content).includes('售后'), '分块内容异常');

    const search = await api('POST', '/api/platform/agent/kb/search', { token: adminToken, body: { query: '怎么申请退款或退货' } });
    check(search.json?.code === 200 && search.json.data.hits.length > 0, `知识库检索测试未命中: ${search.text.slice(0, 200)}`);
    check(search.json.data.terms.includes('退款') && search.json.data.terms.includes('退货'), `检索测试领域词异常: ${JSON.stringify(search.json.data.terms)}`);
    check(search.json.data.hits.some((h) => h.title.includes('售后')), '检索命中标题异常');

    const noHit = await api('POST', '/api/platform/agent/kb/search', { token: adminToken, body: { query: '推荐一款耳机' } });
    check(noHit.json?.code === 200 && noHit.json.data.hits.length === 0 && noHit.json.data.terms.length === 0,
      '商品推荐类问题不应命中知识库');
  });

  await step('平台端：近 7 天运行趋势按天聚合且缺失日期补 0', async () => {
    const anon = await api('GET', '/api/platform/agent/overview/trend');
    check(anon.status === 401 || anon.json?.code === 401, `未登录访问趋势应返回 401: ${anon.status}`);
    const res = await api('GET', '/api/platform/agent/overview/trend?days=7', { token: adminToken });
    check(res.json?.code === 200, `趋势接口失败: ${res.text}`);
    const points = res.json.data.points || [];
    check(points.length === 7, `趋势应返回 7 天数据，实际 ${points.length}`);
    check(points.every((p) => /^\d{4}-\d{2}-\d{2}$/.test(p.date) && /^\d{2}-\d{2}$/.test(p.label)
      && typeof p.conversations === 'number' && typeof p.messages === 'number'
      && typeof p.assistantReplies === 'number' && typeof p.toolCalls === 'number' && typeof p.tokens === 'number'),
      '趋势点字段异常');
    check(points[0].date < points[6].date, '趋势日期应按时间升序');
    const overview = (await api('GET', '/api/platform/agent/overview', { token: adminToken })).json.data;
    const today = points[points.length - 1];
    check(today.conversations >= 1 && today.messages >= 1, `今日趋势数据异常: ${JSON.stringify(today)}`);
    check(today.conversations <= overview.conversationTotal && today.tokens <= overview.promptTokens + overview.completionTokens,
      '今日趋势不应超过累计总数');
    const sumConversations = points.reduce((sum, p) => sum + p.conversations, 0);
    check(sumConversations >= overview.conversationsToday, `趋势会话合计应覆盖今日会话: ${sumConversations} vs ${overview.conversationsToday}`);
    const month = await api('GET', '/api/platform/agent/overview/trend?days=30', { token: adminToken });
    check(month.json?.code === 200 && month.json.data.points.length === 30, 'days 参数未生效（30 天应返回 30 个点）');
  });

  await step('平台端：RAG 评测集 Recall@3/MRR@3 与负例误召，未命中提问记录并展示在总览', async () => {
    const evalRes = await api('GET', '/api/platform/agent/kb/eval', { token: adminToken });
    check(evalRes.json?.code === 200, `RAG 评测接口失败: ${evalRes.text}`);
    const ev = evalRes.json.data;
    check(ev.cases >= 24 && ev.positiveCases >= 20 && ev.negativeCases >= 3,
      `评测集规模异常: ${JSON.stringify({ cases: ev.cases, positive: ev.positiveCases, negative: ev.negativeCases })}`);
    check(ev.recallAt3 >= 0.85, `Recall@3 过低: ${ev.recallAt3}`);
    check(ev.mrrAt3 > 0.5, `MRR@3 过低: ${ev.mrrAt3}`);
    check(ev.negativeFalsePositives === 0, `负例误召回应为 0: ${ev.negativeFalsePositives}`);
    check(Array.isArray(ev.items) && ev.items.length === ev.cases, '评测明细数量与用例数不一致');
    check(ev.items.some((i) => i.negative && i.passed), '缺少通过的负例用例');
    check(ev.items.every((i) => Array.isArray(i.terms) && Array.isArray(i.hits)), '评测明细字段异常');

    const before = (await api('GET', '/api/platform/agent/overview', { token: adminToken })).json.data;
    const missQuery = '待支付是什么意思';
    const missGuest = 'guest-e2e-miss';
    const created = await api('POST', '/api/agent/conversations', { guestId: missGuest });
    const convNo = created.json.data.conversationNo;
    const res = await chat({ guestId: missGuest, conversationNo: convNo, content: missQuery });
    check(findEvents(res.events, 'rag').length === 0, '未命中的问题不应下发 rag 事件');
    const after = (await api('GET', '/api/platform/agent/overview', { token: adminToken })).json.data;
    check(after.ragMissCount >= before.ragMissCount + 1,
      `规则类未命中提问未记录: before=${before.ragMissCount} after=${after.ragMissCount}`);
    check((after.ragMissTop || []).some((m) => m.query === missQuery),
      `未命中排行缺少该问题: ${JSON.stringify(after.ragMissTop)}`);
  });

  await step('平台端：知识库在线新增/编辑/删除、内置编辑与恢复默认、重建索引', async () => {
    // 1) 新增自定义文档并验证检索立即生效
    const customContent = '活动期间，符合条件的订单可享受运费补贴。运费补贴每个订单仅限一次，运费补贴不能与其他运费优惠叠加。如需了解运费补贴进度，可查看订单详情。';
    const created = await api('POST', '/api/platform/agent/kb/documents', {
      token: adminToken,
      body: { title: '运费补贴补充规则', category: '发货', content: customContent },
    });
    check(created.json?.code === 200 && created.json.data.sourceType === 'CUSTOM', `新增自定义文档失败: ${created.text}`);
    const customId = created.json.data.id;
    check(created.json.data.content.includes('运费补贴'), '新增文档详情缺少正文');
    check(created.json.data.chunkCount >= 1, '新增文档未切块');
    let search = await api('POST', '/api/platform/agent/kb/search', { token: adminToken, body: { query: '运费补贴补充规则' } });
    check(search.json?.data?.hits?.some((h) => h.title === '运费补贴补充规则'),
      `新增文档未被检索命中: ${search.text.slice(0, 200)}`);

    // 2) 编辑再删除自定义文档
    const updated = await api('PUT', `/api/platform/agent/kb/documents/${customId}`, {
      token: adminToken,
      body: { title: '运费补贴补充规则', category: '发货', content: customContent.replace('如需了解运费补贴进度，可查看订单详情。', '') },
    });
    check(updated.json?.code === 200 && updated.json.data.manualEdited === false, `编辑自定义文档失败: ${updated.text}`);
    const deleted = await api('DELETE', `/api/platform/agent/kb/documents/${customId}`, { token: adminToken });
    check(deleted.json?.code === 200, `删除自定义文档失败: ${deleted.text}`);
    search = await api('POST', '/api/platform/agent/kb/search', { token: adminToken, body: { query: '运费补贴补充规则' } });
    check(!search.json?.data?.hits?.some((h) => h.title === '运费补贴补充规则'), '删除后仍命中自定义文档');

    // 3) 内置文档编辑 -> 标记人工编辑 -> 重建索引跳过 -> 恢复默认
    const docs = await api('GET', '/api/platform/agent/kb/documents', { token: adminToken });
    const invoice = docs.json.data.documents.find((d) => d.sourceKey === 'invoice-rules');
    check(Boolean(invoice), '缺少内置发票文档');
    const detail = await api('GET', `/api/platform/agent/kb/documents/${invoice.id}`, { token: adminToken });
    check(detail.json?.code === 200 && detail.json.data.manualEdited === false, `读取内置文档详情失败: ${detail.text}`);
    const originalContent = detail.json.data.content;
    const edited = await api('PUT', `/api/platform/agent/kb/documents/${invoice.id}`, {
      token: adminToken,
      body: {
        title: invoice.title,
        category: invoice.category,
        content: `E2E 临时补充：发票问题可优先查看订单详情页开票说明。\n\n${originalContent}`,
      },
    });
    check(edited.json?.code === 200 && edited.json.data.manualEdited === true, `编辑内置文档失败: ${edited.text}`);
    search = await api('POST', '/api/platform/agent/kb/search', { token: adminToken, body: { query: '怎么申请开发票' } });
    check(search.json?.data?.hits?.some((h) => String(h.content).includes('E2E 临时补充')),
      '编辑后的内置文档未立即生效于检索');

    const reindexed = await api('POST', '/api/platform/agent/kb/reindex', { token: adminToken });
    check(reindexed.json?.code === 200, `重建索引失败: ${reindexed.text}`);
    check(reindexed.json.data.skippedManual >= 1, `重建索引应跳过人工编辑文档: ${JSON.stringify(reindexed.json.data)}`);
    check(reindexed.json.data.totalDocuments >= 24, `重建索引文档总数异常: ${reindexed.json.data.totalDocuments}`);
    search = await api('POST', '/api/platform/agent/kb/search', { token: adminToken, body: { query: '怎么申请开发票' } });
    check(search.json?.data?.hits?.some((h) => String(h.content).includes('E2E 临时补充')), '重建索引不应覆盖人工编辑内容');

    const restored = await api('POST', `/api/platform/agent/kb/documents/${invoice.id}/reset`, { token: adminToken });
    check(restored.json?.code === 200 && restored.json.data.manualEdited === false, `恢复默认失败: ${restored.text}`);
    check(!String(restored.json.data.content).includes('E2E 临时补充'), '恢复默认后仍包含人工编辑内容');

    const delBuiltin = await api('DELETE', `/api/platform/agent/kb/documents/${invoice.id}`, { token: adminToken });
    check(delBuiltin.json?.code === 400, `内置文档删除应返回 400: ${delBuiltin.text}`);
  });

  // 3. 登录买家：查询本人订单
  const buyerLogin = await api('POST', '/api/member/auth/login', { body: { username: 'buyer01', password: '123456' } });
  const buyerToken = buyerLogin.json?.data?.token;
  check(Boolean(buyerToken), `买家登录失败: ${buyerLogin.text}`);
  let firstOrderNo = null;
  const directOrders = await api('GET', '/api/member/orders?pageNum=1&pageSize=5', { token: buyerToken });
  if (Array.isArray(directOrders.json?.data?.list) && directOrders.json.data.list.length) {
    firstOrderNo = directOrders.json.data.list[0].orderNo;
  }

  let memberConvNo = null;
  await step('买家：查询订单（工具带买家 Token 返回真实数据 + 订单链接）', async () => {
    const created = await api('POST', '/api/agent/conversations', { token: buyerToken, guestId });
    check(created.json?.code === 200, `买家建会话失败: ${created.text}`);
    memberConvNo = created.json.data.conversationNo;
    const res = await chat({ token: buyerToken, guestId, conversationNo: memberConvNo, content: '我的订单到哪了' });
    check(findEvents(res.events, 'tool').some((e) => e.data?.name === 'listMyOrders'), '未触发 listMyOrders');
    const delta = concatDelta(res.events);
    check(delta.includes('MOCK_FINAL'), `回答内容异常: ${delta}`);
    const links = allLinks(res.events);
    check(links.some((l) => String(l.url) === '/orders'), `缺少全部订单链接: ${JSON.stringify(links)}`);
    if (firstOrderNo) {
      check(links.some((l) => l.url === `/orders/${firstOrderNo}`), `缺少订单详情链接 ${firstOrderNo}: ${JSON.stringify(links)}`);
    }
    const done = findEvents(res.events, 'done')[0];
    check(typeof done?.data?.assistantMessageId === 'number', '买家回答 done 事件缺少 assistantMessageId');
    memberAssistantId = done.data.assistantMessageId;
  });

  await step('历史会话：买家/游客列表只返回自己的会话，含标题/状态/消息数', async () => {
    const guestList = await api('GET', '/api/agent/conversations', { guestId });
    check(guestList.json?.code === 200, `游客历史会话列表失败: ${guestList.text}`);
    const guestItems = guestList.json.data;
    check(Array.isArray(guestItems) && guestItems.some((c) => c.conversationNo === guestConvNo), '游客历史列表缺少自己的会话');
    check(!guestItems.some((c) => c.conversationNo === memberConvNo), '游客历史列表不应包含买家会话');
    const guestItem = guestItems.find((c) => c.conversationNo === guestConvNo);
    check(typeof guestItem.title === 'string' && guestItem.title.length > 0 && guestItem.messageCount >= 2,
      `历史会话字段异常: ${JSON.stringify(guestItem)}`);
    check(typeof guestItem.updatedAt === 'string' && ['ACTIVE', 'WAITING_HUMAN'].includes(guestItem.status),
      `历史会话状态/时间异常: ${JSON.stringify(guestItem)}`);

    const buyerList = await api('GET', '/api/agent/conversations', { token: buyerToken });
    check(buyerList.json?.code === 200, `买家历史会话列表失败: ${buyerList.text}`);
    const buyerItems = buyerList.json.data;
    check(buyerItems.some((c) => c.conversationNo === memberConvNo), '买家历史列表缺少自己的会话');
    check(!buyerItems.some((c) => c.conversationNo === guestConvNo), '买家历史列表不应包含游客会话');

    const anonymous = await api('GET', '/api/agent/conversations');
    check(anonymous.json?.code === 400 || anonymous.status === 400, `缺少身份访问历史列表应拒绝: ${anonymous.status}/${anonymous.text.slice(0, 80)}`);
  });

  await step('上下文摘要：长对话超出 token 预算时生成滚动摘要并注入后续对话，平台详情可见', async () => {
    const guest = 'guest-e2e-summary';
    const created = await api('POST', '/api/agent/conversations', { guestId: guest });
    const convNo = created.json.data.conversationNo;
    const longText = '你好，' + '咨询平台规则'.repeat(250); // 约 1500 字 ≈ 1500 tokens，两条即超出 2400 预算
    const first = await chat({ guestId: guest, conversationNo: convNo, content: longText });
    check(concatDelta(first.events).includes('MOCK_ANSWER'), '摘要场景第一轮回答异常');
    let detail = await api('GET', `/api/platform/agent/conversations/${convNo}`, { token: adminToken });
    check(detail.json?.data && detail.json.data.summary == null,
      `未超出预算时不应生成摘要: ${JSON.stringify(detail.json?.data?.summary)}`);

    const second = await chat({ guestId: guest, conversationNo: convNo, content: longText });
    check(concatDelta(second.events).includes('MOCK_ANSWER'), '摘要场景第二轮回答异常');
    detail = await api('GET', `/api/platform/agent/conversations/${convNo}`, { token: adminToken });
    const summary = detail.json?.data?.summary;
    check(typeof summary === 'string' && summary.includes('MOCK_SUMMARY'),
      `超出 token 预算后未生成模型摘要: ${JSON.stringify(summary)}`);
    const userMessages = detail.json.data.messages.filter((m) => m.role === 'USER');
    check(userMessages.length === 2, `摘要不应影响历史消息保存: ${userMessages.length}`);

    // 后续轮次请求模型的系统提示词里应带上【历史对话摘要】
    const injectedBefore = mockState.summaryInjected;
    const third = await chat({ guestId: guest, conversationNo: convNo, content: '谢谢' });
    check(concatDelta(third.events).includes('MOCK_ANSWER'), '摘要场景第三轮回答异常');
    check(mockState.summaryInjected > injectedBefore, '后续对话请求未把会话摘要注入系统提示词');
    detail = await api('GET', `/api/platform/agent/conversations/${convNo}`, { token: adminToken });
    check(detail.json?.data?.summary === summary, '未新增滑出消息时摘要不应被重复生成或清空');
  });

  await step('安全：游客访问买家会话返回 404', async () => {
    const res = await api('GET', `/api/agent/conversations/${memberConvNo}/messages`, { guestId });
    check(res.json?.code === 404, `越权访问应返回 404: ${res.text}`);
  });

  await step('平台端：会话列表与详情可见用户提问、TOOL 记录与厂商信息', async () => {
    const listed = await api('GET', `/api/platform/agent/conversations?keyword=${memberConvNo}`, { token: adminToken });
    check(listed.json?.code === 200, `平台会话列表失败: ${listed.text}`);
    const item = listed.json.data.list.find((c) => c.conversationNo === memberConvNo);
    check(Boolean(item), '平台列表未找到买家会话');
    check(item.userType === 'BUYER' && item.buyerId != null, `用户信息异常: ${JSON.stringify(item)}`);
    check(item.lastProviderName === 'E2E Mock 主力', `最近厂商异常: ${item.lastProviderName}`);

    const detail = await api('GET', `/api/platform/agent/conversations/${memberConvNo}`, { token: adminToken });
    check(detail.json?.code === 200, `平台会话详情失败: ${detail.text}`);
    const messages = detail.json.data.messages;
    const toolMsg = messages.find((m) => m.role === 'TOOL' && m.toolName === 'listMyOrders');
    check(Boolean(toolMsg), '详情缺少 listMyOrders 工具记录');
    check(!String(toolMsg.toolResult || '').includes('receiverPhone'), '工具结果不应包含收件人手机号');
    check(!String(toolMsg.toolResult || '').includes('receiverAddress'), '工具结果不应包含收件地址');
    const assistant = messages.find((m) => m.role === 'ASSISTANT');
    check(assistant?.providerName === 'E2E Mock 主力', '助手消息缺少厂商信息');
    check(assistant?.model === 'mock-chat', '助手消息缺少模型信息');
  });

  await step('反馈：买家点赞/取消/再点赞与游客点踩，历史回显并计入平台总览与详情', async () => {
    check(Boolean(memberAssistantId), '缺少买家助手消息 ID');
    const fbUrl = `/api/agent/conversations/${memberConvNo}/messages/${memberAssistantId}/feedback`;
    // 1) 点赞
    const up = await api('POST', fbUrl, { token: buyerToken, body: { value: 1 } });
    check(up.json?.code === 200 && up.json.data.feedback === 1, `点赞失败: ${up.text}`);
    let history = await api('GET', `/api/agent/conversations/${memberConvNo}/messages`, { token: buyerToken });
    let target = history.json.data.messages.find((m) => m.id === memberAssistantId);
    check(target?.feedback === 1, `历史未回显点赞: ${JSON.stringify(target?.feedback)}`);
    // 2) 取消反馈
    const cancel = await api('POST', fbUrl, { token: buyerToken, body: { value: 0 } });
    check(cancel.json?.code === 200 && cancel.json.data.feedback === null, `取消反馈失败: ${cancel.text}`);
    history = await api('GET', `/api/agent/conversations/${memberConvNo}/messages`, { token: buyerToken });
    target = history.json.data.messages.find((m) => m.id === memberAssistantId);
    check(target?.feedback == null, '取消反馈后历史应为空');
    // 3) 再次点赞
    const again = await api('POST', fbUrl, { token: buyerToken, body: { value: 1 } });
    check(again.json?.code === 200 && again.json.data.feedback === 1, `再次点赞失败: ${again.text}`);
    // 4) 点踩原因：非法原因拒绝；带原因点踩并回显；切回点赞自动清空原因
    const badReason = await api('POST', fbUrl, { token: buyerToken, body: { value: -1, reason: 'TOO_EXPENSIVE' } });
    check(badReason.json?.code === 400, `非法点踩原因应返回 400: ${badReason.text}`);
    const downReason = await api('POST', fbUrl, { token: buyerToken, body: { value: -1, reason: 'INACCURATE' } });
    check(downReason.json?.code === 200 && downReason.json.data.feedback === -1 && downReason.json.data.feedbackReason === 'INACCURATE',
      `带原因点踩失败: ${downReason.text}`);
    history = await api('GET', `/api/agent/conversations/${memberConvNo}/messages`, { token: buyerToken });
    target = history.json.data.messages.find((m) => m.id === memberAssistantId);
    check(target?.feedback === -1 && target?.feedbackReason === 'INACCURATE', `历史未回显点踩原因: ${JSON.stringify(target?.feedbackReason)}`);
    const upAgain = await api('POST', fbUrl, { token: buyerToken, body: { value: 1 } });
    check(upAgain.json?.code === 200 && upAgain.json.data.feedback === 1 && upAgain.json.data.feedbackReason === null,
      `改回点赞应清空点踩原因: ${upAgain.text}`);
    history = await api('GET', `/api/agent/conversations/${memberConvNo}/messages`, { token: buyerToken });
    target = history.json.data.messages.find((m) => m.id === memberAssistantId);
    check(target?.feedback === 1 && target?.feedbackReason == null, '改回点赞后历史仍残留点踩原因');
    // 5) 非法值 / 越权 / 不存在的消息
    const bad = await api('POST', fbUrl, { token: buyerToken, body: { value: 2 } });
    check(bad.json?.code === 400, `非法反馈值应返回 400: ${bad.text}`);
    const cross = await api('POST', fbUrl, { guestId, body: { value: -1 } });
    check(cross.json?.code === 404, `越权反馈应返回 404: ${cross.text}`);
    const missing = await api('POST', `/api/agent/conversations/${memberConvNo}/messages/99999999/feedback`, { token: buyerToken, body: { value: 1 } });
    check(missing.json?.code === 404, `不存在的消息应返回 404: ${missing.text}`);
    // 6) 游客对商品推荐回答点踩并选择原因“没查到”
    check(Boolean(guestAssistantId), '缺少游客助手消息 ID');
    const down = await api('POST', `/api/agent/conversations/${guestConvNo}/messages/${guestAssistantId}/feedback`, {
      guestId,
      body: { value: -1, reason: 'NOT_FOUND' },
    });
    check(down.json?.code === 200 && down.json.data.feedback === -1 && down.json.data.feedbackReason === 'NOT_FOUND',
      `游客带原因点踩失败: ${down.text}`);
    // 7) 平台端总览统计、原因分布、待优化列表与详情回显
    const overview = await api('GET', '/api/platform/agent/overview', { token: adminToken });
    const o = overview.json?.data;
    check(o?.feedbackUp >= 1 && o?.feedbackDown >= 1, `总览反馈统计异常: up=${o?.feedbackUp} down=${o?.feedbackDown}`);
    check(typeof o?.feedbackRate === 'number' && o.feedbackRate > 0 && o.feedbackRate <= 100, `满意度异常: ${o?.feedbackRate}`);
    check(Array.isArray(o?.feedbackReasonStats), '总览缺少点踩原因分布');
    const reasonNotFound = (o.feedbackReasonStats || []).find((r) => r.reason === 'NOT_FOUND');
    check(reasonNotFound && reasonNotFound.count >= 1 && reasonNotFound.label === '没查到',
      `点踩原因分布缺少 NOT_FOUND: ${JSON.stringify(o?.feedbackReasonStats)}`);
    check(Array.isArray(o?.negativeFeedbacks)
      && o.negativeFeedbacks.some((n) => n.conversationNo === guestConvNo && String(n.question || '').includes('推荐')
        && n.feedbackReason === 'NOT_FOUND' && n.feedbackReasonLabel === '没查到'),
      `总览待优化列表缺少游客会话或原因标签: ${JSON.stringify(o?.negativeFeedbacks)}`);
    const detail = await api('GET', `/api/platform/agent/conversations/${memberConvNo}`, { token: adminToken });
    const memberMsg = detail.json.data.messages.find((m) => m.id === memberAssistantId);
    check(memberMsg?.feedback === 1 && memberMsg?.feedbackReason == null, `平台会话详情未回显反馈: ${memberMsg?.feedback}`);
  });

  // 4. 转人工：按钮 / 关键词 / 等待期固定回复 / 恢复
  await step('转人工：按钮触发 → 状态 WAITING_HUMAN，平台可筛选“用户已要求人工服务”', async () => {
    const res = await api('POST', `/api/agent/conversations/${memberConvNo}/handoff`, { token: buyerToken });
    check(res.json?.code === 200 && res.json.data.status === 'WAITING_HUMAN', `转人工失败: ${res.text}`);
    const waiting = await api('GET', '/api/platform/agent/conversations?status=WAITING_HUMAN&keyword=' + memberConvNo, { token: adminToken });
    check(waiting.json?.code === 200, `筛选待人工失败: ${waiting.text}`);
    const item = waiting.json.data.list.find((c) => c.conversationNo === memberConvNo);
    check(Boolean(item), '待人工筛选未找到会话');
    check(Boolean(item.handoffRequestedAt), '缺少 handoffRequestedAt');
  });

  await step('转人工：等待期间消息不调用模型，固定提示已转接人工', async () => {
    const callsBefore = mockState.calls;
    const res = await chat({ token: buyerToken, conversationNo: memberConvNo, content: '还在吗' });
    const delta = concatDelta(res.events);
    check(delta.includes('转接人工客服'), `等待期回复异常: ${delta}`);
    const done = findEvents(res.events, 'done')[0];
    check(done?.data?.status === 'WAITING_HUMAN', '等待期 done 状态异常');
    check(mockState.calls === callsBefore, '等待人工期间不应调用模型');
  });

  await step('转人工：恢复智能客服后关键词“转人工”触发标记并可再次恢复', async () => {
    const resumed = await api('POST', `/api/agent/conversations/${memberConvNo}/resume`, { token: buyerToken });
    check(resumed.json?.code === 200 && resumed.json.data.status === 'ACTIVE', `恢复失败: ${resumed.text}`);
    const res = await chat({ token: buyerToken, conversationNo: memberConvNo, content: '我要转人工' });
    check(concatDelta(res.events).includes('转接人工客服'), '关键词转人工未返回提示');
    const done = findEvents(res.events, 'done')[0];
    check(done?.data?.status === 'WAITING_HUMAN', '关键词转人工状态未变更');
    const history = await api('GET', `/api/agent/conversations/${memberConvNo}/messages`, { token: buyerToken });
    check(history.json?.data?.messages.some((m) => m.role === 'SYSTEM'), '缺少系统消息记录');
    const resumed2 = await api('POST', `/api/agent/conversations/${memberConvNo}/resume`, { token: buyerToken });
    check(resumed2.json?.data?.status === 'ACTIVE', '二次恢复失败');
  });

  // 4.1 平台人工坐席接待与回复
  await step('人工坐席：待人工会话接入 → 人工回复 → 买家增量轮询收到并状态为人工接待中', async () => {
    const anon = await api('POST', `/api/platform/agent/conversations/${memberConvNo}/human/accept`, { body: {} });
    check(anon.status === 401 || anon.json?.code === 401, `未登录接入人工应返回 401: ${anon.status}/${anon.text.slice(0, 80)}`);

    // 智能客服接待中的会话不允许人工直接回复
    const activeReply = await api('POST', `/api/platform/agent/conversations/${memberConvNo}/human/messages`, {
      token: adminToken,
      body: { content: '不应发送成功', operatorName: 'admin' },
    });
    check(activeReply.json?.code === 409, `智能客服接待中人工回复应返回 409: ${activeReply.text}`);

    // 买家发起转人工
    const handoff = await api('POST', `/api/agent/conversations/${memberConvNo}/handoff`, { token: buyerToken });
    check(handoff.json?.data?.status === 'WAITING_HUMAN', `转人工失败: ${handoff.text}`);
    const beforeDetail = await api('GET', `/api/platform/agent/conversations/${memberConvNo}`, { token: adminToken });
    const beforeCount = beforeDetail.json.data.messages.length;

    // 平台开始接待
    const accepted = await api('POST', `/api/platform/agent/conversations/${memberConvNo}/human/accept`, {
      token: adminToken,
      body: { operatorName: 'admin' },
    });
    check(accepted.json?.code === 200 && accepted.json.data.conversation.status === 'HUMAN_SERVING',
      `接入人工接待失败: ${accepted.text}`);
    check(accepted.json.data.conversation.humanAgentName === 'admin', `坐席展示名异常: ${JSON.stringify(accepted.json.data.conversation)}`);
    const acceptNotice = accepted.json.data.messages[accepted.json.data.messages.length - 1];
    check(acceptNotice.role === 'SYSTEM' && String(acceptNotice.content).includes('人工客服 admin 已接入'),
      `缺少接入系统提示: ${JSON.stringify(acceptNotice)}`);

    // 平台端可按“人工接待中”筛选并看到坐席名
    const servingList = await api('GET', '/api/platform/agent/conversations?status=HUMAN_SERVING&keyword=' + memberConvNo, { token: adminToken });
    const servingItem = servingList.json?.data?.list?.find((c) => c.conversationNo === memberConvNo);
    check(Boolean(servingItem) && servingItem.humanAgentName === 'admin', `人工接待中筛选异常: ${servingList.text.slice(0, 200)}`);

    // 人工客服回复
    const reply = await api('POST', `/api/platform/agent/conversations/${memberConvNo}/human/messages`, {
      token: adminToken,
      body: { content: '您好，我是人工客服，正在为您核实订单，请稍候。', operatorName: 'admin' },
    });
    check(reply.json?.code === 200, `人工回复失败: ${reply.text}`);
    const humanMsg = reply.json.data.messages[reply.json.data.messages.length - 1];
    check(humanMsg.role === 'HUMAN' && humanMsg.operatorName === 'admin' && humanMsg.content.includes('我是人工客服'),
      `人工消息异常: ${JSON.stringify(humanMsg)}`);
    check(reply.json.data.messages.length >= beforeCount + 2, '人工回复后消息数应增加（系统接入提示 + 人工消息）');

    // 买家侧增量轮询：afterId=0 能拿到 SYSTEM 接入提示、人工回复与最新状态
    const updates = await api('GET', `/api/agent/conversations/${memberConvNo}/updates?afterId=0`, { token: buyerToken });
    check(updates.json?.code === 200 && updates.json.data.conversation.status === 'HUMAN_SERVING',
      `买家增量轮询状态异常: ${updates.text}`);
    check(updates.json.data.conversation.humanAgentName === 'admin', '买家增量轮询缺少坐席名');
    const humanFromUpdates = updates.json.data.messages.filter((m) => m.role === 'HUMAN');
    check(humanFromUpdates.length >= 1 && humanFromUpdates[0].operatorName === 'admin',
      '买家增量轮询未收到人工客服消息');

    // afterId 过滤：只返回最新一条之后的新消息
    const lastId = Math.max(...updates.json.data.messages.map((m) => m.id));
    const emptyUpdates = await api('GET', `/api/agent/conversations/${memberConvNo}/updates?afterId=${lastId}`, { token: buyerToken });
    check(emptyUpdates.json?.code === 200 && emptyUpdates.json.data.messages.length === 0,
      `afterId 过滤异常: ${JSON.stringify(emptyUpdates.json?.data?.messages)}`);

    // 人工接待期间买家发消息：不调用模型，固定提示已发送给人工客服
    const callsBefore = mockState.calls;
    const buyerMsg = await chat({ token: buyerToken, conversationNo: memberConvNo, content: '好的，麻烦尽快' });
    check(concatDelta(buyerMsg.events).includes('人工客服'), `人工接待期间买家消息回复异常: ${concatDelta(buyerMsg.events)}`);
    const buyerDone = findEvents(buyerMsg.events, 'done')[0];
    check(buyerDone?.data?.status === 'HUMAN_SERVING', `人工接待期间 done 状态异常: ${JSON.stringify(buyerDone?.data)}`);
    check(typeof buyerDone?.data?.assistantMessageId === 'number',
      '人工接待期间 done 事件应带 assistantMessageId（供买家端去重轮询结果）');
    check(mockState.calls === callsBefore, '人工接待期间不应调用模型');

    // 买家越权访问他人会话的增量接口仍返回 404
    const cross = await api('GET', `/api/agent/conversations/${memberConvNo}/updates?afterId=0`, { guestId });
    check(cross.json?.code === 404, `越权轮询应返回 404: ${cross.text}`);

    // 运行总览体现人工接待中数量
    const overview = await api('GET', '/api/platform/agent/overview', { token: adminToken });
    check(overview.json?.data?.servingCount >= 1, `总览 servingCount 异常: ${overview.json?.data?.servingCount}`);
    check((overview.json.data.waitingConversations || []).some((w) => w.conversationNo === memberConvNo && w.status === 'HUMAN_SERVING'),
      '总览待人工列表缺少人工接待中的会话');
  });

  await step('人工坐席：买家结束人工 / 平台结束接待后恢复智能客服，平台端对接待中会话可自动接入', async () => {
    // 买家点“结束人工” → ACTIVE + 系统提示
    const resumed = await api('POST', `/api/agent/conversations/${memberConvNo}/resume`, { token: buyerToken });
    check(resumed.json?.data?.status === 'ACTIVE', `买家结束人工失败: ${resumed.text}`);
    const history = await api('GET', `/api/agent/conversations/${memberConvNo}/messages`, { token: buyerToken });
    const lastMsg = history.json.data.messages[history.json.data.messages.length - 1];
    check(lastMsg.role === 'SYSTEM' && String(lastMsg.content).includes('已恢复智能客服'), `缺少结束人工提示: ${JSON.stringify(lastMsg)}`);

    // 再次转人工后，平台直接发回复（自动接入，无需先点“开始接待”）
    const handoff = await api('POST', `/api/agent/conversations/${memberConvNo}/handoff`, { token: buyerToken });
    check(handoff.json?.data?.status === 'WAITING_HUMAN', '再次转人工失败');
    const autoReply = await api('POST', `/api/platform/agent/conversations/${memberConvNo}/human/messages`, {
      token: adminToken,
      body: { content: '已为您登记，稍后回复。', operatorName: '客服小王' },
    });
    check(autoReply.json?.code === 200 && autoReply.json.data.conversation.status === 'HUMAN_SERVING',
      `待人工会话直接回复应自动接入: ${autoReply.text}`);
    check(autoReply.json.data.conversation.humanAgentName === '客服小王', '自动接入坐席名异常');

    // 平台结束人工接待 → ACTIVE + 系统提示
    const ended = await api('POST', `/api/platform/agent/conversations/${memberConvNo}/human/end`, {
      token: adminToken,
      body: { operatorName: '客服小王' },
    });
    check(ended.json?.code === 200 && ended.json.data.conversation.status === 'ACTIVE', `平台结束人工失败: ${ended.text}`);
    const lastAfterEnd = ended.json.data.messages[ended.json.data.messages.length - 1];
    check(lastAfterEnd.role === 'SYSTEM' && String(lastAfterEnd.content).includes('人工客服已结束本次人工服务'),
      `缺少平台结束人工提示: ${JSON.stringify(lastAfterEnd)}`);

    // 已恢复智能客服后再次结束应返回 409；不存在会话返回 404
    const endAgain = await api('POST', `/api/platform/agent/conversations/${memberConvNo}/human/end`, { token: adminToken, body: {} });
    check(endAgain.json?.code === 409, `ACTIVE 会话结束人工应返回 409: ${endAgain.text}`);
    const notFound = await api('POST', '/api/platform/agent/conversations/not-exists-no/human/accept', { token: adminToken, body: {} });
    check(notFound.json?.code === 404, `不存在会话应返回 404: ${notFound.text}`);

    // 恢复后智能客服可正常回答
    const after = await chat({ token: buyerToken, conversationNo: memberConvNo, content: '我的订单到哪了' });
    check(concatDelta(after.events).includes('MOCK_FINAL'), `恢复智能客服后回答异常: ${concatDelta(after.events)}`);
  });

  // 5. 多厂商故障切换
  await step('分流：故障厂商先被选中并自动切换到健康厂商', async () => {
    const failing = await api('POST', '/api/platform/agent/providers', {
      token: adminToken,
      body: {
        name: 'E2E Mock 故障',
        baseUrl: `http://${mockHost}:18091/v1`,
        model: 'mock-dead',
        apiKey: 'bad-key-9999',
        weight: 10,
        timeoutMs: 3000,
        enabled: true,
        sortOrder: 0,
      },
    });
    check(failing.json?.code === 200, `新增故障厂商失败: ${failing.text}`);
    const failingId = failing.json.data.id;
    createdProviderIds.push(failingId);

    const createdGuest = await api('POST', '/api/agent/conversations', { guestId: 'guest-e2e-failover' });
    const convNo = createdGuest.json.data.conversationNo;
    const callsBefore = mockState.calls;
    const res = await chat({ guestId: 'guest-e2e-failover', conversationNo: convNo, content: '你好' });
    check(concatDelta(res.events).includes('MOCK_ANSWER'), `故障切换后回答异常: ${concatDelta(res.events)}`);
    const done = findEvents(res.events, 'done')[0];
    check(done?.data?.providerName === 'E2E Mock 主力', `应切换到健康厂商，实际: ${done?.data?.providerName}`);
    check(mockState.calls > callsBefore, '健康厂商未被调用');
    const detail = await api('GET', `/api/platform/agent/conversations/${convNo}`, { token: adminToken });
    check(detail.json?.data?.conversation?.lastProviderName === 'E2E Mock 主力', '平台记录最近厂商不正确');
  });

  await step('熔断：故障厂商连续失败 3 次进入冷却，冷却期内分流跳过并展示在运行总览', async () => {
    const guest = 'guest-e2e-failover';
    const created = await api('POST', '/api/agent/conversations', { guestId: guest });
    const convNo = created.json.data.conversationNo;
    // 上一步已失败 1 次，再失败 2 次触发熔断（阈值默认 3）
    for (let i = 0; i < 2; i++) {
      const res = await chat({ guestId: guest, conversationNo: convNo, content: '你好' });
      check(concatDelta(res.events).includes('MOCK_ANSWER'), `触发熔断前应能故障切换到健康厂商: ${concatDelta(res.events)}`);
    }
    const overview = await api('GET', '/api/platform/agent/overview', { token: adminToken });
    const healthRows = overview.json?.data?.providerHealth || [];
    const broken = healthRows.find((p) => p.name === 'E2E Mock 故障');
    check(Boolean(broken), '总览缺少故障厂商健康度');
    check(broken.failureCount >= 3 && broken.consecutiveFailures >= 3, `故障厂商失败计数异常: ${JSON.stringify(broken)}`);
    check(broken.breakerOpen === true && broken.cooldownRemainingMs > 0, `故障厂商应处于熔断冷却期: ${JSON.stringify(broken)}`);
    const healthy = healthRows.find((p) => p.name === 'E2E Mock 主力');
    check(Boolean(healthy) && healthy.successCount >= 1 && healthy.breakerOpen === false, `健康厂商统计异常: ${JSON.stringify(healthy)}`);
    check(typeof healthy.avgLatencyMs === 'number' && healthy.avgLatencyMs >= 0, '健康厂商缺少平均耗时');
    check(overview.json.data.providerFailureThreshold === 3 && overview.json.data.providerCooldownSeconds >= 1,
      '总览缺少熔断阈值/冷却配置');

    // 冷却期内再发消息：故障厂商被路由跳过，失败次数不再增加，只由健康厂商回答
    const res = await chat({ guestId: guest, conversationNo: convNo, content: '你好' });
    check(concatDelta(res.events).includes('MOCK_ANSWER'), '熔断期间回答异常');
    const done = findEvents(res.events, 'done')[0];
    check(done?.data?.providerName === 'E2E Mock 主力', `熔断期间应由健康厂商回答: ${done?.data?.providerName}`);
    const after = (await api('GET', '/api/platform/agent/overview', { token: adminToken })).json.data;
    const brokenAfter = (after.providerHealth || []).find((p) => p.name === 'E2E Mock 故障');
    check(brokenAfter && brokenAfter.failureCount === broken.failureCount,
      `熔断冷却期内不应继续尝试故障厂商: failureCount ${broken.failureCount} -> ${brokenAfter?.failureCount}`);
    const healthyAfter = (after.providerHealth || []).find((p) => p.name === 'E2E Mock 主力');
    check(healthyAfter && healthyAfter.successCount > healthy.successCount, '健康厂商成功次数未增加');
  });

  // 6. 清理厂商 & 无启用厂商提示
  await step('平台端：删除本脚本创建的厂商；无启用厂商时买家收到明确提示', async () => {
    for (const id of [...createdProviderIds]) {
      const removed = await api('DELETE', `/api/platform/agent/providers/${id}`, { token: adminToken });
      check(removed.json?.code === 200, `删除厂商 ${id} 失败: ${removed.text}`);
      createdProviderIds.splice(createdProviderIds.indexOf(id), 1);
    }
    const listed = await api('GET', '/api/platform/agent/providers', { token: adminToken });
    const enabledOthers = (listed.json?.data || []).filter((p) => p.enabled);
    if (enabledOthers.length === 0) {
      const created = await api('POST', '/api/agent/conversations', { guestId: 'guest-e2e-empty' });
      const convNo = created.json.data.conversationNo;
      const res = await chat({ guestId: 'guest-e2e-empty', conversationNo: convNo, content: '你好' });
      check(res.json?.code === 503 && String(res.json.msg).includes('暂未配置'), `无厂商提示异常: ${JSON.stringify(res.json)}`);
    }
  });
} catch (error) {
  console.error(`[FATAL] ${error?.stack ?? error}`);
  results.push({ name: 'FATAL', status: 'FAIL', message: String(error?.message ?? error) });
} finally {
  await cleanupTestProviders(adminToken).catch(() => {});
  await cleanupTestKb(adminToken).catch(() => {});
  await restorePausedProviders(adminToken).catch(() => {});
  if (mockServer) await new Promise((resolve) => mockServer.close(resolve));
  try {
    const dir = path.dirname(reportPath);
    if (dir && dir !== '.' && !fs.existsSync(dir)) fs.mkdirSync(dir, { recursive: true });
    fs.writeFileSync(reportPath, JSON.stringify({ baseUrl, results, mockCalls: mockState.calls }, null, 2));
  } catch {
    // 忽略报告写入失败
  }
}

const failed = results.filter((r) => r.status === 'FAIL');
console.log(`\n合计 ${results.length} 项，通过 ${results.length - failed.length}，失败 ${failed.length}`);
if (failed.length) {
  process.exitCode = 1;
}
