# Aolo 多商户电商平台

中文 | [English](README.en.md)

[![CI](https://github.com/Loaao2004/aolo/actions/workflows/ci.yml/badge.svg)](https://github.com/Loaao2004/aolo/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-17-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![Vue](https://img.shields.io/badge/Vue-3.5-42b883)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1)

Aolo 是多商户电商系统，包含买家端、商家端、平台端三个前端和按业务域拆分的 Spring Boot 后端。支持 Docker Compose 一键启动，也支持本地源码运行。

## 功能

- 买家端：首页、分类、搜索筛选、商品详情、秒杀、购物车、结算、支付、订单、售后、优惠券、收藏、评价、通知中心、收货地址。
- 商家端：工作台、商品管理、订单发货、售后处理、评价回复、店铺设置、子账号与角色、处罚记录、资金中心、通知中心。
- 平台端：治理看板、商家入驻审核、商品审核、分类、订单、售后仲裁、优惠券、Banner、秒杀、佣金规则、结算与提现审核、违规处罚、平台账号与 RBAC、审计日志、运维监管。
- 三端独立登录态，Sa-Token + Redis，平台端 RBAC 与操作审计。
- 网关统一鉴权，Nacos 服务发现，Nacos 不可用时回退静态上游。
- 通知 Outbox 投递到 RabbitMQ，notify 服务幂等落库，支持重试与死信队列，可回退 Redis Stream。
- WebSocket 实时通知。
- 智能客服：买家端全局悬浮入口与对话抽屉，游客/买家均可提问，SSE 流式回答，回答下方可点赞/点踩并选择原因（答非所问 / 信息不准 / 没查到 / 其他），点踩后可一键转人工，支持历史会话列表切换；Agent 只读调用商品、订单、售后、优惠券等工具并给出站内跳转。平台端可配置多个 OpenAI 兼容模型厂商（API Key 加密、掩码回显、按最少在途与权重分流、失败自动切换，并统计成功率/平均耗时，连续失败自动熔断冷却），并提供 **运行总览**（模型厂商健康度、MCP 工具、RAG 知识库、会话 / 待人工与人工接待中 / 工具调用 / Token 指标、回答满意度、点踩原因分布与待优化问题列表、RAG 未命中提问、近 7 天运行趋势）、**模型接入**、**知识库**（24 篇规则/FAQ 文档、47 个分块，支持在线新增/编辑/恢复默认、重建索引、文档分块查看、检索测试与 RAG 评测集 Recall@3 / MRR@3）与 **会话记录**（“用户已要求人工服务”提醒 + **人工坐席接待与回复**：平台客服可接入待人工会话、直接回复买家、结束接待恢复智能客服，买家端轮询接收人工回复与状态变化）。工具按 MCP 协议（JSON-RPC 2.0 / Streamable HTTP，`initialize`、`tools/list`、`tools/call`）发现与调用，MCP 不可用时回退本地直连；RAG 采用文档切块 + 领域词典 + BM25 的轻量检索，命中片段注入提示词并在回答下方标注“参考规则”，规则类提问未命中时记录待补文档；长对话按条数上限与 token 预算裁剪上下文，滑出窗口的更早消息自动压缩为滚动摘要（模型失败时退回提取式摘要）存入会话并注入后续请求；MCP 端点按游客身份 / 登录凭证 / IP 限流（默认 60 次/分钟）。
- 库存原子预占、`requestId` 幂等下单、按店铺拆单。
- Prometheus 指标、Grafana 中文看板与告警规则。

## 目录结构

```text
aolo/
├── aolo-backend/        # Spring Boot 多模块后端
├── aolo-web/            # 买家端
├── aolo-merchant/       # 商家端
├── aolo-platform/       # 平台端
├── db/                  # 数据库脚本
├── docker/              # Dockerfile、Nginx、初始化脚本、Grafana 配置
├── design/              # 三端设计稿
├── docs/                # 文档
├── scripts/             # 本地启动与检查脚本
├── tests/api/           # 接口测试与压测
└── docker-compose.yml
```

## 架构

```mermaid
flowchart LR
    web[aolo-web 买家端] --> gw[aolo-gateway :8081]
    merchant[aolo-merchant 商家端] --> gw
    platform[aolo-platform 平台端] --> gw
    gw --> account[aolo-account-service :8084]
    gw --> product[aolo-product-service :8085]
    gw --> trade[aolo-trade-service :8086]
    gw --> admin[aolo-admin BFF :8082]
    gw --> notify[aolo-notify-service :8083]
    gw --> agent[aolo-agent-service :8087]
    trade -->|notify_outbox| mq[(RabbitMQ)]
    mq --> notify
    notify -.->|WebSocket| web
```

| 服务 | 端口 | 职责 |
|---|---|---|
| `aolo-gateway` | 8081 | REST 统一入口，三端登录校验，服务发现与路由 |
| `aolo-account-service` | 8084 | 三端登录注册、买家地址、商家与店铺、平台账号与 RBAC、审计 |
| `aolo-product-service` | 8085 | 分类、商品与 SKU、图片、店铺、首页、商品审核、文件、库存 |
| `aolo-trade-service` | 8086 | 购物车、订单、支付、售后、资金、优惠券、秒杀、评价收藏、通知 Outbox |
| `aolo-admin` | 8082 | BFF，看板与导出聚合、运维监管代理 |
| `aolo-notify-service` | 8083 | 通知接口、WebSocket 推送、RabbitMQ 消费 |
| `aolo-agent-service` | 8087 | 智能客服：多厂商模型接入与分流、Agent 工具调用对话（SSE）、转人工标记、平台端会话监管 |
| `aolo-web` / `aolo-merchant` / `aolo-platform` | 5173 / 5174 / 5175 | 三端 Nginx 站点，反代 `/api`、`/uploads`、`/demo` 到网关 |

后端在 `aolo-backend` 下分为 15 个 Maven 模块：`common`、`registry`、`account`、`auth`、`account-service`、`product`、`product-service`、`trade`、`clients`、`integration`、`trade-service`、`notify-service`、`agent-service`、`gateway`、`admin`。技术栈为 Java 17、Spring Boot 3.5、MyBatis-Plus、Sa-Token、SpringDoc、Spring WebSocket；前端为 Vue 3、Vite、TypeScript、Element Plus、Pinia、Vue Router、Axios。

中间件使用 MySQL 8、Redis 7、Nacos 2.4、RabbitMQ 3.13；可观测性使用 Prometheus 与 Grafana，通过 `--profile observability` 启动。

## 快速开始

需要 Docker 与 Docker Compose。

```powershell
copy docker\env.example .env
docker compose up -d --build

# 启动 Prometheus 与 Grafana
docker compose --profile observability up -d prometheus grafana
```

| 入口 | 地址 |
|---|---|
| 买家端 | <http://localhost:5173> |
| 商家端 | <http://localhost:5174> |
| 平台端 | <http://localhost:5175> |
| 网关 | <http://localhost:8081> |
| Swagger UI | <http://127.0.0.1:8082/swagger-ui/index.html> |

演示账号：

| 端 | 账号 | 密码 |
|---|---|---|
| 买家 | `buyer01` ~ `buyer08` | `123456` |
| 商家 | `merchant01` ~ `merchant36` | `123456` |
| 平台管理员 | `admin` | `admin123` |
| 写入测试账号 | `wbqa01` | `123456` |

首次启动会执行 `db/` 下的脚本建表并导入演示数据。已有数据卷升级时需手动执行 `db/v5_domain_schemas.sql`、`db/v6_ops_monitor.sql`、`db/v7_agent.sql`、`db/v8_agent_rag_mcp.sql`、`db/v9_agent_console.sql`、`db/v10_agent_improvements.sql`、`db/v11_agent_feedback_reason.sql`、`db/v12_agent_conversation_summary.sql` 与 `db/v13_agent_human_service.sql`。

默认端口冲突时可在 `.env` 修改 `*_PORT`。平台端口不是 5175 时，需要同时把 `AOLO_OPS_GRAFANA_ROOT_URL` 改为 `http://localhost:<PLATFORM_PORT>/api/ops/grafana/`。

## 本地开发

需要 JDK 17、Maven、Node.js 22、MySQL 8、Redis 7。

```powershell
cd aolo-backend
mvn -q -DskipTests package
..\scripts\start-local.ps1
```

各服务的数据库与 Redis 配置在 `src/main/resources/application-dev.yml`，从同目录 `*.example` 复制后修改；网关需单独配置 `aolo-gateway` 下的文件并填写 Redis 密码。本地默认不启用 Nacos 与 RabbitMQ，通知走 `redis-stream`。

前端三端分别启动：

```powershell
cd aolo-web
npm install
npm run dev
```

商家端 `aolo-merchant` 默认 5174，平台端 `aolo-platform` 默认 5175。Vite 将 `/api`、`/uploads`、`/demo` 代理到 `http://127.0.0.1:8081`，`/api/ws` 代理到 `http://127.0.0.1:8083`。

## 配置

完整变量见 [`docker/env.example`](docker/env.example)。

| 变量 | 默认值 | 说明 |
|---|---|---|
| `MYSQL_ROOT_PASSWORD` | `aolo123456` | MySQL root 密码 |
| `REDIS_PASSWORD` | `aolo123456` | Redis 密码 |
| `PLATFORM_ADMIN_PASSWORD` | `admin123` | 平台超管密码 |
| `GATEWAY_PORT` / `BACKEND_PORT` / `ACCOUNT_PORT` / `PRODUCT_PORT` / `TRADE_PORT` / `NOTIFY_PORT` | `8081` / `8082` / `8084` / `8085` / `8086` / `8083` | 后端端口 |
| `WEB_PORT` / `MERCHANT_PORT` / `PLATFORM_PORT` | `5173` / `5174` / `5175` | 前端端口 |
| `AGENT_PORT` | `8087` | 智能客服服务端口 |
| `AOLO_AGENT_SECRET` | `aolo-dev-agent-secret-change-me` | 模型厂商 API Key 加密密钥（生产请修改；修改后需重新填写已存 Key） |
| `AOLO_AGENT_MCP_ENABLED` / `AOLO_AGENT_RAG_ENABLED` | `true` / `true` | 是否启用 MCP 工具协议与 RAG 知识库检索 |
| `AOLO_AGENT_PROVIDER_FAILURE_THRESHOLD` / `AOLO_AGENT_PROVIDER_COOLDOWN_SECONDS` | `3` / `30` | 厂商连续失败熔断阈值（次）与冷却时间（秒） |
| `AOLO_AGENT_HISTORY_LIMIT` / `AOLO_AGENT_HISTORY_TOKEN_BUDGET` / `AOLO_AGENT_MCP_RATE_LIMIT` | `20` / `2400` / `60` | 上下文历史条数上限、估算 token 预算与 MCP 端点每分钟限流 |
| `AOLO_AGENT_SUMMARY_ENABLED` | `true` | 上下文超出预算时是否把更早对话压缩为会话摘要并注入上下文 |
| `AOLO_NOTIFY_TRANSPORT` | `rabbitmq` | 通知通道，可设为 `redis-stream` 回退 |
| `AOLO_GATEWAY_AUTH_ENABLED` | `true` | 网关登录校验开关 |
| `AOLO_GATEWAY_DISCOVERY_ENABLED` | `true` | Nacos 服务发现开关 |
| `AOLO_FILE_STORAGE_TYPE` | `local` | 文件存储方式，可选 `oss` |
| `AOLO_OPS_GRAFANA_ROOT_URL` | `http://localhost:5175/api/ops/grafana/` | 运维监管看板地址 |
| `PROMETHEUS_PORT` / `GRAFANA_PORT` | `9090` / `3000` | 监控端口，仅绑定 127.0.0.1 |

## 数据库

使用 5 个 schema：

- `aolo_account`：账户、RBAC、店铺、地址、审计
- `aolo_product`：分类、商品、SKU、图片
- `aolo_trade`：购物车、订单、支付、售后、资金、营销、`notify_outbox`
- `aolo_bff`：只读视图，供看板与导出查询
- `aolo_notify`：通知
- `aolo_agent`：智能客服模型厂商配置、会话与消息（含回答反馈）、RAG 知识库文档与分块、未命中提问记录

建表脚本在 `db/`。v1 为初始表结构，v2、v3 为业务增量，v4 拆出通知库，v5 拆出账户、商品、交易三域并建立 BFF 视图，v6 增加运维监管菜单与权限，v7 创建智能客服库 `aolo_agent` 与平台端智能客服菜单/权限，v8 增加知识库文档/分块表与消息的 RAG 来源列，v9 增加智能客服“运行总览”“知识库”平台菜单与权限，v10 增加回答反馈列、RAG 未命中提问表与知识库在线编辑字段，v11 增加点踩原因列，v12 增加会话滚动摘要字段（`summary`、`summary_until_message_id`、`summary_updated_at`），v13 增加人工坐席接待字段（会话 `human_agent_*` / `human_started_at` / `human_ended_at`，消息 `operator_id` / `operator_name`，消息角色新增 `HUMAN`，会话状态新增 `HUMAN_SERVING`）。旧的 `aolo` 库仅保留只读。

## 接口

- 契约文件：[docs/openapi-all.json](docs/openapi-all.json)，Swagger UI：<http://127.0.0.1:8082/swagger-ui/index.html>
- `/api/public/**` 免登录；`/api/member/**`、`/api/merchant/**`、`/api/platform/**` 需要对应端 Token，请求头 `Authorization: Bearer <token>`
- 响应格式 `{ code, msg, data }`，未登录返回 401，无权限返回 403
- 金额为 number，时间为 ISO-8601，分页参数 `pageNum`、`pageSize`，响应头带 `X-Trace-Id`
- 智能客服：买家/游客对话走 `/api/agent/**`（消息接口返回 `text/event-stream`）；MCP Server 端点为 `/api/agent/mcp`（JSON-RPC 2.0，支持 `initialize`、`tools/list`、`tools/call`）；买家点赞/点踩反馈 `POST /api/agent/conversations/{conversationNo}/messages/{messageId}/feedback`（body：`{value: 1|-1|0, reason?: WRONG_INTENT|INACCURATE|NOT_FOUND|OTHER}`，点赞/取消会清空点踩原因），本人历史会话列表 `GET /api/agent/conversations`、人工接待期间的增量轮询 `GET /api/agent/conversations/{no}/updates?afterId=0`（返回最新会话状态与 `afterId` 之后的新消息）；平台端运行总览 `/api/platform/agent/overview`、近 7 天趋势 `GET /api/platform/agent/overview/trend?days=7`、会话详情 `GET /api/platform/agent/conversations/{no}`（含 `summary` 上下文摘要）、人工坐席 `POST /api/platform/agent/conversations/{no}/human/accept`（开始接待）、`POST .../human/messages`（回复，待人工会话自动接入）、`POST .../human/end`（结束接待恢复智能客服）、知识库 `/api/platform/agent/kb/**`（文档增删改查、`POST /kb/reindex` 重建索引、`GET /kb/eval` RAG 评测、`POST /kb/search` 检索测试）、模型接入与会话记录走 `/api/platform/agent/**`；MCP 端点超过每分钟限流返回 HTTP 429 与 JSON-RPC 错误（-32000）

## 测试

后端启动后运行接口测试，默认请求 `http://127.0.0.1:8081`，可用 `AOLO_BASE_URL` 覆盖。

```powershell
node tests/api/run.mjs
node tests/api/run.mjs --write
node tests/api/funds.mjs
node tests/api/sla-ws.mjs
node tests/api/security.mjs
node tests/api/gateway-auth.mjs
node tests/api/nacos-discovery.mjs
node tests/api/rabbitmq-notify.mjs
node tests/api/agent.mjs
node tests/api/load.mjs
```

`agent.mjs` 会自带一个 mock 的 OpenAI 兼容模型服务，覆盖厂商配置与掩码、MCP 协议握手/工具调用/错误码/端点限流、RAG 知识库召回与评测集/未命中记录、知识库在线新增/编辑/删除/恢复默认/重建索引、平台端运行总览（含厂商健康度熔断、反馈统计/点踩原因分布与近 7 天趋势）、长对话滚动摘要与摘要注入、买家/游客历史会话列表、回答点赞/点踩与点踩原因、转人工标记与人工坐席接待/回复/结束/增量轮询、多厂商故障切换与连续失败熔断，无需真实 API Key。

`--write` 会写入测试数据，对共享环境执行前先备份数据库。

前端构建与模块检查：

```powershell
cd aolo-web
npm run build

node scripts/check-module-boundaries.mjs
```

商家端与平台端同样执行 `npm run build`。CI 配置在 `.github/workflows/ci.yml`，包含后端打包、三端构建、Compose 校验、接口回归与压测。

## 文档

- [docs/openapi-all.json](docs/openapi-all.json)：全量 OpenAPI 契约
- [docs/api-v1.md](docs/api-v1.md)：V1 接口基线
- [docs/plan-b-microservices.md](docs/plan-b-microservices.md)：微服务化方案、Phase 4 收尾与回滚清单、运维监管
- [docs/phase3-domain-split-design.md](docs/phase3-domain-split-design.md)：按业务域拆分设计
- [docs/phase4-gateway-auth-design.md](docs/phase4-gateway-auth-design.md)：网关统一鉴权
- [docs/phase4-nacos-discovery-design.md](docs/phase4-nacos-discovery-design.md)：Nacos 注册发现
- [docs/phase4-rabbitmq-notify-design.md](docs/phase4-rabbitmq-notify-design.md)：RabbitMQ 通知通道
- [docs/t1215-funds-design.md](docs/t1215-funds-design.md)：资金闭环设计
- [docs/t1216-ux-design.md](docs/t1216-ux-design.md)：售后 SLA 与通知中心
- [docs/perf-report.md](docs/perf-report.md)：压测报告
- [docs/superpowers/specs/2026-12-27-agent-customer-service-design.md](docs/superpowers/specs/2026-12-27-agent-customer-service-design.md)：智能客服 Agent 设计文档（含实现进展与总体链路 / 对话时序图）
- [docs/architecture.html](docs/architecture.html)：架构说明
- [docs/test-data.md](docs/test-data.md)：测试数据说明
- [docs/apifox-sync.md](docs/apifox-sync.md)：Apifox 同步说明

三端视觉设计稿在 `design/buyer-v4`、`design/merchant-v4`、`design/platform-v4`。

## 注意事项

- 智能客服需平台超管在「智能客服·模型接入」配置至少 1 个启用的 OpenAI 兼容模型厂商（Base URL 需包含 `/v1` 等版本前缀）后才能回答；未配置时买家端提示“智能客服暂未配置”。
- RAG 知识库文档在 `aolo-backend/aolo-agent-service/src/main/resources/kb/` 下（Markdown，当前 24 篇、47 个分块），`agent` 服务启动时按段落/长度切块并计算内容哈希幂等入库。平台超管可在「智能客服 · 知识库」在线新增/编辑/删除文档、恢复内置文档默认内容、点击“重建索引”重新同步内置 Markdown、查看分块、做检索测试并查看 RAG 评测集（Recall@3 / MRR@3，评测集在 `src/main/resources/kb-eval/cases.json`）；人工编辑过的内置文档不会被重建索引覆盖。在「智能客服 · 运行总览」可查看 Agent 运行指标、模型厂商健康度与熔断状态、回答满意度、点踩回答与 RAG 未命中提问；买家可在每条回答下方点赞/点踩。
- 一商家一店铺，未接入真实微信支付，退款走 Mock 或支付宝沙箱；生产部署需要配置 `ALIPAY_NOTIFY_URL`。
- 佣金只对新支付订单生成，历史订单无记录。
- 公开目录缓存详情 60 秒、列表与店铺商品 2~5 分钟，下单和支付以实时库存为准。
- 上传文件默认保存在 `uploads/`，可通过 `AOLO_FILE_*` 切换到 OSS。
- 定时任务每 60 秒扫描一次，关单最多延迟约 1 分钟。
- 重建后端容器后三端出现 502 时，执行 `docker compose restart gateway web merchant platform`。
- 修改 Grafana 看板 JSON 后执行 `docker compose restart grafana`。
- 清空数据：`docker compose down -v`。
