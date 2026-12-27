/**
 * 智能 Agent 客服端到端接口回归（经网关 8081）：
 * - 平台超管新增/掩码/测试连接/删除 OpenAI 兼容厂商（脚本内置 mock 模型服务，无需真实 Key）
 * - 游客商品推荐（工具调用 searchProducts + action 链接）、游客问订单（NEED_LOGIN + 去登录按钮）
 * - 登录买家查订单（工具调用 listMyOrders + 真实订单链接）、越权访问他人会话 404
 * - 转人工（按钮/关键词）→ 平台端“用户已要求人工服务”标记与筛选 → 买家恢复智能客服
 * - 多厂商故障切换（高权重故障厂商先被选中、失败后自动切到健康 mock）、无启用厂商提示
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

const mockState = { calls: 0, authHeaders: [] };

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

  // 2. 游客：通用问答（工具调用 + 跳转链接）
  let guestConvNo = null;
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
