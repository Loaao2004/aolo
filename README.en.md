# Aolo Multi-Vendor E-Commerce Platform

[中文](README.md) | English

[![CI](https://github.com/Loaao2004/aolo/actions/workflows/ci.yml/badge.svg)](https://github.com/Loaao2004/aolo/actions/workflows/ci.yml)
![Java](https://img.shields.io/badge/Java-17-orange)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.5-6DB33F)
![Vue](https://img.shields.io/badge/Vue-3.5-42b883)
![MySQL](https://img.shields.io/badge/MySQL-8.0-4479A1)

Aolo is a multi-vendor e-commerce system with three separate frontends (buyer, merchant and platform) and a Spring Boot backend split by business domain. It can be started with a single Docker Compose command or run locally from source.

## Features

- Buyer portal: home, categories, search and filters, product details, flash sales, cart, checkout, payments, orders, after-sales, coupons, favorites, reviews, notifications, shipping addresses.
- Merchant portal: dashboard, product management, order shipping, after-sales handling, review replies, shop settings, sub-accounts and roles, penalty records, finance center, notifications.
- Platform portal: governance dashboard, merchant onboarding review, product review, categories, orders, after-sales arbitration, coupons, banners, flash sales, commission rules, settlement and withdrawal review, violation penalties, platform accounts and RBAC, audit logs, operations monitoring.
- Independent login sessions for the three portals, backed by Sa-Token + Redis; RBAC and audit logging on the platform side.
- Gateway-level authentication and Nacos service discovery, falling back to static upstreams when Nacos is unavailable.
- Notifications are written to an Outbox table, delivered through RabbitMQ and idempotently stored by the notify service, with retry and dead-letter queues and a Redis Stream fallback.
- Real-time notifications over WebSocket.
- AI customer service: a global floating entry and chat drawer on the buyer portal; guests and signed-in buyers can ask questions, receive streamed SSE answers, rate each answer with thumbs up/down (a thumbs-down can carry a reason: off-topic / inaccurate / not found / other, followed by a one-click human-handoff link) and browse/switch past conversations in a history list, while the agent calls read-only tools for products, orders, after-sales and coupons and returns in-app links. Platform admins can configure multiple OpenAI-compatible providers (encrypted API keys, masked display, least-in-flight plus weighted routing with automatic failover, success-rate/latency stats and a circuit breaker that cools down repeatedly failing providers) and get an **Overview** (provider health, MCP tools, RAG knowledge base, conversation / pending-handoff / tool-call / token metrics, answer satisfaction, thumbs-down reason distribution and a problem list to improve, RAG miss queries, 7-day trend), **Providers**, **Knowledge Base** (24 rule/FAQ documents, 47 chunks, online create/edit/reset, reindex, chunk viewer, retrieval test and a RAG evaluation set with Recall@3 / MRR@3) and **Conversations** ("user requested human support" alert plus **human agent service**: platform operators can accept a waiting conversation, reply to the buyer directly and end the session to return to the AI agent; the buyer drawer polls for human replies and status changes). Tools are discovered and invoked via MCP (JSON-RPC 2.0 over Streamable HTTP: `initialize`, `tools/list`, `tools/call`) with local fallback when MCP is unavailable; RAG uses lightweight retrieval (document chunking + domain lexicon + BM25) that injects matched snippets into the prompt and labels "参考规则" under answers, and logs rule-like queries that miss the knowledge base for later document updates; long conversations are trimmed by a message-count limit and an estimated token budget, and messages that fall out of the window are compressed into a rolling conversation summary (with an extractive fallback when the model call fails) stored on the conversation and injected into later requests; the MCP endpoint is rate limited per guest / credential / IP (60 requests per minute by default).
- Atomic stock reservation, idempotent order placement with `requestId`, and order splitting by shop.
- Prometheus metrics, Grafana dashboards (in Chinese) and alerting rules.

## Project Structure

```text
aolo/
├── aolo-backend/        # Spring Boot multi-module backend
├── aolo-web/            # Buyer portal
├── aolo-merchant/       # Merchant portal
├── aolo-platform/       # Platform portal
├── db/                  # Database scripts
├── docker/              # Dockerfiles, Nginx, init scripts, Grafana config
├── design/              # Design files for the three portals
├── docs/                # Documentation
├── scripts/             # Local startup and check scripts
├── tests/api/           # API tests and load tests
└── docker-compose.yml
```

## Architecture

```mermaid
flowchart LR
    web[aolo-web buyer] --> gw[aolo-gateway :8081]
    merchant[aolo-merchant merchant] --> gw
    platform[aolo-platform platform] --> gw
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

| Service | Port | Responsibility |
|---|---|---|
| `aolo-gateway` | 8081 | Unified REST entry point, login checks for the three portals, service discovery and routing |
| `aolo-account-service` | 8084 | Login and registration for the three portals, buyer addresses, merchants and shops, platform accounts and RBAC, auditing |
| `aolo-product-service` | 8085 | Categories, products and SKUs, images, shops, storefront, product review, files, stock |
| `aolo-trade-service` | 8086 | Cart, orders, payments, after-sales, finance, coupons, flash sales, reviews and favorites, notification Outbox |
| `aolo-admin` | 8082 | BFF for dashboard and export aggregation, and proxy for operations monitoring |
| `aolo-notify-service` | 8083 | Notification APIs, WebSocket push, RabbitMQ consumption |
| `aolo-agent-service` | 8087 | AI customer service: multi-provider model access and routing, tool-calling agent chat (SSE), human-handoff flagging, platform conversation monitoring |
| `aolo-web` / `aolo-merchant` / `aolo-platform` | 5173 / 5174 / 5175 | Nginx sites for the three portals, proxying `/api`, `/uploads` and `/demo` to the gateway |

Under `aolo-backend`, the backend is divided into 15 Maven modules: `common`, `registry`, `account`, `auth`, `account-service`, `product`, `product-service`, `trade`, `clients`, `integration`, `trade-service`, `notify-service`, `agent-service`, `gateway`, `admin`. The backend stack is Java 17, Spring Boot 3.5, MyBatis-Plus, Sa-Token, SpringDoc and Spring WebSocket; the frontends use Vue 3, Vite, TypeScript, Element Plus, Pinia, Vue Router and Axios.

Middleware: MySQL 8, Redis 7, Nacos 2.4 and RabbitMQ 3.13. Observability uses Prometheus and Grafana, started with `--profile observability`.

## Quick Start

Docker and Docker Compose are required.

```powershell
copy docker\env.example .env
docker compose up -d --build

# Start Prometheus and Grafana
docker compose --profile observability up -d prometheus grafana
```

| Entry | URL |
|---|---|
| Buyer portal | <http://localhost:5173> |
| Merchant portal | <http://localhost:5174> |
| Platform portal | <http://localhost:5175> |
| Gateway | <http://localhost:8081> |
| Swagger UI | <http://127.0.0.1:8082/swagger-ui/index.html> |

Demo accounts:

| Portal | Account | Password |
|---|---|---|
| Buyer | `buyer01` ~ `buyer08` | `123456` |
| Merchant | `merchant01` ~ `merchant36` | `123456` |
| Platform admin | `admin` | `admin123` |
| Write-test account | `wbqa01` | `123456` |

On first startup, the scripts under `db/` create the tables and import demo data. When upgrading an existing data volume, run `db/v5_domain_schemas.sql`, `db/v6_ops_monitor.sql`, `db/v7_agent.sql`, `db/v8_agent_rag_mcp.sql`, `db/v9_agent_console.sql`, `db/v10_agent_improvements.sql`, `db/v11_agent_feedback_reason.sql`, `db/v12_agent_conversation_summary.sql` and `db/v13_agent_human_service.sql` manually.

If the default ports are taken, change `*_PORT` in `.env`. If the platform portal does not run on 5175, also set `AOLO_OPS_GRAFANA_ROOT_URL` to `http://localhost:<PLATFORM_PORT>/api/ops/grafana/`.

## Local Development

JDK 17, Maven, Node.js 22, MySQL 8 and Redis 7 are required.

```powershell
cd aolo-backend
mvn -q -DskipTests package
..\scripts\start-local.ps1
```

Database and Redis settings for each service are in `src/main/resources/application-dev.yml`; copy the `*.example` file in the same directory and adjust it. The gateway needs its own configuration under `aolo-gateway`, with the Redis password filled in. Locally, Nacos and RabbitMQ are disabled by default and notifications go through `redis-stream`.

Start the three frontends separately:

```powershell
cd aolo-web
npm install
npm run dev
```

The merchant portal defaults to 5174 and the platform portal to 5175. Vite proxies `/api`, `/uploads` and `/demo` to `http://127.0.0.1:8081`, and `/api/ws` to `http://127.0.0.1:8083`.

## Configuration

See [`docker/env.example`](docker/env.example) for the full list of variables.

| Variable | Default | Description |
|---|---|---|
| `MYSQL_ROOT_PASSWORD` | `aolo123456` | MySQL root password |
| `REDIS_PASSWORD` | `aolo123456` | Redis password |
| `PLATFORM_ADMIN_PASSWORD` | `admin123` | Platform super-admin password |
| `GATEWAY_PORT` / `BACKEND_PORT` / `ACCOUNT_PORT` / `PRODUCT_PORT` / `TRADE_PORT` / `NOTIFY_PORT` | `8081` / `8082` / `8084` / `8085` / `8086` / `8083` | Backend ports |
| `WEB_PORT` / `MERCHANT_PORT` / `PLATFORM_PORT` | `5173` / `5174` / `5175` | Frontend ports |
| `AGENT_PORT` | `8087` | AI customer service port |
| `AOLO_AGENT_SECRET` | `aolo-dev-agent-secret-change-me` | Encryption secret for provider API keys (change in production; re-enter stored keys after changing) |
| `AOLO_AGENT_MCP_ENABLED` / `AOLO_AGENT_RAG_ENABLED` | `true` / `true` | Enable MCP tool protocol and RAG knowledge base retrieval |
| `AOLO_AGENT_PROVIDER_FAILURE_THRESHOLD` / `AOLO_AGENT_PROVIDER_COOLDOWN_SECONDS` | `3` / `30` | Consecutive provider failures that trip the circuit breaker and cooldown seconds |
| `AOLO_AGENT_HISTORY_LIMIT` / `AOLO_AGENT_HISTORY_TOKEN_BUDGET` / `AOLO_AGENT_MCP_RATE_LIMIT` | `20` / `2400` / `60` | History message cap, estimated token budget and per-minute MCP endpoint rate limit |
| `AOLO_AGENT_SUMMARY_ENABLED` | `true` | Compress older messages beyond the context budget into a conversation summary injected into later requests |
| `AOLO_NOTIFY_TRANSPORT` | `rabbitmq` | Notification transport; set to `redis-stream` for fallback |
| `AOLO_GATEWAY_AUTH_ENABLED` | `true` | Gateway login check toggle |
| `AOLO_GATEWAY_DISCOVERY_ENABLED` | `true` | Nacos service discovery toggle |
| `AOLO_FILE_STORAGE_TYPE` | `local` | File storage type; `oss` is also supported |
| `AOLO_OPS_GRAFANA_ROOT_URL` | `http://localhost:5175/api/ops/grafana/` | Operations dashboard base URL |
| `PROMETHEUS_PORT` / `GRAFANA_PORT` | `9090` / `3000` | Monitoring ports, bound to 127.0.0.1 only |

## Database

Five schemas are used:

- `aolo_account`: accounts, RBAC, shops, addresses, auditing
- `aolo_product`: categories, products, SKUs, images
- `aolo_trade`: cart, orders, payments, after-sales, finance, marketing, `notify_outbox`
- `aolo_bff`: read-only views for dashboard and export queries
- `aolo_notify`: notifications
- `aolo_agent`: AI customer service provider configuration, conversations and messages (with answer feedback), RAG knowledge documents and chunks, and RAG miss queries

Table creation scripts live in `db/`. v1 is the initial schema, v2 and v3 are business increments, v4 splits out the notification database, v5 splits accounts, products and trade into three domains and creates the BFF views, v6 adds the operations monitoring menu and permissions, v7 creates `aolo_agent` plus the platform AI customer service menus and permissions, v8 adds knowledge base document/chunk tables and the RAG source column on messages, v9 adds the platform "Overview" and "Knowledge Base" menus and permissions, v10 adds answer feedback columns, the RAG miss table and knowledge base online-editing fields, v11 adds the thumbs-down reason column, v12 adds rolling conversation summary fields (`summary`, `summary_until_message_id`, `summary_updated_at`), and v13 adds human agent service fields (`human_agent_id`, `human_agent_name`, `human_started_at`, `human_ended_at` on conversations; `operator_id`, `operator_name` on messages; new `HUMAN` message role and `HUMAN_SERVING` conversation status). The old `aolo` database is kept read-only.

## API

- Contract: [docs/openapi-all.json](docs/openapi-all.json); Swagger UI: <http://127.0.0.1:8082/swagger-ui/index.html>
- `/api/public/**` requires no login; `/api/member/**`, `/api/merchant/**` and `/api/platform/**` require the token of the matching portal via `Authorization: Bearer <token>`
- Responses use `{ code, msg, data }`; 401 when not logged in, 403 when not allowed
- Amounts are numbers, timestamps are ISO-8601, pagination uses `pageNum` and `pageSize`, and responses include `X-Trace-Id`
- AI customer service: buyer/guest chat uses `/api/agent/**` (the message endpoint returns `text/event-stream`); the MCP Server endpoint is `/api/agent/mcp` (JSON-RPC 2.0: `initialize`, `tools/list`, `tools/call`); buyer answer feedback uses `POST /api/agent/conversations/{conversationNo}/messages/{messageId}/feedback` (body: `{value: 1|-1|0, reason?: WRONG_INTENT|INACCURATE|NOT_FOUND|OTHER}`; a thumbs-up or cancel clears the reason) the buyer/guest conversation history list uses `GET /api/agent/conversations`, and incremental polling during human service uses `GET /api/agent/conversations/{no}/updates?afterId=0` (latest conversation status plus messages after `afterId`); platform endpoints include `/api/platform/agent/overview`, the 7-day trend `GET /api/platform/agent/overview/trend?days=7`, conversation detail `GET /api/platform/agent/conversations/{no}` (including the `summary` context summary), human agent actions `POST /api/platform/agent/conversations/{no}/human/accept` (start serving), `POST .../human/messages` (reply; auto-accepts a waiting conversation) and `POST .../human/end` (end service and return to the AI agent), `/api/platform/agent/kb/**` (document CRUD, `POST /kb/reindex`, `GET /kb/eval` RAG evaluation, `POST /kb/search` retrieval test), provider management and conversation records under `/api/platform/agent/**`; requests over the MCP rate limit receive HTTP 429 with a JSON-RPC error (-32000)

## Testing

With the backend running, run the API tests. They target `http://127.0.0.1:8081` by default; override this with `AOLO_BASE_URL`.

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

`agent.mjs` starts a built-in mock OpenAI-compatible provider that covers provider configuration and key masking, the MCP handshake / tool calls / protocol error codes / endpoint rate limiting, RAG knowledge retrieval plus the evaluation set and miss logging, knowledge base create/edit/delete/reset/reindex, the platform overview (provider health, circuit breaker, feedback stats with thumbs-down reason distribution and the 7-day trend), rolling context summary generation and injection, buyer/guest conversation history lists, answer thumbs up/down with reasons, human-handoff flags and human agent accept/reply/end/incremental polling, multi-provider failover and circuit-breaker cooldown, so no real API key is required.

`--write` writes test data, so back up the database before running it against a shared environment.

Frontend build and module boundary check:

```powershell
cd aolo-web
npm run build

node scripts/check-module-boundaries.mjs
```

The merchant and platform portals use the same `npm run build`. CI is configured in `.github/workflows/ci.yml` and covers backend packaging, builds for all three frontends, Compose validation, API regression and load tests.

## Documentation

- [docs/openapi-all.json](docs/openapi-all.json): full OpenAPI contract
- [docs/api-v1.md](docs/api-v1.md): V1 API baseline
- [docs/plan-b-microservices.md](docs/plan-b-microservices.md): microservices plan, Phase 4 wrap-up and rollback checklist, operations monitoring
- [docs/phase3-domain-split-design.md](docs/phase3-domain-split-design.md): domain-split design
- [docs/phase4-gateway-auth-design.md](docs/phase4-gateway-auth-design.md): gateway authentication
- [docs/phase4-nacos-discovery-design.md](docs/phase4-nacos-discovery-design.md): Nacos service discovery
- [docs/phase4-rabbitmq-notify-design.md](docs/phase4-rabbitmq-notify-design.md): RabbitMQ notification channel
- [docs/t1215-funds-design.md](docs/t1215-funds-design.md): closed-loop funds design
- [docs/t1216-ux-design.md](docs/t1216-ux-design.md): after-sales SLA and notification center
- [docs/perf-report.md](docs/perf-report.md): load test report
- [docs/superpowers/specs/2026-12-27-agent-customer-service-design.md](docs/superpowers/specs/2026-12-27-agent-customer-service-design.md): AI customer service agent design (implementation status plus architecture and chat sequence diagrams)
- [docs/architecture.html](docs/architecture.html): architecture overview
- [docs/test-data.md](docs/test-data.md): test data notes
- [docs/apifox-sync.md](docs/apifox-sync.md): Apifox sync notes

Visual design files for the three portals are in `design/buyer-v4`, `design/merchant-v4` and `design/platform-v4`.

## Notes

- AI customer service requires at least one enabled OpenAI-compatible provider configured by the platform super admin under "智能客服·模型接入" (the Base URL must include the version prefix such as `/v1`); otherwise buyers see "智能客服暂未配置".
- RAG knowledge documents live under `aolo-backend/aolo-agent-service/src/main/resources/kb/` (Markdown; currently 24 documents / 47 chunks). The `agent` service splits them by paragraph/length and ingests idempotently by content hash at startup. Platform super admins can create/edit/delete documents, reset built-in documents to the Markdown default, click "重建索引" to resync the built-in files, browse chunks, run a retrieval test and view the RAG evaluation set (Recall@3 / MRR@3, cases in `src/main/resources/kb-eval/cases.json`) under "智能客服 · 知识库"; manually edited built-in documents are not overwritten by reindexing. Under "智能客服 · 运行总览" they can see agent metrics, provider health and circuit-breaker state, answer satisfaction, disliked answers and RAG miss queries; buyers can thumbs-up/down each answer in the chat drawer.
- One merchant owns one shop. Real WeChat Pay is not integrated; refunds use Mock or the Alipay sandbox. For production deployment, configure `ALIPAY_NOTIFY_URL`.
- Commission is only generated for newly paid orders; historical orders have no records.
- The public catalog cache keeps detail pages for 60 seconds and lists and shop products for 2–5 minutes. Orders and payments always use live stock.
- Uploaded files are stored in `uploads/` by default; switch to OSS via `AOLO_FILE_*`.
- Scheduled jobs run every 60 seconds, so order closing can be delayed by up to about one minute.
- If the three portals return 502 after rebuilding backend containers, run `docker compose restart gateway web merchant platform`.
- After editing Grafana dashboard JSON, run `docker compose restart grafana`.
- To wipe data: `docker compose down -v`.
