# 方案 B：最小微服务化（通知域独立服务 + 独立网关）

> 2026-12-16｜实施人：Trae｜状态：**已完成本机跨进程验证 + Docker 真栈重建验收（6 镜像：backend/notify/gateway/web/merchant/platform，网关默认 8081）；并完成方案 C 单体多实例化验证（网关多上游负载均衡 + 双后端实例，本机与 Docker 真栈均通过，见 §10）；Phase 3.1~3.6 域拆分（§11~§16）、Phase 4.1~4.3（§17~§19）与 Phase 4.4 收尾（§20：观测补全 + 文档收口 + 最终验收）均已完成**。
> 相关：`docs/t1216-ux-design.md` §2（WebSocket 协议）、`docs/perf-report.md`（压测基线，§8 第一期真栈复测 / §9 第二期本机验证）。

## 1. 目标与边界

- 目标：用**绞杀者模式（Strangler Fig）**完成最小微服务化——先把「有状态的通知推送 + 通知域读写」整体拆成独立服务，再用独立网关统一 REST 入口，验证“可独立部署 + 可水平扩展 + 事件解耦 + 可观测”的架构路径，全程**不改前端代码、不改接口契约与消息协议**。
- 完成版拆分范围（2 个新部署单元）：
  1. `aolo-notify-service`（8083）：**通知域完整能力**——WebSocket 实时推送（订阅 Redis 频道 `aolo:notify:push`）+ 三端通知 REST（列表 / 未读数 / 单条已读 / 全部已读）。
  2. `aolo-gateway`（8081）：**独立 API 网关**——REST 统一入口，按路径路由到通知微服务或核心单体；WS 升级由边缘 Nginx 直通 notify。
- 不拆：商品、交易、资金、账户、鉴权仍由原模块化单体 `aolo-admin`（8082）承载。
- 不拆原因（耦合评估）：`aolo-trade` 直接引用 `com.aolo.account.*` 40 处（Member/Merchant/Store Mapper+Service、MerchantAccessService/MerchantPermissionService）、`com.aolo.product.*` 23 处（Product/ProductSku Mapper、CategoryService），跨库/跨服务拆账户或商品域成本高、回归面大，留到 Phase 3。
- 不动：前端三端业务代码零改动；接口路径、参数、响应结构、错误码、WS 消息帧格式全部不变。

## 2. 为什么先拆通知域

1. **有状态**：WS 会话在进程内存里，是单体里唯一不能多实例的水平扩展瓶颈；重启单体即断所有长连接。
2. **边界清晰**：推送只需要「收件箱 key + 未读数 + 通知内容」；通知 REST 只读写 `notification` 一张表 + 只读校验（商家主体 / 平台 RBAC），不参与任何业务写事务。
3. **收益直接**：notify 可独立扩缩容/重启，单体变为无状态（只保留 REST + 定时任务，可后续多实例化）；网关让「通知域」对其他服务而言只是一个路由表条目，后续按域拆分只需往网关加路由。
4. **风险最小**：拆分只涉及通知产出后的“最后一跳”与独立读接口，失败可降级（前端仍保留 60s 轮询兜底与 `onopen` 校准）；网关是无状态轻代理，可随时回滚 Nginx 路由。

## 3. 架构（完成版）

```
                        三端前端 Nginx（边缘，5173/5174/5175）
                        ├─ /api/ws/  ─────────────────────────────▶ aolo-notify-service :8083
                        │                                             ├─ WS 会话（握手鉴权 / ping-pong / 4401）
                        │                                             ├─ REST /api/{member|merchant|platform}/notifications/**
                        │                                             └─ 订阅 Redis 频道 aolo:notify:push → 本实例会话下发
                        └─ 其余 /api/、/uploads/、/demo/ ──▶ aolo-gateway :8081（REST 统一入口）
                                                              ├─ /api/{member|merchant|platform}/notifications/** ─▶ notify:8083
                                                              └─ 其余 ─▶ aolo-admin 单体 :8082
                                                                            ├─ 业务 REST（商品/交易/资金/账户/鉴权…）
                                                                            └─ NotificationService 落库 → AFTER_COMMIT publish → Redis Pub/Sub
                                                                                                                                  │
                                                                                     ┌────────────────────────────────────────────┘
                                                                                     ▼
                                                                          notify 实例 A（本地 WS 会话）
                                                                          notify 实例 B（本地 WS 会话）
```

- 共享中间件：MySQL（同一库 `aolo`；notify 只读 `merchant_user/merchant/platform_user/platform_role/platform_menu/platform_role_menu`，读写 `notification` 表）；Redis（Sa-Token 会话共享 + Pub/Sub 频道 `aolo:notify:push`）。
- 事件载荷（Redis 频道 `aolo:notify:push`）：`{"receiverType","receiverId","unreadCount","notification":{...同 REST Notification...}}`。
- notify 输出帧（与拆分前完全一致）：`{"type":"notification","unreadCount":n,"notification":{...}}`；`ping` → `pong`；无/错 token `close(4401)`。
- 多实例：所有 notify 实例订阅同一频道，各自只推给本实例持有的会话；通知 REST 无状态，可经网关轮询到任意实例。

## 4. 路由表（网关 + Nginx + 三端 Vite 一致）

| 入口 | 目标 | 说明 |
|---|---|---|
| Nginx `/api/ws/` | `notify:8083` | WebSocket 升级（upgrade + 3600s），Nginx 直通；Servlet 栈不做 TCP 隧道转发 |
| Nginx 其余 `/api/`、`/uploads/`、`/demo/` | `gateway:8081` | 统一入口 |
| 网关 `/api/{member,merchant,platform}/notifications` 及子路径 | `notify:8083` | 通知域 REST（正则 `^/api/(member\|merchant\|platform)/notifications(/.*)?$`） |
| 网关 `/api/ws/**` | `notify:8083` | 仅作 HTTP 兜底（正常 WS 升级走 Nginx 直通，不会到网关） |
| 网关其余 `/api/**`、`/uploads/**`、`/demo/**` | `backend:8082` | 核心单体（含静态上传文件映射） |
| 网关 `/actuator/**` | 网关自身 | health / info / metrics / prometheus（不被代理） |
| 三端 Vite dev | `/api/ws` → `ws://127.0.0.1:8083`；`/api`、`/demo`、`/uploads` → `http://127.0.0.1:8081` | 本地开发无 Nginx 时同构路由 |

## 5. 代码与配置改动

### 5.1 新增模块 `aolo-backend/aolo-notify-service`（8083，第一期 + 第二期）

- `AoloNotifyApplication`：3 个 Sa-Token `StpLogic`（member/merchant/platform）；`application.yml` 补 `token-prefix: Bearer`（与单体一致，REST 以 `Authorization: Bearer <token>` 携带登录态；WS 握手仍用 query token）。
- **WS（第一期）**：`ws/NotificationWebSocketHandler`（`/api/ws/notify` 握手鉴权，商家按 `merchant_user JOIN merchant` 校验 `NORMAL + APPROVED + deleted=0` 归到 `MERCHANT:{merchantId}` 共享收件箱，`push`、ping/pong、4401）；`ws/NotificationWebSocketConfig`；`push/NotificationPushSubscriber` + `config/RedisSubscriberConfig`（订阅 `aolo:notify:push` 转前端帧）。
- **通知域 REST（第二期）**：
  - `notification/MemberNotificationController`、`MerchantNotificationController`、`PlatformNotificationController`：`GET /api/{端}/notifications`（`unreadOnly` + `PageQuery`）、`GET .../unread-count`、`POST .../{id}/read`、`POST .../read-all`，路径/参数/响应与单体完全一致。
  - `notification/NotificationQueryService`：`JdbcTemplate` 直接操作 `notification` 表；列表 `ORDER BY create_time DESC, id DESC LIMIT ? OFFSET ?`；已读/全部已读均以 `receiver_type + receiver_id` 限定（防越权改他人通知）；`read_flag` 映射为 `Boolean`。
  - `notification/NotificationView`：JSON 字段与单体 `Notification` 实体一致（`id/receiverType/receiverId/type/title/content/bizType/bizNo/readFlag/dedupeKey/createTime`），`createTime` 为 ISO-8601（`2026-12-16T15:01:55`，与 WS 推送载荷同源同格式）。
  - `notification/MerchantAccessGuard`：只读 `merchant_user/merchant`，口径同单体 `MerchantAccessService.requireActive`（账号不存在 → 业务码 401；账号禁用 → 业务码 403「商家账号已被禁用」；商家非 APPROVED / 已删除 → 业务码 403「商家已被禁用」）。
  - `notification/PlatformPermissionChecker`：只读平台 RBAC 四表，口径同单体 `PlatformRbacService.permissionsOf`（账号 NORMAL；SUPER_ADMIN 拥有全部 ENABLED 菜单权限；其他角色须 ENABLED 且经 `role_menu` 绑定 ENABLED 菜单）；`/api/platform/notifications/**` 需 `platform:dashboard:view`，无权限抛 `NotPermissionException`。
  - `web/R`、`PageResult`、`PageQuery`、`BizException`、`GlobalExceptionHandler`：自包含复刻单体的响应/分页/异常口径（`NotLogin` → HTTP 401 + `R{401,"未登录或 Token 失效"}`；`NotPermission/NotRole` → HTTP 403 + `R{403,"无权限"}`；`BizException` → HTTP 200 + 业务码；`BindException`/参数类型错误 → `R{400}`；未知路径 → `R{404}`；兜底 → `R{500}`）。**不依赖 `aolo-common`**，避免把 MyBatis-Plus 等单体组件带入通知服务。
- **可观测性（第二期）**：pom 增 `micrometer-registry-prometheus`；`NotificationWebSocketHandler` 注册指标：
  - `aolo_ws_connections`（gauge，在线收件箱 key 数）
  - `aolo_ws_sessions`（gauge，在线 WS 会话数）
  - `aolo_ws_push_frames_total`（counter，成功下发帧数）
  - `aolo_ws_push_offline_total`（counter，推送事件命中本实例但无在线会话次数）
  - `aolo_ws_handshake_rejected_total`（counter，握手鉴权失败 4401 次数）
  - actuator 暴露 `health,info,metrics,prometheus`；指标公共标签 `application=aolo-notify-service`；开启 `http.server.requests` 直方图桶（`management.metrics.distribution.percentiles-histogram`），Grafana 可按 application 算 P95/P99。

### 5.2 新增模块 `aolo-backend/aolo-gateway`（8081，第二期）

> 端口说明：网关默认 **8081**（与 backend 8082 / notify 8083 连成一段）。不默认用 8080 的原因：Windows + Docker Desktop/WSL 常把 7981–8080 划入动态保留端口段，主机绑定/映射 8080 会报 `bind: An attempt was made to access a socket in a way forbidden by its access permissions`（本机 12-16 真栈重建时实测命中）；宿主端口可用 `GATEWAY_PORT` 覆盖。

- 选型：**Spring MVC + JDK `java.net.http.HttpClient` 轻量反向代理**（不引入 Spring Cloud Gateway / 新中间件，避免与 Boot 3.5 的版本矩阵和额外依赖；功能边界清晰：按路径转发 HTTP + 可观测）。
- `config/GatewayProperties`：`aolo.gateway.backend-uri`（dev `http://127.0.0.1:8082` / docker `http://backend:8082`）、`notify-uri`（dev `http://127.0.0.1:8083` / docker `http://notify:8083`）、`connect-timeout=3s`、`request-timeout=60s`；支持环境变量 `AOLO_GATEWAY_BACKEND_URI` / `AOLO_GATEWAY_NOTIFY_URI` 覆盖。
- `proxy/GatewayRouter`：路径 → `NOTIFY` / `BACKEND`（规则见 §4 路由表）。
- `proxy/GatewayProxyController`：只映射 `/api/**`、`/uploads/**`、`/demo/**`；原样保留 method/原始路径/query/请求体与业务请求头；过滤逐跳头（`Connection/Keep-Alive/Transfer-Encoding/Upgrade/Host/Content-Length/Expect/Accept-Encoding` 等）；附加 `X-Forwarded-For / X-Real-IP / X-Forwarded-Proto / X-Forwarded-Host`；透传下游状态码、响应头（除逐跳与 `Content-Length/Date`）与响应体（含 xlsx 下载、上传图片等二进制）；下游不可达 → HTTP 502、超时 → HTTP 504，响应体为 `{"code":5xx,"msg":"...","data":null}`。
- **multipart 原样转发**：`spring.servlet.multipart.enabled: false`（网关不解析 multipart，直接把原始字节转发给后端，避免受 Spring 默认 1MB 上传上限影响；真实上限由 Nginx `client_max_body_size 10m` 与后端 5MB/10MB 控制）。
- 指标：`aolo_gateway_requests_total{route,status}`（counter，按下游与状态码）、`aolo_gateway_proxy_duration_seconds{route}`（timer，转发耗时，按路由建 Timer 并开启 `publishPercentileHistogram` → 输出 `_bucket` 供 P95/P99），另含 Spring 自带 `http_server_requests_seconds`（同样开启直方图桶）；actuator 暴露 `health,info,metrics,prometheus`；指标公共标签 `application=aolo-gateway`。
- 网关不做鉴权/限流（沿用下游自身的 Sa-Token/RBAC 校验），保持无状态、可多实例。

### 5.3 单体 `aolo-trade`

- 删除 `notification/controller/{Member,Merchant,Platform}NotificationController.java`（通知 REST 迁入 notify）。
- 保留：`NotificationService`（落库/去重/事件）、`NotificationCreatedEvent`、`NotificationPushPublisher`（`@TransactionalEventListener(AFTER_COMMIT, fallbackExecution=true)` 计算未读数后 `StringRedisTemplate.convertAndSend("aolo:notify:push", payload)`）。
- `SaTokenExceptionHandler` / `GlobalExceptionHandler` / `ApiPermissionService` 等保持不变（`/api/platform/notifications/**` 规则在 notify 侧同口径复刻；单体不再有对应 controller）。

### 5.4 路由与部署

- `docker/nginx/frontend.conf`：`/api/ws/` → `notify:8083`（不变）；`/api/`、`/uploads/`、`/demo/` → `gateway:8081`。
- `docker-compose.yml`：新增 `gateway` 服务（`docker/gateway.Dockerfile`，`${GATEWAY_PORT:-8081}:8081`，actuator healthcheck，`depends_on: backend/notify healthy`）；三端 `depends_on` 增 `gateway healthy`；`prometheus` 增 `depends_on: notify/gateway`。
- `docker/env.example` 增 `GATEWAY_PORT=8081`。
- 三端 `vite.config.ts`：`/api`、`/demo`、`/uploads` → `http://127.0.0.1:8081`；`/api/ws` → `ws://127.0.0.1:8083`（不变）。
- `scripts/start-local.ps1`：增启 gateway jar（8081）并加入等待列表与端口提示（顺序：backend 8082、notify 8083、gateway 8081、三端）。
- `docker/observability/prometheus.yml`：新增 scrape job `aolo-notify`（`notify:8083`）与 `aolo-gateway`（`gateway:8081`），保留 `aolo-backend`（`backend:8082`）。
- `docker/observability/grafana/dashboards/aolo-microservices.json`：新增方案 B 看板「Aolo 通知域与网关（方案 B）」（12 面板：三服务 HTTP QPS/P95/状态码、网关按路由 QPS/状态码/耗时 P95/P99、通知域 WS 在线/推送帧/离线推送/握手拒绝、通知 HTTP 按 uri/status、通知域 JVM/Hikari、网关 JVM）；Grafana provisioning 自动加载，保留 `aolo-overview.json` 后端总览。
- CI（`.github/workflows/ci.yml`）api job：额外启动 gateway jar（8081，`AOLO_GATEWAY_BACKEND_URI=http://127.0.0.1:8082`、`AOLO_GATEWAY_NOTIFY_URI=http://127.0.0.1:8083`）并等 `/actuator/health`；`run/funds/sla-ws/security/load` 全部改走 `AOLO_BASE_URL=http://127.0.0.1:8081`；`sla-ws` 保留 `AOLO_WS_BASE_URL=http://127.0.0.1:8083`（WS 不经网关）。
- `tests/api/sla-ws.mjs`：无需改动（已支持 `AOLO_BASE_URL` 与 `AOLO_WS_BASE_URL`）。

## 6. 设计决策与权衡

| 决策 | 选择 | 理由 |
|---|---|---|
| 通知域范围 | WS 推送 + 通知 REST 都归 notify（第二期） | 通知域内聚（同一收件箱契约、同一服务扩缩容）；避免“推送在微服务、读接口在单体”的割裂；改动集中在 notify 内 |
| 网关选型 | Spring MVC + JDK HttpClient 轻量反向代理，而非 Spring Cloud Gateway | 零新增中间件/依赖、无版本矩阵风险；本项目只有 2 个下游、静态路由表，轻代理足够；后续若要限流/鉴权/灰度可平滑替换为 Spring Cloud Gateway / Kong（路由表不变） |
| WS 是否过网关 | 否：Nginx `/api/ws/` 直通 notify | 网关是 Servlet 栈，不做 TCP 隧道转发；WS 需要长连接升级与 3600s 读超时，Nginx 已成熟；对外仍是同源 `/api/ws/notify` |
| 通知 REST 鉴权 | notify 内只读 SQL 复刻（商家主体校验 + 平台 RBAC） | 与单体口径一致（同一张表/同一状态机），无跨服务同步调用；错误码/文案/HTTP 状态逐项对齐（401/403/业务码 401/403） |
| 响应契约 | notify 自包含 `R/PageResult/PageQuery/GlobalExceptionHandler` | 不依赖 `aolo-common`，避免带入 MyBatis-Plus 等单体自动配置；JSON 字段与单体逐字一致 |
| 数据库 | 共享 MySQL（不拆库） | 最小改动；notify 只读 6 张表 + 读写 `notification` 表；按域分库留到 Phase 3 |
| 事件总线 | 复用 Redis Pub/Sub | 零新中间件；消息可丢（客户端有轮询兜底 + 重连校准），无需持久化队列 |
| 会话鉴权 | Sa-Token 共享 Redis（三套 StpLogic + `token-prefix: Bearer`） | 与单体同一登录态，无需新签发/网关鉴权；前后端 Token 传递方式不变 |
| 网关请求体 | 按字节缓冲转发，multipart 不解析 | 单请求上限 10MB（Nginx），内存占用可控；保证上传/导出二进制原样透传 |

## 7. 验证记录

### 7.1 本机跨进程验证（2026-12-16 下午，gateway 18080 → backend 18082 / notify 18083，本机 MySQL 8 + Redis 8）

环境：`aolo-admin` jar（18082，dev）+ `aolo-notify-service` jar（18083，dev）+ `aolo-gateway` jar（18080，env `AOLO_GATEWAY_BACKEND_URI=http://127.0.0.1:18082`、`AOLO_GATEWAY_NOTIFY_URI=http://127.0.0.1:18083`）；测试前备份 `.tmp/backup-local-pre-planb2.sql`，测试后已还原（notification=10 / platform_user=1 / platform_role=3 / withdrawal=2 / order_main=360，与基线一致）。

| 验证项 | 结果 |
|---|---|
| `mvn -q -DskipTests package`（含 gateway / notify 新模块） | ✓ |
| `run.mjs`（`AOLO_BASE_URL=http://127.0.0.1:18080`） | **38/38**（1 skipped） |
| `funds.mjs`（经网关，含通知 REST 读/已读、xlsx 导出、售后通知全部已读） | **14/14** |
| `sla-ws.mjs`（REST 经网关 18080；WS 直连 18083） | **10/10**（SLA 配置/校验/权限、WS 4401、三端握手、提现申请→平台 / 驳回→商家推送、unreadCount 与 REST 一致） |
| `security.mjs`（经网关，含跨端 token、越权、限流、伪造图片上传拒绝） | **9/9** |
| `.tmp/planb2-gateway-check.mjs`（专项验收） | **28/28** |
| 负载冒烟（CI 同配置：public 100 请求 / 并发 5，经网关） | 0 错误，RPS 266.18，avg 11.3ms，P95 17.54ms（见 `docs/perf-report.md §9`） |

`planb2-gateway-check.mjs` 专项覆盖（28 项）：
- 通知 REST 经网关：前端结构（`pageNum/pageSize/total/list`）、列表项 11 个字段与单体和 WS 契约一致、`readFlag` 布尔、`createTime` ISO、`unreadOnly=true` 仅未读、分页边界（`pageNum=0→1`、`pageSize=1000→100`）。
- 鉴权：未登录 → HTTP 401 + `code=401`「未登录或 Token 失效」；商家 token 访问买家通知 401；买家 token 访问平台通知 401；未登录 POST read-all 401。
- 迁移确认：直连单体 18082 `/api/member/notifications` → 404（controller 已删除）；同请求经网关 18080 → 200（notify 提供）。
- 越权隔离：买家 token 调 `POST /api/merchant/notifications/{id}/read` 后商家未读数不变（8→8）、条目仍未读。
- 平台通知 + RBAC 复刻：SUPER_ADMIN 列表/未读数 200、单条已读未读 -1；新建无菜单受限角色 + 账号 → 访问平台通知 **HTTP 403 + code 403「无权限」**（`unread-count` 同样 403）；授予 `platform:dashboard:view` 菜单后即时 200。
- 文件上传与静态资源：真实 PNG 经网关 `POST /api/merchant/files/upload` 成功，再经网关 `/uploads/...` 读取字节完全一致（multipart 原样转发）。
- 后端 404 响应经网关原样透传（code 404）。
- 指标：网关 `/actuator/prometheus` 含 `aolo_gateway_requests_total{route=notify|backend,status}` 与 `aolo_gateway_proxy_duration_seconds`；notify `/actuator/prometheus` 含 `aolo_ws_push_frames_total > 0`（sla-ws 推送帧）、WS 连接时 `aolo_ws_connections=1 / aolo_ws_sessions=1`、断开后归零。
- 另手工验证：禁用商家账号（`merchant_user.status=DISABLED`）后商家 token 访问通知 REST → HTTP 200 + `code=403`「商家账号已被禁用」，恢复 NORMAL 后返回 200（已随库还原）。

### 7.2 Docker 真栈验收（2026-12-16 下午，6 镜像重建后）

- 环境：`docker compose up -d --build backend notify gateway web merchant platform`。首次启动 `gateway` 映射 8080 失败（本机 Windows 保留端口段 7981–8080：`bind: An attempt was made to access a socket in a way forbidden by its access permissions`），网关默认端口改为 **8081**（与 8082/8083 连成一段）并重建 gateway + 三端前端镜像后，6 容器全部 healthy（gateway 8081、backend 8082、notify 8083、web 5173、merchant 5174、platform 5175）。
- 接口验收（经 5173 Nginx → gateway:8081；WS 经 5173 `/api/ws/` → notify:8083，`AOLO_BASE_URL=http://localhost:5173`）：`run.mjs` **38/38**、`funds.mjs` **14/14**、`sla-ws.mjs` **10/10**、`security.mjs` **9/9**。
- UI 烟测（`.tmp/pw/t1216-realtstack-smoke.mjs`，辅助 API 基址改为 `http://localhost:5173/api`）：**5/5**（平台 390 Tabbar 56/55 + 页头阈值动态 + SLA 弹窗 24/48；平台 1440 经 Nginx WS 实收提现申请推送角标 10→11，**107ms**，下拉首条为新申请；商家 1440 售后 SLA 展示；买家 1440/390 铃铛 + 通知中心无溢出；三端 console 0）。
- 压测对比：见 `docs/perf-report.md §9.2`（public 320.05 / 385.20 RPS、dashboard 145.22 / 145.44 RPS、checkout 复跑 10.33 RPS / P95 85.16ms；秒杀 54 并发两轮均成功 5 = 库存、零超卖；全部 0 错误）。
- 指标实测：gateway `/actuator/prometheus` 的 `aolo_gateway_requests_total{route=backend|notify,status}` 与 notify 的 `aolo_ws_*` 指标均有数据；公网 `https://7f2da435.r32.cpolar.top` `/` 与 `/api/public/health` 均 200。
- Docker 库已还原（`.tmp/backup-docker-pre-planb2.sql`：notification 43 / platform_user 1 / withdrawal 2 / bill 62 / after_sale 74 / order_main 361）。

### 7.3 可观测性实测（2026-12-16 下午，observability profile：Prometheus 9090 + Grafana 3000）

- 启动：`docker compose --profile observability up -d prometheus grafana`（同时重建 notify / gateway 镜像以生效直方图桶配置：notify/gateway 开启 `http.server.requests` 直方图桶，gateway 转发 Timer `publishPercentileHistogram`）。
- 结果（`.tmp/observability-dash-check.mjs` **9/9**，结果 `.tmp/observability-dash-check-result.json`）：
  - Prometheus 三个 scrape job 全部 `up`：`aolo-backend`、`aolo-notify`、`aolo-gateway`。
  - 直方图桶已产生：notify / gateway `http_server_requests_seconds_bucket`（各 305 series）、`aolo_gateway_proxy_duration_seconds_bucket`（138 series），面板 P95/P99 可算。
  - 通知 WS 在线 gauge 随连接变化：经 5173 建立独立收件箱连接后 `aolo_ws_connections 1→2`、`aolo_ws_sessions 1→2`，断开后回落到 `1`（基线 1 为浏览器已打开的会话）。
  - 新看板 `aolo-microservices`（标题「Aolo 通知域与网关（方案 B）」）12 面板 / 19 条 PromQL 在 Prometheus 全部有数据；Grafana API 已加载 `aolo-overview` 与 `aolo-microservices` 两个看板。
  - 浏览器渲染（`.tmp/pw/grafana-dashboard-shot.mjs`）：12 个面板全部渲染、console 0；截图 `.tmp/grafana-aolo-microservices.png`、`.tmp/grafana-aolo-microservices-2.png`。
- 访问：Grafana `http://localhost:3000`（admin / admin123）→ Dashboards → Aolo → 「Aolo 通知域与网关（方案 B）」；Prometheus `http://localhost:9090`。该 profile 不影响默认栈，需要时 `--profile observability` 启动。

### 7.4 第一期记录（保留备查：仅 WS 拆分，Docker 真栈 5 镜像 `49d3b9c`）

- `run.mjs` 38/38；`funds.mjs` 14/14；`sla-ws.mjs` 经 5173 Nginx（`/api/ws/` → `notify:8083`）10/10；真栈 UI 烟测 5/5（平台 WS 推送角标 5ms +1、Tabbar 56/55、商家 SLA、买家通知中心 1440/390、console 0）；双 notify 实例广播均收到（A 40ms / B 0ms）；压测对比见 `docs/perf-report.md §8`（REST 0 错误，秒杀 54 并发零超卖）。

## 8. 风险与回滚

- **网关单点**：gateway 不可用则全部 REST（含三端页面数据、通知 REST）不可用；WS 不受影响（Nginx 直通 notify）。缓解：网关无状态可多实例/快速重启（`docker compose restart gateway`）；应急回滚：把 `docker/nginx/frontend.conf` 的 `/api/`、`/uploads/`、`/demo/` 指回 `backend:8082`，并在 Nginx 增加精确路由 `/api/member/notifications`、`/api/merchant/notifications`、`/api/platform/notifications` → `notify:8083`（或 `git revert` 本批提交回到第一期）。
- **性能开销**：每个 REST 请求多一跳 HTTP 转发（同机回环）；真栈压测对比见 `docs/perf-report.md §9.2`（6 镜像重建后 0 错误，未观察到超出单机单轮波动的可见退化）；网关按字节缓冲响应体，大文件导出/上传有内存开销（单请求上限 10MB，当前业务可接受）。
- **notify 不可用**：WS 断开（前端自动重连 + 60s 轮询兜底）；通知 REST 502/504（经网关返回统一 JSON）；通知产出/落库仍在单体，不受影响。
- **数据口径**：notify 只读复刻的商家/平台校验若与单体后续演进不一致，需同步修改 `MerchantAccessGuard` / `PlatformPermissionChecker`（Phase 3 拆分账户服务后改为服务间调用/缓存）。
- **回滚**：`git revert` 第二期提交即可恢复单体通知 REST + Nginx 直连 backend（第一期 WS 拆分可独立保留）；数据无变更、无需迁移。

## 9. 后续路线（Phase 3+）

1. **按域拆分**：账户（auth/account）、商品（product）、交易（trade：购物车/订单/支付/售后/资金）；接口契约已由 `docs/openapi-all.json` 固定，MyBatis Mapper 边界清晰；拆分后只需在网关路由表追加条目并移除对应 controller。**Phase 3 设计评审稿已产出**：`docs/phase3-domain-split-design.md`（服务边界、45 张表归属、跨模块耦合量化、库存/通知/聚合等策略、分阶段迁移路线、最小试点建议与待决策点）。
2. **数据拆分**：各服务独立 schema/库，跨域查询改本地冗余/事件同步/API 组合；notify 的商家/平台校验改调账户服务或缓存。
3. **网关增强**：鉴权前置/限流/灰度/重试与熔断（可平滑替换为 Spring Cloud Gateway / Kong，路由表与 Nginx 配置不变）；WS 也可按需由网关支持升级（或继续由边缘 Nginx 直通）。
4. **可观测性深化**：已落地——Prometheus 采集 backend / notify / gateway 三服务（scrape 5s）+ Grafana 看板 `aolo-microservices`（12 面板：三服务 HTTP QPS/P95/状态码、网关按路由转发与耗时 P95/P99、WS 在线/推送帧/离线推送/握手拒绝、通知 HTTP、JVM/Hikari）；后续可补：Prometheus 告警规则（handshake rejected 激增、push offline 比例过高、网关 5xx/超时）与通知渠道。
5. **部署形态**：多实例 notify + 网关置于 Nginx 之后（upstream 多实例）；容器编排化（健康检查/滚动更新）。

## 10. 方案 C：单体多实例化（水平扩展）验证（2026-12-16 下午）

> 目标：验证方案 B 后「单体无状态、可水平扩展」的承诺——网关支持多上游负载均衡，单体补齐多实例运行所需的并发幂等/防重，并用双实例（本机 + Docker 真栈）实测。

### 10.1 代码与配置改动

- **网关多上游（`aolo-gateway`）**：
  - `GatewayProperties.backendUri / notifyUri` 改为 `List<String>`，沿用 `AOLO_GATEWAY_BACKEND_URI / AOLO_GATEWAY_NOTIFY_URI`（逗号分隔多值，如 `http://backend:8082,http://backend2:8082`）；默认单实例不变。
  - 新增 `proxy/UpstreamPool`：解析逗号分隔列表、按请求轮询（`AtomicInteger` 取模）；`GatewayProxyController` 每请求从轮询下标开始，**仅连接失败/连接超时（请求未发出）时切换下一上游**；读超时与上游业务响应不重放（避免非幂等重复执行）；`X-Forwarded-*` 改为去重后统一附加。
  - 指标：`aolo_gateway_requests_total{route, upstream, status}` 增加 `upstream`（上游 `host:port`）维度；新增 `aolo_gateway_failover_total{route}`（切换次数）。
  - Grafana 看板 `aolo-microservices` 面板 4/5 改为按 `route + upstream` 展示。
- **定时任务防重（多实例）**：订单超时关单、自动确认收货、售后超时/SLA 催办此前已用 Redis `SET NX` + Lua 校验解锁（TTL 55s）；本次为 `FileCleanupTask` 补同款分布式锁（`aolo:task:file-cleanup`，TTL 10min），4 个 `@Scheduled` 任务在多实例下均同一时刻只跑一个实例。
- **跨实例一致性**：
  - `AfterSaleSlaConfigService` 去掉“实例本地缓存为权威”的旧实现：`thresholds()` 每次从 DB 读取（`AfterSaleService` 列表/详情每请求只读一次并复用；`AfterSaleTimeoutTask.scanSla` 每轮一次），DB 异常回退最近成功值/默认值 → 任一实例 `PUT /api/platform/after-sales/sla-config` 后其余实例立即生效。
  - `PlatformAdminInitializer` 并发首次启动时忽略唯一键冲突，避免多实例同时初始化超级管理员导致启动失败。
- **部署（`docker-compose.yml`）**：
  - `gateway.environment` 显式注入 `AOLO_GATEWAY_BACKEND_URI` / `AOLO_GATEWAY_NOTIFY_URI`（默认 `http://backend:8082` / `http://notify:8083`）。
  - 新增可选服务 `backend2`（`profiles: ["scale"]`，复用 `aolo-backend:latest` 镜像、同一 `backend-env` 环境、同一 `./uploads` 宿主卷、不映射宿主端口）；启用方式：
    ```powershell
    $env:AOLO_GATEWAY_BACKEND_URI='http://backend:8082,http://backend2:8082'
    docker compose --profile scale up -d backend2 gateway
    ```
  - 注意：重建/替换 `gateway` 容器后其容器 IP 会变化，三端 Nginx 在启动时解析并缓存 `gateway` 地址，若页面 502 需 `docker compose restart web merchant platform` 刷新（或后续改为 Nginx `resolver` 动态解析）。
  - 共享存储：本地文件上传/`/uploads` 依赖共享卷（当前 compose 两个 backend 均挂载宿主 `./uploads`）；生产多实例应使用共享存储或 OSS（`AOLO_FILE_STORAGE_TYPE=oss` 已支持）。
- **不变**：Sa-Token 会话（Redis 共享）、限流（Redis 计数）、公开目录缓存（Redis）、WebSocket（notify 多实例 + Redis Pub/Sub）均天然支持多实例。

### 10.2 本机跨进程验证（gateway 18080 → backend 18082 + 18084 / notify 18083；本机 MySQL/Redis）

- 备份 `.tmp/backup-local-pre-scale.sql`，测后还原（notification=10 / platform_user=1 / withdrawal=2 / order_main=360）。
- 经网关 `AOLO_BASE_URL=http://127.0.0.1:18080`：`run.mjs` **38/38**、`funds.mjs` **14/14**、`sla-ws.mjs` **10/10**（REST 轮询两台后端、WS 直连 18083；SLA 配置 PUT 后跨实例列表/详情即时生效）。
- 轮询分布（gateway `/actuator/prometheus`）：`route=backend` 200 计数 `18082=59 / 18084=62`（另 401/403 共 6 次分布两实例），`route=notify` 均命中 18083；`aolo_gateway_failover_total=0`。
- 故障切换：停掉 18084 后经网关连发 12 次 `/api/public/health` **12/12 成功**，`aolo_gateway_failover_total{route="backend"}=6`（一半请求起始落到已停实例→自动切到 18082）。
- 定时任务锁：两台后端同一分钟均输出「已被其他实例执行，跳过本轮」（debug 日志各 4 行；外部占锁/同秒竞争均验证）→ 锁生效；`FileCleanupTask` 锁逻辑与三者同款并通过编译。

### 10.3 Docker 真栈双实例验收（backend + backend2 + gateway，经 5173 Nginx）

- 先备份 Docker 库 `.tmp/backup-docker-pre-scale.sql`；重建 backend / gateway 镜像；`AOLO_GATEWAY_BACKEND_URI=http://backend:8082,http://backend2:8082` + `--profile scale up -d backend2 gateway`，`aolo-backend-1`、`aolo-backend2-1`、`aolo-gateway-1` 均 healthy（gateway 容器环境变量确认双上游）。
- 经 5173 Nginx → gateway 验收：`run.mjs` **38/38**、`funds.mjs` **14/14**、`sla-ws.mjs` **10/10**、`security.mjs` **9/9**；真栈 UI 烟测 `.tmp/pw/t1216-realtstack-smoke.mjs` **5/5**（平台 WS 推送角标 10→11 **112ms**、商家/买家页面正常、三端 console 0）。
- 负载分布（Prometheus 5m increase）：`backend@backend:8082≈81.8` / `backend@backend2:8082≈82.1` / `notify@notify:8083≈13.6`，双后端基本 1:1；Grafana 看板面板 4/5 已按 upstream 展示。
- 故障切换：`docker stop aolo-backend2-1` 后经 5173 连发 12 次 `/api/public/health` **12/12 成功**，`aolo_gateway_failover_total{route="backend"}=6`。
- 收尾：Docker 库已还原（notification 43 / platform_user 1 / withdrawal 2 / bill 62 / after_sale 74 / order_main 361）；移除 `backend2` 容器，`gateway` 恢复默认单上游 `http://backend:8082` 并重启三端前端刷新 DNS，全栈 6 容器 healthy、5173 `/api/public/health` 200；observability profile（Prometheus/Grafana）保持运行。

### 10.4 后续可选项

- 网关故障切换增强：上游健康探测/摘除（被动熔断）、对幂等 GET 的 5xx 重试、加权轮询；
- 定时任务锁续租（长任务超过 TTL 时防止并发）+ 任务执行指标（`aolo_task_runs_total{task,result}`）与告警；
- 多实例压测对比（单实例 vs 双实例吞吐）与真栈 `backend2` 常驻组合的 compose override 文件；
- Nginx 使用 Docker 内置 DNS `resolver 127.0.0.11` + 变量形式 `proxy_pass` 动态解析网关容器 IP，避免重建后需重启前端。

## 11. Phase 3.1 边界收口（端口化 + 模块边界检查 + X-Trace-Id 统一，2026-12-16 下午，T-1216-11）

> 目标：按 `docs/phase3-domain-split-design.md` §4 的 3.1 做单体内防腐蚀——只重构不改行为：trade/product 跨域访问改端口调用、禁止跨模块 mapper/entity 直引、网关与各服务统一 traceId。

### 11.1 改动

- **端口与适配（新增模块 `aolo-backend/aolo-integration`，包 `com.aolo.integration`）**：
  - `aolo-trade` 新增 `com.aolo.trade.port`：`InventoryPort`（库存 lock/release/confirm/restore 原子接口）、`MerchantAccessPort`（商家可用校验/商家名称）、`MemberAddressPort`（地址列表/下单地址解析）、`StoreQueryPort`（店铺单个/批量）、`ProductCatalogPort`（商品/SKU 查询/隐藏分类）、`MemberQueryPort`（买家昵称）+ 端口 DTO（`StoreInfo/MerchantUserInfo/AddressInfo/MemberInfo/ProductInfo/SkuInfo`）+ `MerchantPermissions` 常量。
  - `aolo-product` 新增 `com.aolo.product.port`：`StoreQueryPort`（店铺详情/商家首店/营业中且商家审核通过列表与搜索）、`MerchantAccessPort`（商家账号校验/商家信息）、`PlatformAuthorityPort`（审核历史写入）+ 端口 DTO（`StoreInfo` 字段与旧 `StoreVO` 契约一致，`/api/public/stores` 响应不变）+ `MerchantPermissions` 常量。
  - 适配器：`integration.trade.*` 6 个（委托 account/product 的 Service/Mapper）、`integration.product.*` 3 个（委托 account）；`aolo-admin` 依赖 `aolo-integration`，由 `@SpringBootApplication` 扫描 `com.aolo` 自动生效；后续拆服务时把适配器替换为内部 HTTP 客户端即可。
- **依赖收口**：`aolo-trade/pom.xml` 移除 `aolo-account`、`aolo-product` 依赖，`aolo-product/pom.xml` 移除 `aolo-account` 依赖（两者显式声明实际使用的 `sa-token-spring-boot3-starter`）；`aolo-backend/pom.xml` 新增模块与 dependencyManagement，`aolo-admin/pom.xml` 增加 `aolo-integration`。trade 17 个文件 / product 9 个文件的跨模块引用全部迁到端口，trade/product 跨模块 import 归零（编译器强制）。
- **边界检查**：新增 `scripts/check-module-boundaries.mjs`（Node 22 零依赖）：模块 import 白名单 + 禁止跨模块 `*.mapper.*` / `*.entity.*`（豁免 `aolo-admin` BFF、`aolo-integration` 适配器、`aolo-auth→aolo-account` 同域合并）；违规列出文件行并 exit 1；已接入 `.github/workflows/ci.yml` backend job（Node 22，`mvn package` 前）。
- **TraceId 统一**：网关 `GatewayProxyController` 入站校验/沿用合法 `X-Trace-Id`（`[A-Za-z0-9_-]{8,64}`），缺失/非法生成 32 位 UUID，写入 MDC 与响应头（含错误响应）并转发下游；`notify` 新增 `TraceIdFilter`（与 common 语义一致，本地实现不依赖 common）；gateway/notify 日志格式增加 `[%X{traceId:-}]`（与后端一致）。

### 11.2 验证记录（2026-12-16 下午）

- 本机（gateway 18080 → backend 18082 / notify 18083，本机 MySQL/Redis；备份 `.tmp/backup-local-pre-p31.sql` 已还原）：`run.mjs` **38/38**（含 observability traceId 用例；`--write` **46/46**）、`funds.mjs` **14/14**、`sla-ws.mjs` **10/10**、`security.mjs` **9/9**、`OrderConcurrencyTest` **4/4**；traceId：无头生成 32 位 / 合法透传 / 非法重置 / notify 直连透传均通过，gateway→backend/notify 日志同一 traceId。
- Docker 真栈（重建 backend/notify/gateway 镜像，重启 web/merchant/platform 刷新 Nginx DNS；经 5173 Nginx → gateway；备份 `.tmp/backup-docker-pre-p31.sql` 已还原 43/1/2/62/74/361）：`run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**、UI 烟测 `.tmp/pw/t1216-realtstack-smoke.mjs` **5/5**；`X-Trace-Id` 响应头与后端/通知日志实测通过；Prometheus 三 job up、`aolo_gateway_requests_total` 有数据、Grafana 健康；observability 保持运行。
- 边界检查：`node scripts/check-module-boundaries.mjs` 通过（9 模块 0 违规；临时注入 trade→account entity import 可拦截 exit 1）。

## 12. Phase 3.2 通知域完全归属 notify（独立 schema + Outbox + Redis Stream，2026-12-17，T-1216-12）

> 目标：把 `notification` 表迁出共享业务库，归 notify 独立 schema `aolo_notify`；trade 不再直写通知表，改为与业务同事务写 `notify_outbox`，由投递器中继到 Redis Stream，notify 消费组幂等落库并推送 WS。对外 REST/WS 契约与前端零改动。

### 12.1 改动

- **数据层**：`db/v4_notify_domain.sql`（幂等）：`CREATE DATABASE aolo_notify` + `aolo_notify.notification`（同结构含 `uk_dedupe`）；`INSERT IGNORE` 迁移存量 `notification`（保留 `aolo.notification` 只读窗口）；业务库新增 `notify_outbox`（`event_id` 唯一、`dedupe_key` 唯一、`payload`、`status` NEW/SENT/FAILED、`retry_count`、`next_retry_at`、`last_error`、时间戳；索引 `status,next_retry_at,id`），并将存量通知 `dedupe_key` 预登记为 `MIGRATED/SENT` 行避免迁移后重复补发。接入 `docker/mysql-init/01-schema.sh`、CI api job、`scripts/sync-local-db.ps1`；`docker-compose.yml` notify 注入 `NOTIFY_MYSQL_DATABASE` 默认 `aolo_notify`；`docker/env.example` 更新。
- **trade 生产端（Outbox）**：`NotificationService` 保持三端 `notifyMember/notifyMerchant/notifyPlatform` API 与 `dedupe_key` 规则，改为序列化 `NotificationRequestedPayload` 写入 `notify_outbox`（与业务同事务；Outbox `dedupe_key` 唯一键仍做生产者去重）；新增 `NotifyOutboxRelay`：事务 `afterCommit` 异步立即投递 + 500ms 定时兜底（`@Scheduled`），Redis 锁 `aolo:task:notify-outbox-relay` 防多实例并发，`XADD aolo:notify:requested` 成功标 SENT，失败指数退避（1/2/4…60s，最多 10 次后 FAILED 留待人工重放）；删除旧 `Notification` 实体/Mapper、`NotificationCreatedEvent`、`NotificationPushPublisher`。
- **notify 消费端（独立数据源 + 幂等消费）**：`NotifyDataSourceConfig` 定义双数据源——默认 `spring.datasource` 仍连业务库供 `MerchantAccessGuard`/`PlatformPermissionChecker`/WS 握手只读校验（Phase 3.3 改内部 API），`aolo.notify.datasource` 独立连接 `aolo_notify`；`NotificationQueryService` 改用 `notifyJdbcTemplate`。新增 `NotificationEventConsumer`：`@EnableScheduling` + 200ms 轮询 consumer group `aolo-notify`，`XGROUP CREATE ... MKSTREAM` 建组、`NOGROUP`/Redis 重置自动重建；`INSERT IGNORE INTO notification` 按 `dedupe_key` 幂等，仅插入成功才查未读数并发布 `aolo:notify:push`（重复事件跳过不重推）；DB 异常不 ACK 留 pending，>30s 空闲 pending 每 5s `XCLAIM` 回收到当前实例重试。
- **指标**：trade `aolo_notify_outbox_pending`（gauge，NEW 数）/ `aolo_notify_outbox_published_total` / `aolo_notify_outbox_failed_total`；notify `aolo_notify_stream_consumed_total{result=inserted|duplicate|invalid|error}` / `aolo_notify_stream_push_total{result}` / `aolo_notify_stream_claimed_total`；Prometheus 三 job 自动采集。
- **测试与契约**：`tests/api/funds.mjs` 通知断言改为短轮询等待最终一致收敛（≤4s，其余断言不变）；REST/WS JSON 字段不变；通知落库由同步变为最终一致（本地实测 Outbox→Stream→落库约 100~200ms，前端 WS 推送 + 60s 轮询兜底不变）。

### 12.2 验证记录（2026-12-17）

- **本机**（gateway 18080 → backend 18082 / notify 18083；备份 `.tmp/backup-local-pre-p32-aolo.sql` / `.tmp/backup-local-pre-p32-notify.sql`，测后还原并重新应用 v4 得到 10/10/10 迁移基线）：`run.mjs` **38/38**、`funds.mjs` **14/14**、`sla-ws.mjs` **10/10**、`security.mjs` **9/9**；旧表 `aolo.notification` 恒为 10 行未增长，新表 `aolo_notify.notification` 增量落库，Outbox 全部 SENT；专项：停 notify 后通过 API 发起提现申请 → Outbox 行 SENT + Stream 新增 1 条（落库保持 24 未变），重启 notify 后自动追赶落库（24→25）并绑定正确 `biz_no`；手工 `XADD` 注入同 `dedupe_key` 重复事件 → 通知行数不变、`consumed{result="duplicate"}` 5→6、pending=0；Redis `FLUSHDB` 后消费组 `NOGROUP` 自愈重建并正常消费。
- **Docker 真栈**（重建 backend/notify 镜像，`docker compose --profile observability up -d` 全栈 healthy；经 5173 Nginx；备份 `.tmp/backup-docker-pre-p32-aolo.sql` / `.tmp/backup-docker-pre-p32-notify.sql`，测后还原为 43/43/43 迁移基线）：`run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**（提现申请→平台 WS 未读 9→10、驳回→商家 14→15）、`security` **9/9**、UI 烟测 `.tmp/pw/t1216-realtstack-smoke.mjs` **5/5**（平台 WS 推送 110ms、三端 console 0）；通知表：旧表恒 43 行，新表 43→62，Outbox 62/62 SENT（无 NEW/FAILED），Stream `entries-read=19 / pending=0 / lag=0`；专项：`docker stop aolo-notify-1` 后用 merchant02 发起提现申请 → Outbox SENT（62→63 中的 1 条）+ Stream 19→20，通知表保持 62；`docker start` 后自动追赶落库 62→63 且 pending=0/lag=0；Docker 注入重复事件（同 dedupeKey）→ 通知数不变 63、`duplicate` 0→1、pending=0；Prometheus 三 job up、`aolo_notify_outbox_published_total` 与 `aolo_notify_stream_consumed_total` 有数据、Grafana 健康；observability 保持运行。

## 13. Phase 3.3 账户域独立（account-service + 内部 API + 网关账户路由，2026-12-17，T-1216-13）

> 目标：把 `aolo-account` + `aolo-auth`（三端登录/RBAC/商家店铺/平台账号与审计）合并为独立部署的 `aolo-account-service`（8084）；网关按路径前缀把账户域 REST 路由到 account-service，其余服务与 notify 一律经 `/internal/account/**` 内部 API 访问账户域；对外 REST/WS 路径与响应不变、前端零改动。

### 13.1 改动

- **独立服务**：新增模块 `aolo-account-service`（`AccountServiceApplication` 扫描 account/auth/common，`@MapperScan("com.aolo.account")`；`application.yml` / `application-docker.yml` / `application-dev.yml.example`），端口 `8084`，指标 `application=aolo-account-service`；新增 `docker/account.Dockerfile` 与 compose `account` 服务（健康检查 `/api/public/health`）；`aolo-admin`、`aolo-integration` 移除 `aolo-account`/`aolo-auth` 依赖；`scripts/check-module-boundaries.mjs` 白名单收紧（`aolo-account-service` 唯一可打包账户域，admin/integration 禁止再 import account/auth）。
- **网关**：`GatewayRouter` 新增 `ACCOUNT` 路由与 `GatewayProperties.accountUri`（`AOLO_GATEWAY_ACCOUNT_URI`，dev `127.0.0.1:8084` / docker `account:8084`），`GatewayProxyController` 增加 account 上游池与按路由指标；路由覆盖三端 `/auth/**`、`/profile`、`/password`、买家 `/addresses/**`、商家 `/roles`、`/store`、`/sub-accounts/**`、`/penalties`、平台 `/rbac/**`、`/accounts/**`、`/merchant-accounts/**`、`/merchants/**`、`/penalties/**`、`/audit-logs`、`/audit-history`、公开 `/api/public/merchant/apply`；`/internal/**` 不暴露。
- **内部 API**：`aolo-account` 新增 `com.aolo.account.internal`（`/internal/account/**`）：商家账号可用校验、商家主体/审核状态/名称/批量名称、店铺（单个/批量/按商家/营业中且审核通过/搜索）、买家展示批量、地址列表/解析、平台与商家权限与角色、审核历史写入、平台写操作审计落库（按 `userId` 回填 `username/role_key`）。业务码与文案逐一对齐拆分前口径。
- **集成适配器**：`aolo-integration` 新增 `AccountInternalClient`（JDK `HttpClient`、`R.code` → `BizException` 映射、`X-Trace-Id` 透传、`aolo.account-service.base-url`/`AOLO_ACCOUNT_SERVICE_BASE_URL`）；trade 4 个 + product 3 个账户域端口适配器改为内部 API；访问状态/权限/角色不缓存，商家名称/买家昵称/店铺展示查询使用 Redis 5s 短缓存（`aolo:cache:v1:account-client:*`，`CatalogCacheService.evictStoreChanged/evictMerchantChanged` 同时按前缀失效）。
- **核心单体安全层**：`aolo-admin` 新增 `com.aolo.admin.security`（三套 `StpLogic` 共享 Redis 会话 + 登录拦截、`StpInterface` 与 `ApiPermissionService` 同规则经内部 API 查权限、`SaTokenExceptionHandler`、平台审计拦截器经内部 API 落库）；看板/导出的 `MerchantAccessService` 改用 trade `MerchantAccessPort`，平台看板/导出的商家与申请计数改为 `DashboardMapper` 只读 SQL（BFF 只读聚合）。
- **notify**：`MerchantAccessGuard`/`PlatformPermissionChecker`/WS 握手 `activeMerchantId` 改调账户内部 API；移除业务库数据源，仅保留 `aolo_notify` 单数据源；compose 注入 `AOLO_ACCOUNT_SERVICE_BASE_URL`。
- **工程化**：compose 新增 `account` 服务与 depends_on；CI 增加启动 account-service 步骤与各服务环境变量；Prometheus 新增 `aolo-account` job（4 job）；Grafana 微服务看板 application 过滤加入 `aolo-account-service`；`docker/env.example` 增加 `ACCOUNT_PORT=8084`；`scripts/start-local.ps1` 纳入 8084；`OrderConcurrencyTest` 夹具改用 `JdbcTemplate` 并依赖本地 account-service。
- **数据所有权**：账户表本阶段仍留 `aolo` 库（种子/BFF 只读聚合依赖），由「仅 account-service 打包账户域代码 + 其余服务经内部 API + notify 不再连接业务库」强制逻辑所有权；独立 schema/物理分库留待后续迁移阶段。

### 13.2 验证记录（2026-12-17）

- **本机**（account 18084 / backend 18082 / notify 18083 / gateway 18080；备份 `.tmp/backup-local-pre-p33-aolo.sql` / `-notify.sql` 已还原）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项账户路由/内部 API **22/22**（三端 profile/店铺/角色/子账号/RBAC/审计/地址/入驻申请→审核→登录、`/internal/**` 网关 404 直连 200、traceId 响应头 + account 日志 `[p33trace-member-0001]`、`aolo:cache:v1:account-client:stores:search:*` 缓存键、网关 `route="account"` 指标）；商家禁用/未审核/子账号禁用拦截 **10/10**（DISABLED/PENDING 商家主体与 DISABLED 子账号：后端商品/订单接口与 notify 通知接口均业务码 403 对应文案、WS 握手 4401，恢复后 200）；`OrderConcurrencyTest` **4/4**；`platform_audit_log` 同时包含账户域接口（`POST /api/platform/merchants/{id}/approve` 等）与后端经内部 API 落库（`PUT /api/platform/after-sales/sla-config` 等）且 `username=admin/role_key=SUPER_ADMIN`。
- **Docker 真栈**（重建 account/backend/notify/gateway 镜像，observability 全栈 healthy，重启前端/Prometheus 刷新 DNS；备份 `.tmp/backup-docker-pre-p33-aolo.sql` / `-notify.sql` 还原至 36/9/1/43/43/361 基线，Redis FLUSHALL+SAVE）：经 5173 Nginx `run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**（WS 未读 9→10 / 14→15）、`security` **9/9**、UI 烟测 **5/5**（WS 推送 227ms、三端 console 0）；专项 **13/13**（5173/网关内部 API 不外露、traceId 透传到 account 容器日志 `[p33docker-trace-warn-0001]`、商家主体/子账号禁用经网关后端、通知与 Nginx WS 均 403/4401 并恢复 200、公开店铺搜索经内部 API）；Prometheus 4 job（account/backend/notify/gateway）全 up，`aolo_gateway_requests_total{route="account",upstream="account:8084"}` 有数据，Grafana 健康；observability 保持运行。

## 14. Phase 3.4 商品域独立（product-service + 库存边界 + 商品域内部 API，2026-12-17，T-1216-14）

> 目标：把 `aolo-product`（类目/SPU/SKU/图片/公开目录/店铺/首页/商家商品/平台审核与分类/文件上传与清理）迁为独立部署的 `aolo-product-service`（8085）；库存原子接口（预占/释放/确认/回补）落地商品域内部 API，交易域经 `InventoryPort`/`ProductCatalogPort` → `ProductInternalClient` 调用；对外 REST/WS 路径与响应不变、前端零改动。

### 14.1 改动

- **独立服务与共享客户端**：新增 `aolo-product-service`（8085：`ProductServiceApplication` 扫描 product/productservice/common/client，`@EnableScheduling` 承载 `FileCleanupTask`，内置与核心单体同口径的 Sa-Token/RBAC/平台审计安全层与商品域账户端口适配器）；新增 `docker/product.Dockerfile` 与 compose `product` 服务（`./uploads:/app/uploads` 共享卷、注入文件/OSS 与 `AOLO_ACCOUNT_SERVICE_BASE_URL`）；新增 `aolo-clients`（`com.aolo.client.account.*` 从 integration 迁出 + `com.aolo.client.product.ProductInternalClient`）；`MemberFileController` 从 admin 迁入 `aolo-product`，`/uploads/**` 静态访问归 product-service。
- **商品内部 API / 库存边界**：`com.aolo.product.internal`（`/internal/product/**`）：库存 `POST /inventory/{lock|release|confirm|restore}`（复用 `ProductSkuMapper` 原子 SQL，返回影响行数）、商品/规格单查与批量、隐藏分类；`TradeInventoryAdapter`/`TradeProductCatalogAdapter` 改为 HTTP 客户端；商品/规格/隐藏分类只读走 Redis 5s 短缓存（`aolo:cache:v1:product-client:*`，`CatalogCacheService` 按前缀失效），库存原子操作不缓存。
- **网关**：`GatewayRouter`/`GatewayProxyController` 新增 `PRODUCT` 路由与上游池（`AOLO_GATEWAY_PRODUCT_URI`，`route="product"`）：`/api/public/{home,products,categories,stores}/**`、`/api/merchant/{products,files}/**`（例外 `/api/merchant/products/export` 仍归 backend 导出）、`/api/member/files/**`、`/api/platform/{product-audits,categories}/**`、`/uploads/**` → product-service；`/demo/**` 仍由 backend 提供；`/internal/**` 不暴露。
- **核心单体收敛**：`aolo-admin` 移除 `aolo-product` 依赖，看板/导出的商家访问改 trade `MerchantAccessPort`，商品计数/商品导出/分类读取改为 `DashboardMapper`/`ExportMapper` 只读 SQL（BFF 只读聚合）；后台移除 `app.file` 配置与上传卷/OSS 环境；`OrderConcurrencyTest` 夹具改 `JdbcTemplate` 写账户/商品表并依赖本地 account-service（8084）+ product-service（8085）。
- **工程化**：compose/CI/`env.example`/Prometheus（新增 `aolo-product`，共 5 job）/Grafana 过滤/`start-local.ps1`/`scripts/check-module-boundaries.mjs`（`aolo-product-service` 唯一打包 product，admin/integration 禁 import product/account/auth，clients 仅允许 common）同步更新；商品表暂留 `aolo` 库（独占读写 + BFF 只读聚合），独立 schema/物理分库与订单店铺名快照列留待后续数据迁移阶段。

### 14.2 验证记录（2026-12-17）

- **本机**（account 18084 / product 18085 / backend 18082 / notify 18083 / gateway 18080；备份 `.tmp/backup-local-pre-p34-*.sql` 已还原 36/1290/2691/167/360/10）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项 **32/32**（商品/分类公开/商家/平台路由、BFF 看板与商品导出只读 SQL、`/internal/product/**` 网关 404 直连 200、库存 lock/release 原子生效并回落、未登录 401/员工 403/经理 404、traceId 命中 product 日志 `[p34trace-product-0001]`、商家 DISABLED 403 拦截与恢复、真实图片与会员头像上传及 `/uploads/**` 访问、平台分类启停与无权限角色 403、分类写审计经内部 API 落库、网关 `route="product"` 指标）；`OrderConcurrencyTest` **4/4**；秒杀 54 并发（9 买家×6 请求、库存 5、限购 1）**成功 5=库存、零超卖**、49 个 409（限购 25+售罄 24，RPS 47.04/P95 1130.84ms）；压测 0 错误（public 313.88 RPS/P95 74.47ms、dashboard 56.38/P95 453.58ms、checkout 预热后 avg 121.57ms/P95 156.63ms）。
- **Docker 真栈**（重建 product/backend/gateway 镜像，observability 全栈 healthy，重启前端/Prometheus；备份 `.tmp/backup-docker-pre-p34-*.sql` 还原至 36/1290/2691/167/361/43 基线，Redis FLUSHALL+SAVE）：经 5173 Nginx `run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**（WS 未读 9→10 / 14→15）、`security` **9/9**、UI 烟测 **5/5**（WS 推送 212ms、三端 console 0）；专项 **32/32**（内部 API 不外露、traceId 在 product 容器日志命中、库存原子接口、商家禁用拦截、真实上传与 `/uploads/**`、分类启停与 403、审计落库）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409（RPS 163.25/P95 310.14ms）；压测 0 错误（public 369.32 RPS/P95 58.14ms、dashboard 122.26 RPS/P95 137.54ms、checkout 预热后 8.44 RPS/avg 105.39ms/P95 122.56ms）；`aolo:cache:v1:product-client:*` 缓存键命中；Prometheus 5 job（account/product/backend/notify/gateway）全 up，`aolo_gateway_requests_total{route="product",upstream="product:8085"}` 有数据，Grafana 健康；observability 保持运行。

## 15. Phase 3.5 交易/资金域独立（trade-service + admin-bff 收敛，2026-12-17，T-1216-15）

> 目标：把 `aolo-trade`（购物车/订单/支付/售后/资金/营销/评价收藏 + 通知 Outbox/定时任务）迁为独立部署的 `aolo-trade-service`（8086）；`aolo-admin` 收敛为只负责看板/导出只读聚合与账户域代理的 BFF 聚合层；对外 REST/WS 路径与响应不变、前端零改动。

### 15.1 改动

- **独立服务**：新增 `aolo-trade-service`（8086：`TradeServiceApplication` 扫描 tradeservice/trade/integration/client/common，`@MapperScan("com.aolo.trade")`，`@EnableScheduling` 承载 `OrderTimeoutTask`/`AutoConfirmReceiptTask`/`AfterSaleTimeoutTask` 与 `NotifyOutboxRelay`；内置 `com.aolo.tradeservice.security` 三套 StpLogic/RBAC/平台审计安全层，权限与审计经 `AccountInternalClient` 调账户内部 API）；新增 `docker/trade.Dockerfile` 与 compose `trade` 服务（`TRADE_PORT=8086`，健康检查 `/api/public/health`，注入账户/商品服务地址与支付宝环境变量）；`aolo-trade-service` 成为唯一允许打包 `aolo-trade` + `aolo-integration` 的模块。
- **admin 收敛为 BFF**：`aolo-admin` 移除 `aolo-trade`/`aolo-integration` 依赖（补充 `mysql-connector-j` 与 `sa-token-spring-boot3-starter`），移除 `@EnableScheduling` 与交易控制器/定时任务；`DashboardService`/`MerchantExportService`/`PlatformExportService`/`SettlementExportService` 的交易数据（订单/售后/佣金/结算单明细/趋势）改为 `DashboardMapper`/`ExportMapper` 只读 SQL 聚合（新增导出摘要行 DTO 与计数 SQL），商家身份校验改调 `AccountInternalClient.requireActiveMerchantUser`；`OrderConcurrencyTest` 迁入 `aolo-trade-service/src/test/java/com/aolo/tradeservice/`。
- **网关**：`GatewayRouter`/`GatewayProxyController` 新增 `TRADE` 路由与上游池（`AOLO_GATEWAY_TRADE_URI`，dev `127.0.0.1:8086` / docker `trade:8086`，`route="trade"`）：`/api/member/{cart,checkout,orders,payments,after-sales,reviews,favorites,coupons,seckill}/**`、`/api/merchant/{orders,after-sales,reviews,finance,settlements,withdrawals,commissions}/**`、`/api/platform/{orders,after-sales,coupons,banners,seckill,commission-rule,commission-records,settlements,withdrawals,finance}/**`、`/api/public/{banners,seckill,payments}/**`、`/api/public/products/{id}/reviews`（优先于商品域）→ trade-service；BFF 导出例外 `/api/merchant/{products,orders,after-sales,settlements}/export` 与 `/api/{platform,merchant}/dashboard/**`、`/api/public/health`、`/demo/**` 仍归 backend；`/internal/**` 不暴露。
- **工程化与数据所有权**：compose/CI/`env.example`（`TRADE_PORT=8086` / `AOLO_GATEWAY_TRADE_URI`）/Prometheus（新增 `aolo-trade`，共 6 job）/Grafana 过滤/`start-local.ps1`/`scripts/check-module-boundaries.mjs`（`aolo-trade-service` 唯一打包 trade+integration；`aolo-admin` 白名单收紧为 `common+client+admin` 并移除 `mapper/entity` 例外）同步更新；交易域 28 表 + `notify_outbox` 暂留 `aolo` 库（trade-service 独占读写 + BFF 只读聚合，无 `/internal/trade/**` 接口），独立 schema/物理分库与订单/售后店铺名快照列留待后续数据迁移阶段。

### 15.2 验证记录（2026-12-17）

- **本机**（account 18084 / product 18085 / trade 18086 / backend 18082 / notify 18083 / gateway 18080；备份 `.tmp/backup-local-pre-p35-*.sql` 已还原 36/1290/2691/167/360/10）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项 **28/28**（26 条三端交易/资金/营销路由 + 公开营销/商品评价例外路由、`/internal/**` 网关 404 且无 `/internal/trade/**`、未登录 401/员工售后与提现 403/员工发货权限通过、无权限平台账号交易与看板均 403、商家 DISABLED 403 拦截与恢复、traceId 响应头 + trade 日志 `[p35trace-trade-0001]`、trade 指标 `application=aolo-trade-service` + OutboxRelay `published=28`/NEW=0/FAILED=0、BFF 看板订单/售后/销售额/佣金/待处理售后逐项对账一致、6 个导出 xlsx 200、网关 `route="trade",upstream="127.0.0.1:18086"` 与 `route="backend"`、admin jar 不含 trade/integration/product/account 而 trade-service jar 唯一含 trade+integration+clients）；`OrderConcurrencyTest` **4/4**（trade-service 模块内，跨服务调 account/product 内部 API）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409（限购 25+售罄 24，RPS 105.58/P95 498.69ms）；压测 0 错误（public 285.82 RPS/P95 85.66ms、dashboard 72.65/P95 459.06ms、checkout 预热后 avg 101.68ms/P95 120.59ms）。
- **Docker 真栈**（重建 trade/backend/gateway 镜像，observability 全栈 healthy，重启前端/Prometheus/Grafana 刷新 DNS；备份 `.tmp/backup-docker-pre-p35-*.sql` 还原至 36/1290/2691/167/361/43 基线，Redis FLUSHALL+SAVE）：经 5173 Nginx `run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**、UI 烟测 **5/5**（WS 推送 214ms、三端 console 0）；专项 **31/31**（26 条交易/资金/营销路由经 5173、公开营销与商品评价例外路由、内部 API 不外露、401/403 口径、平台交易写操作审计落库 27 行、商家 DISABLED 拦截与恢复、traceId 命中 trade 容器日志 `[p35trace-trade-docker-0001]`、Outbox 指标 published=19/NEW=0/FAILED=0、通知落库 62 行、BFF 看板与导出 6/6 对账一致、网关 `route="trade",upstream="trade:8086"`、Prometheus 6 job 全 up 与 Outbox 指标查询、Grafana 健康）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409（RPS 193.28/P95 269.57ms）；压测 0 错误（public 414.37 RPS/P95 58.26ms、dashboard 145.92 RPS/P95 105.10ms、checkout 预热后 8.99 RPS/avg 98.30ms/P95 109.67ms）；observability 保持运行。

## 16. Phase 3.6 数据层收口（三域独立 schema + BFF 只读视图层 + 店铺名称快照，2026-12-17，T-1216-16）

> 目标：把 Phase 3.3/3.4/3.5 仍留在 `aolo` 库的账户/商品/交易三域数据落到独立逻辑 schema（`aolo_account`/`aolo_product`/`aolo_trade`），各服务数据源只指向自有 schema；admin-bff 经 `aolo_bff` 只读视图层聚合看板/导出；订单/售后落店铺名称快照列；遗留 `aolo` 旧表保留只读窗口；对外 REST/WS 契约与三端前端零改动。

### 16.1 改动

- **数据迁移**：新增 `db/v5_domain_schemas.sql`（幂等）：建 `aolo_account`(13 表)/`aolo_product`(4 表)/`aolo_trade`(28 表，含 `notify_outbox`)/`aolo_bff`(12 视图)，`CREATE TABLE IF NOT EXISTS ... LIKE` + `INSERT IGNORE` 从 `aolo` 全量迁移（`order_sub`/`after_sale` 显式列清单）；`aolo_trade.order_sub`/`after_sale` 幂等加 `store_name` 列并回填（显式 `update_time = update_time` 保持历史时间语义）；`aolo_bff` 12 个只读视图（merchant/merchant_apply/product/product_sku/category/order_main/order_sub/order_item/after_sale/commission_record/settlement_bill/settlement_item）。接入 `docker/mysql-init/05-domain-schemas.sh`、`.github/workflows/ci.yml`、`scripts/sync-local-db.ps1`（补 `v3_sla_config.sql`、重建 5 schema、种子后执行 v5、从分域 schema 校验）。
- **数据源切分**：compose 各服务 `MYSQL_DATABASE` 默认切换为 `aolo_account`/`aolo_product`/`aolo_trade`/`aolo_bff`（`ACCOUNT_MYSQL_DATABASE`/`PRODUCT_MYSQL_DATABASE`/`TRADE_MYSQL_DATABASE`/`BFF_MYSQL_DATABASE` 可覆盖），各服务 `application-docker.yml` 默认值、`application-dev.yml.example`、本地 dev 配置同步；notify 仍为 `aolo_notify`；`docker/env.example` 增加覆盖变量注释。
- **隐藏跨域读**：新增 `com.aolo.trade.port.PlatformUserQueryPort` + `aolo-integration` 的 `TradePlatformUserAdapter` + `AccountInternalClient.activePlatformUserIds()` + 账户内部 API `GET /internal/account/platform/users/active-ids`，替换 `NotificationService.notifyPlatform` 原先经 `FundQueryMapper` 直读 `platform_user` 表的 SQL。
- **店铺名称快照**：`OrderSub`/`AfterSale` 实体加 `storeName`；`OrderService`/`SeckillOrderService` 下单、`AfterSaleService` 买家申请/平台强关写入快照；会员/商家订单与售后列表/详情优先快照，历史无快照行回退 `StoreQueryPort`；`OrderConcurrencyTest` 夹具使用跨 schema 限定名（`aolo_account.*`/`aolo_product.*`）。

### 16.2 验证记录（2026-12-17）

- **本机**（account 18084 / product 18085 / trade 18086 / backend 18082 / notify 18083 / gateway 18080；迁移前备份 `.tmp/backup-local-pre-p36-*.sql`、分域基线 `.tmp/backup-local-post-p36-domains.sql`，最终 `sync-local-db.ps1` fresh 重建校验 36/1290/2691/167/360/73/9/167）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项 **16/16**（四域 schema 表/视图数量、45 表全量迁移且行数 ≥ 遗留、遗留 `aolo` 基线不变、写入只落分域、账户写只落 `aolo_account`、快照回填 433/433+74/74 与改名隔离、新单/售后快照非空、平台通知 active-ids 直连 200/网关 404 且 Outbox 有 PLATFORM SENT 无积压、BFF 看板经视图与三域源表对账一致、导出 6/6、六服务健康、内部 API 网关 404）；`OrderConcurrencyTest` **4/4**（跨 schema 夹具）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409（RPS 66.23/P95 779.39ms）；压测 0 错误（public 246.44 RPS/P95 99.86ms、dashboard 66.49/P95 422.35ms、checkout 预热后 avg 118.26ms/P95 143.31ms）。
- **Docker 真栈**（现有库执行 v5 后重建 account/product/trade/backend 镜像并重启 gateway/前端/Prometheus/Grafana；备份 `.tmp/backup-docker-pre-p36-*.sql`、分域基线 `.tmp/backup-docker-post-p36-domains.sql` 已还原 36/1290/2691/167/361/433/74/43，Redis FLUSHALL+SAVE）：经 5173 Nginx `run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**、UI 烟测 **5/5**（WS 推送 105ms、三端 console 0）；专项 **19/19**（遗留基线 361/74/43 不变、写入落分域 order=362/Outbox=62/notify=62、账户写只落 aolo_account role 3→4 审计 17→39、快照 434/434+75/75 与改名隔离、平台通知 active-ids、BFF 视图对账与导出 6/6、六服务健康、内部 API 不外露、Prometheus 6 job 全 up、Grafana 健康）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409；压测 0 错误（public 379.07 RPS/P95 57.99ms、dashboard 119.72 RPS/P95 154.16ms、checkout 复跑 7.50 RPS/avg 115.89ms/P95 149.80ms；视图与基表 EXPLAIN 计划一致，同栈多次复跑 dashboard 87~120 RPS 属单机单轮抖动）；observability 保持运行。

## 17. Phase 4.1 网关统一鉴权（Sa-Token 前置校验 + 共享 Redis 会话，2026-12-18）

> 目标：在独立网关 `aolo-gateway`（8081）前置统一完成三端登录态（认证）校验：无 token / 非法 token / 错端 token / 已登出 token 在网关直接拒绝（HTTP 401），不再转发下游；白名单、401/403 口径、`R` 响应体、`X-Trace-Id`、WS 直连 notify 与三端前端/业务服务/OpenAPI 180 路径零改动；不做纯无状态 JWT（继续 Sa-Token 不透明 UUID token + 共享 Redis 会话），细粒度 RBAC/业务校验仍由各服务保留为纵深防御。设计见 `docs/phase4-gateway-auth-design.md`。

### 17.1 改动

- **网关鉴权**：`aolo-gateway` 新增 `sa-token-spring-boot3-starter`、`sa-token-redis-jackson`、`spring-boot-starter-data-redis`、`spring-boot-starter-test`(test)；新增 `com.aolo.gateway.auth`：`GatewayAuthProperties`、`AuthRequirement`（PUBLIC/MEMBER/MERCHANT/PLATFORM/PASSTHROUGH/BAD_REQUEST）、`GatewayAuthRules`（OPTIONS 放行；可疑路径 `..`/`//`/`;`/`\`/`%2e`/`%2f`/`%5c`/`%00`/控制字符 → 400；`/api/public/**`、`/uploads/**`、`/demo/**`、`/api/ws/**` 与四个 login/register 精确白名单 → PUBLIC；`/api/{member,merchant,platform}/**` 映射对应登录态；其余 PASSTHROUGH）、`GatewayTokenConfig`（三套 `StpLogic` Bean 与各服务一致）、`GatewayTokenValidator`（`getLoginIdByToken` 实时校验，不缓存，登出/踢人即时生效）、`GatewayAuthFilter`（`HIGHEST_PRECEDENCE + 10`，缺/畸形 Authorization → 401 `{code:401,msg:"未登录或 Token 失效",data:null}`，Redis 异常 fail-closed → 503 `{code:503,msg:"网关鉴权服务暂不可用",data:null}`，成功原样透传 Authorization；拒绝累加 `aolo_gateway_auth_rejected_total{portal,reason}` 与 `aolo_gateway_requests_total{upstream="gateway-auth",status}`）、`GatewayTraceFilter`（`HIGHEST_PRECEDENCE`，抽离原代理 traceId 逻辑：合法入站 `X-Trace-Id` 沿用否则 32 位 UUID，写响应头/MDC/request attribute，拒绝响应同带 traceId）；`GatewayProxyController` 复用 `GatewayTraceFilter.traceId(request)`，代理/轮询/失败切换/Authorization 透传不变。`AOLO_GATEWAY_AUTH_ENABLED=false` 可秒级关闭网关鉴权（应急开关，下游自校验仍生效）。
- **配置**：`application.yml` 追加 `aolo.gateway.auth.*` 与与 account-service 一致的 `sa-token` 配置块；`application-docker.yml` 追加 `spring.data.redis`（`REDIS_HOST`/`REDIS_PORT`/`REDIS_PASSWORD`/`REDIS_DATABASE`，超时 2s）；新增 `application-dev.yml.example`（本地 gitignored `application-dev.yml` 指向本机 Redis）；`docker-compose.yml` gateway env 补 Redis 与 `AOLO_GATEWAY_AUTH_ENABLED`；`docker/env.example` 补开关说明；`scripts/start-local.ps1` 启动网关前检查 `application-dev.yml`；`.github/workflows/ci.yml` 网关 env 补 Redis/开关并新增 `Run gateway auth suite`（`tests/api/gateway-auth.mjs`）。
- **测试**：新增 `GatewayAuthRulesTest`（7 个方法：公开路径、登录/注册精确白名单、三端映射、相似前缀 `lookalike`、OPTIONS、可疑路径、非法路径）；新增 `tests/api/gateway-auth.mjs`（13 个 e2e 用例）。

### 17.2 验证记录（2026-12-18）

- **单测/边界**：`mvn -q -pl aolo-gateway -am test` → `GatewayAuthRulesTest` **7/7**；`node scripts/check-module-boundaries.mjs` → **0 违规**。
- **Docker 真栈**（备份 `.tmp/backup-docker-pre-p41-domains.sql` → `docker compose up -d --build gateway` → `docker compose restart gateway web merchant platform prometheus`；gateway healthy、三端 200、`/api/public/health` UP）：`gateway-auth.mjs`（经 8081）**13/13**（三端无 token 401 统一体+traceId、6 种畸形头 401、4 组跨端 token 401、三端 profile 200、公开/静态放行、登录登出旧 token 即时 401、注册白名单非 401、OPTIONS 非 401、员工子账号下游 403 保留、`/internal/**` 404、5 种原始可疑路径 400、health UP 且 `aolo_gateway_auth_rejected_total` 与 `aolo_gateway_requests_total{upstream="gateway-auth"}` 存在）；经 5173 既有回归 `run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；UI 烟测 **5/5**（WS 推送 219ms、三端 console 0）；秒杀 54 并发两轮 **成功 5=库存、零超卖**、49 个 409（RPS 122.30/P95 405.41ms、135.03/P95 350.72ms）；压测 0 错误（public 373.56~433.72 RPS/P95 46.39~54.31ms、dashboard 103.13~110.98 RPS/P95 150.29~201.48ms、checkout 复跑 6.91 RPS/avg 128.55ms/P95 144.42ms，较 §12 avg +13ms 与网关新增一次 Redis 校验一致）；Prometheus 6 job 全 up（详见 `docs/perf-report.md §13`）。
- **还原**：测后 Docker 分域基线已还原 **36/1290/361/74/43**、`notify_outbox` NEW=0，Redis FLUSHALL+SAVE（仅剩系统键 `aolo:notify:requested`），13 容器 up/healthy；本地真栈（可选）未执行（本机 Java/Redis 已停、Docker 占端口），本地 dev 需复制 `application-dev.yml.example` 为 `application-dev.yml`。

## 18. Phase 4.2 Nacos 单机注册发现（服务自注册 + 网关动态发现/静态回退，2026-12-18）

> 目标：Docker 栈新增 Nacos 单机（standalone + 内嵌存储）作为 5 个下游服务的注册中心；服务启动后异步自注册（失败重试不阻塞、Nacos 重启自动恢复）；网关从 Nacos 发现健康实例轮询/故障切换，保留 `AOLO_GATEWAY_*_URI` 静态上游回退（发现关闭/Nacos 不可用/无实例时自动回退）。不引 Spring Cloud Gateway/Alibaba，不改契约/前端/DB/Redis/安全层；设计见 `docs/phase4-nacos-discovery-design.md`。

### 18.1 改动

- **自注册模块 `aolo-registry`（新）**：`nacos-client:2.4.3`（父 POM 管理版本）+ Spring Boot 自动配置；`NacosRegistryProperties`（`aolo.registry.nacos.*`：enabled/register-enabled/server-addr/namespace/group/username/password/service-name/ip/port/retry-interval/re-register-interval）、`NacosServiceRegistrar`（`SmartLifecycle` + daemon 线程异步注册/5s 重试/15s 幂等续报/关闭注销，失败仅 warn 不阻塞启动）、`NacosRegistryAutoConfiguration` + `AutoConfiguration.imports`；5 个业务服务 pom 引入 `aolo-registry`，各自 `application.yml`/`application-docker.yml` 增配套配置（dev 默认关，docker 默认开 + `nacos:8848`）。
- **网关发现与回退**：`aolo-gateway` 引入 `nacos-client`；新增 `GatewayDiscoveryProperties`、`GatewayNacosDiscovery`（enabled 时每 5s `selectInstances(serviceName, group, true, true)`，过滤 healthy/enabled/weight>0、规范 `http://ip:port` 去重排序，路由级/客户端异常与空列表回退静态；Gauge `aolo_gateway_discovered_instances{route}`）、`RouteUpstreams`（静态池 + 发现池，发现列表不变不重建池保持游标）、`UpstreamRegistry`；`UpstreamPool` 增只读 `upstreams()`；`GatewayProxyController` 改取 `upstreamRegistry.current(route)`；`AoloGatewayApplication` 启用配置；`application*.yml` 增 `aolo.gateway.discovery.*`。
- **部署/CI/脚本**：`docker-compose.yml` 新增 `nacos` 服务（`nacos/nacos-server:v2.4.3`，standalone/`NACOS_AUTH_ENABLE=false`/JVM 256~512m/`nacos-data` 卷/8848+9848/readiness healthcheck），5 上游（含 `backend2` anchor）env 增 `AOLO_REGISTRY_NACOS_*`，gateway env 增 `AOLO_GATEWAY_DISCOVERY_*`；`docker/env.example` 增 Nacos 端口与开关注释；`scripts/start-local.ps1` 增 8848 不可达提示；`.github/workflows/ci.yml` api job 增 `nacos` service + 各服务/网关注册发现 env + `Run Nacos discovery suite`；`scripts/check-module-boundaries.mjs` 登记 `aolo-registry`；新增 `tests/api/nacos-discovery.mjs`（5 项 e2e）。
- **测试**：新增 `NacosServiceRegistrarTest`（6）、`RouteUpstreamsTest`（5）、`GatewayNacosDiscoveryTest`（4）；`GatewayAuthRulesTest` 保持 7。

### 18.2 验证记录（2026-12-18）

- **单测/构建/边界**：registry 6/6、gateway 16/16（auth 7 + discovery 4 + route 5）；`mvn -DskipTests package` 15 模块 BUILD SUCCESS；模块边界 0 违规；`docker compose config --quiet` 通过；本机网关（不可达 Nacos 18848）7.3s 启动、5 路由回退静态、`/api/public/health` 200、401 正常、Gauge=0。
- **Docker 真栈**（备份 `.tmp/backup-docker-pre-p42-domains.sql`；`docker compose up -d nacos` healthy；重建 gateway + 5 服务镜像并 `up -d account product trade backend notify gateway` + `restart web merchant platform prometheus`）：Nacos 注册 `count=5`（account 172.20.0.4:8084 / product 172.20.0.5:8085 / trade 172.20.0.8:8086 / backend 172.20.0.6:8082 / notify 172.20.0.7:8083，均 healthy+enabled+ephemeral）；网关 5 路由「使用 Nacos 实例」、Gauge=1；`nacos-discovery.mjs` **5/5**（Nacos 就绪、5 服务注册、Gauge、五路由 200、请求指标 `upstream` 为发现实例 ip:port）；Bogus 静态地址临时网关（`AOLO_GATEWAY_*_URI=http://127.0.0.1:1`）经 18081 `nacos-discovery.mjs` **5/5**（证明实际走发现）；`backend2` scale 多实例（`aolo-backend` hosts 2 个、Gauge=2、round-robin 指标两实例 4/5 分流）后摘除恢复 1；停 Nacos 后 `restart notify`（18s healthy、注册重试日志）与 `restart gateway`（18s healthy、回退静态日志），经 5173 health/login/home/banners/notifications 全 200、Gauge=0；重启 Nacos 后 5 服务自动重注册、网关恢复日志与 Gauge=1、suite 再 **5/5**。
- **回归**：`gateway-auth.mjs` 13/13（8081）、经 5173 `run` 38/38（1 skipped）、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、UI 烟测 5/5（WS 113ms）；秒杀 54 并发两轮零超卖（RPS 115.52/P95 445.80ms、149.07/304.67ms）；压测 0 错误（public 318.55~404.56 RPS/P95 63.03~65.67ms、dashboard 109.85~141.67 RPS/P95 116.13~187.70ms、checkout 复跑 7.30 RPS/avg 123.49ms/P95 159.91ms）；Prometheus 6 job 全 up。
- **还原**：Docker 分域基线 36/1290/361/74/43、`notify_outbox` NEW=0；Redis FLUSHALL+SAVE（仅系统键 `aolo:notify:requested`）；14 容器（13 aolo + nacos）up/healthy，三端 200、Nacos 200。

## 19. Phase 4.3 RabbitMQ 单机消息队列（通知 Outbox Relay → MQ + 幂等消费/重试/DLQ，2026-12-18）

> 目标：Docker 栈新增 RabbitMQ 单机（`rabbitmq:3.13-management-alpine`，AMQP 5672 / 管理台 15672，`rabbitmq-data` 卷）；通知事件主链路从 Redis Stream 迁移到 RabbitMQ（trade Outbox Relay 持久化发布 + 发布确认 → notify 手动 ACK/幂等落库/重试队列/死信队列），保留 `notify_outbox` 表结构与状态语义（NEW/SENT/FAILED/retry_count/next_retry_at/last_error/sent_at），保留 `AOLO_NOTIFY_TRANSPORT=redis-stream` 应急回退；不改 REST/WS 契约、三端前端、DB schema/迁移、Phase 4.1 鉴权与 Phase 4.2 Nacos 发现；设计见 `docs/phase4-rabbitmq-notify-design.md`。

### 19.1 改动

- **生产端（trade-service / `NotifyOutboxRelay`）**：`aolo-trade` 增 `spring-rabbit`、`aolo-trade-service` 增 `spring-boot-starter-amqp`；新增 `NotifyRabbitTopologyConfig`（`app.notify.transport=rabbitmq` 时声明 `aolo.notify.exchange` / `aolo.notify.requested`（DLX `aolo.notify.dlx`/`notify.dead`）/ `aolo.notify.retry`（DLX 回主交换机 `notify.requested`）/ `aolo.notify.dlx` / `aolo.notify.dlq`，与 notify 侧同名同参数幂等）；`NotifyOutboxRelay` 按 `app.notify.transport`（`AOLO_NOTIFY_TRANSPORT`，dev 默认 `redis-stream`、docker 默认 `rabbitmq`）分派：`rabbitmq` 发送 JSON 信封（`eventId/eventType/payload/createdAt`）+ 持久化（delivery_mode=2）+ `rabbitTemplate.invoke(send + waitForConfirmsOrDie(5s))`，失败沿用原指数退避 10 次后 FAILED；`redis-stream` 保留原 XADD；Outbox 扫描/Redis 锁/事务 afterCommit 立即触发/500ms 定时兜底不变；指标名 `aolo_notify_outbox_pending/published/failed` 不变（描述更新）。
- **消费端（notify-service）**：新增共享 `NotificationEventProcessor`（解析/校验/幂等落库/推送；指标前缀参数化，Stream 保持 `aolo.notify.stream.*`、MQ 用 `aolo.notify.mq.*`）；幂等由 `INSERT IGNORE` 改为普通 `INSERT` + 捕获 `DuplicateKeyException` 判重（避免 IGNORE 把字段超长降级为截断 warning，确保真实落库错误进入重试/DLQ；并发重复由 `uk_dedupe` 兜底）；原 `NotificationEventConsumer` 改为调用处理器并仅在 `app.notify.transport=redis-stream` 生效；新增 `NotifyMqProperties`（`retry-delay-ms=2000`/`max-retries=3`/`prefetch=20`）、`NotifyRabbitConfig`（拓扑 + `AcknowledgeMode.MANUAL` 监听容器工厂）、`RabbitNotificationEventConsumer`（`@RabbitListener(queues=aolo.notify.requested)` 手动 ACK：inserted/duplicate/invalid/ignored 直接 ACK；ERROR 时 `x-retry-count<max-retries` 发往 `aolo.notify.retry`（消息级 expiration=2s、`x-retry-count+1`、`x-last-error`）并 ACK，耗尽发往 `aolo.notify.dlx/notify.dead`（`x-retry-count`/`x-last-error`/`x-failed-at`）并 ACK；重试/死信发布失败 `basicNack(requeue=true)`；指标 `aolo_notify_mq_retry_total` / `aolo_notify_mq_dlq_total`）；WS 推送仍走 `aolo:notify:push` Redis Pub/Sub 不变。
- **配置/部署/CI/测试**：trade/notify `application.yml` 增 `spring.rabbitmq.*`（confirm correlated / returns / mandatory；`management.health.rabbit.enabled=false` 不纳入健康检查）、`app.notify.transport`（dev `redis-stream` / docker `rabbitmq`）、notify `app.notify.mq.*`；`docker-compose.yml` 新增 `rabbitmq` 服务（healthcheck `rabbitmq-diagnostics -q ping`）、trade/notify env、`rabbitmq-data` 卷；`docker/env.example` 增 RabbitMQ 账号/端口/开关/重试调优；`scripts/start-local.ps1` 增 5672 不可达提示；`.github/workflows/ci.yml` api job 增 `rabbitmq` service、trade/notify env、`Run RabbitMQ notify suite`；新增 `tests/api/rabbitmq-notify.mjs`（5 项）。
- **未改**：三端前端、`docs/openapi-all.json`、DB schema/迁移、通知 REST/WS 响应、`aolo:notify:push`、Phase 4.1 鉴权、Phase 4.2 Nacos 发现、其他服务/网关。

### 19.2 验证记录（2026-12-18）

- **构建/静态**：`mvn -q -DskipTests package` 全模块 BUILD SUCCESS；模块边界 0 违规；`docker compose config --quiet` 通过；CI YAML 解析通过。
- **Docker 真栈**（备份 `.tmp/backup-docker-pre-p43-domains.sql`；`docker compose up -d rabbitmq` healthy，RabbitMQ 3.13.7/管理台 200；重建 `trade`/`notify` 镜像并 `up -d trade notify` + `restart web merchant platform prometheus`）：trade 日志 `transport=rabbitmq`，notify 连接 `rabbitmq:5672` 并声明拓扑（三队列 durable + DLX/DLK 参数正确）；`rabbitmq-notify.mjs` **5/5**（管理台/拓扑、Outbox→MQ 端到端 2 事件 `mq.inserted`+2/`outbox.published`+2/queue ack+2/pending=0、幂等重复仅 1 条 `duplicate`+1、title 超长毒消息 `error+4/retry+3/dlq+1` 且 DLQ 带 `x-retry-count=3/x-last-error/x-failed-at`、队列健康清理）；专项：停 notify 后触发事件 → 队列 ready=1/通知保持 43/outbox SENT，启动 notify → 通知 44（追赶）；停 notify 留 2 条 → `restart rabbitmq` → 队列仍 ready=2 → 启动 notify → 通知 46 且 trade 自动重连发布成功（47）；`AOLO_NOTIFY_TRANSPORT=redis-stream` 重建 trade/notify → 旧 Stream 落库（通知 47→48、`stream_consumed inserted=1`、Rabbit 队列 0、Redis Stream XLEN=1）→ 恢复 `rabbitmq` 重建 → MQ 恢复（通知 48→49、`mq_consumed inserted=1`、`mq_push ok=1`）。
- **回归**：`gateway-auth.mjs` 13/13、`nacos-discovery.mjs` 5/5、经 5173 `run` 38/38（1 skipped）、`funds` 14/14、`sla-ws` 10/10（WS 经 MQ→notify→Redis Pub/Sub）、`security` 9/9、UI 烟测 5/5（WS 111ms）；秒杀 54 并发两轮零超卖（RPS 140.36/P95 370.74ms、146.25/342.65ms）；压测 0 错误（public 351.67~472.47 RPS/P95 53.78~91.08ms、dashboard 140.72~159.92 RPS/P95 99.56~130.76ms、checkout 复跑 8.86 RPS/avg 97.93ms/P95 110.79ms）；Prometheus 6 job 全 up。
- **还原**：Docker 分域基线 36/1290/361/74/43、`notify_outbox` NEW=0、notification 43；Redis FLUSHALL+SAVE（DBSIZE=0）；RabbitMQ 三队列 ready=0/unacked=0、DLQ 清空；15 容器（13 aolo + nacos + rabbitmq）up/healthy，三端 200、Nacos 200（5 服务实例为最新容器 IP）。

## 20. Phase 4 收尾（观测补全 + 文档收口 + 最终验收，2026-12-18）

> 目标：对 Phase 4.1~4.3 做最终收口——补齐 Grafana 看板的 Phase 4 指标面板并验证 Prometheus/Grafana 可查；汇总 Phase 4 应急开关与回滚清单；执行全量回归/UI 烟测/秒杀/压测并还原基线；加固 RabbitMQ 通知回归脚本对管理台统计滞后的偶发敏感。不新增运行时功能，不改接口契约、三端前端、DB schema、服务拓扑与已有开关语义。

### 20.1 观测补全（Grafana）

- `docker/observability/grafana/dashboards/aolo-microservices.json`（「Aolo 通知域与网关（方案 B）」）由 12 面板扩至 **18 面板**，新增 6 个 Phase 4 面板（`gridPos` 顺延 y=48~64）：
  - 网关：鉴权拒绝（按端 / 原因，每分钟）— `sum by (portal, reason) (increase(aolo_gateway_auth_rejected_total[1m]))`
  - 网关：Nacos 发现实例数（按路由，0 表示静态回退）— `max by (route) (aolo_gateway_discovered_instances)`
  - 网关：近 5 分钟上游故障切换次数（stat）— `sum(increase(aolo_gateway_failover_total[5m])) or vector(0)`
  - 通知域：Outbox 待发布积压 / 已发布 / 失败（每分钟）— `sum(aolo_notify_outbox_pending)` + `sum(increase(aolo_notify_outbox_published_total[1m]))` + `sum(increase(aolo_notify_outbox_failed_total[1m]))`
  - 通知域：MQ 消费结果（按 result，每分钟）— `sum by (result) (increase(aolo_notify_mq_consumed_total[1m]))`
  - 通知域：MQ 推送结果 / 重试入队 / 死信（每分钟）— `sum by (result) (increase(aolo_notify_mq_push_total[1m]))` + `sum(increase(aolo_notify_mq_retry_total[1m]))` + `sum(increase(aolo_notify_mq_dlq_total[1m]))`
- 未新增 Prometheus scrape job（沿用 account/backend/gateway/notify/product/trade 6 job）；`docker compose restart grafana` 后 Grafana API `/api/dashboards/uid/aolo-microservices` 返回 18 面板、`/api/health` database=ok；10 条新增 PromQL 经 Grafana 数据源代理 `/api/datasources/proxy/uid/prometheus/api/v1/query` 全部 `success`；全量回归后 5 分钟窗口实测有数据（鉴权拒绝 +24.4、Outbox 已发布 +22.4 / pending=0、MQ consumed inserted +25.4 / duplicate +3.1 / error +12.2、MQ push +25.4、retry +9.2、dlq +3.1、发现实例 5 路由均=1）。

### 20.2 测试脚本加固（`tests/api/rabbitmq-notify.mjs`）

- **现象**：最终验收首跑 `rabbitmq-notify.mjs` 4/5，仅「队列健康」失败：管理台统计 `aolo.notify.retry ready=1` 持续 >26s，但实时探测与最终队列均为空（`mq.error +4 / retry +3 / dlq +1` 与 DLQ 消息头断言均正确），属 RabbitMQ 管理台统计聚合滞后导致的偶发误报（`0ea138d` 的 `waitQueueIdle` 仅轮询管理台统计，队列空闲时陈旧快照仍可能长时间不刷新）。
- **修复**：`waitQueueIdle` 增加实时探测 `queueHasReadyMessage`（`POST /api/queues/%2F/{q}/get`，`ackmode=ack_requeue_true`，直接读取队列进程当前消息，不受统计滞后影响）：实时有消息即判失败；实时为空且统计清零即通过；实时已连续为空 8s 而统计仍停留旧值时以实时探测为准放行。拓扑/端到端/幂等/重试 DLQ 断言不变；本地 Docker 连续 2 次复跑 5/5。

### 20.3 应急开关与回滚清单

| 能力 | 正向开关（默认） | 应急回退方式 | 说明 |
|---|---|---|---|
| Phase 4.1 网关统一鉴权 | `AOLO_GATEWAY_AUTH_ENABLED=true` | 置 `false` 后重启 / 重建 `gateway` | 仅关闭网关前置登录态校验，下游各服务 Sa-Token/RBAC 继续生效，401/403 口径不变 |
| Phase 4.2 网关 Nacos 发现 | `AOLO_GATEWAY_DISCOVERY_ENABLED=true`（docker profile 默认开；dev 默认关） | 置 `false` 后重启 `gateway`；或仅停 `nacos` 容器 | 自动回退 `AOLO_GATEWAY_*_URI` 静态上游，Gauge 归 0；`backend2` 多实例退化为静态（可设 `AOLO_GATEWAY_BACKEND_URI=http://backend:8082,http://backend2:8082`） |
| Phase 4.2 服务自注册 | 5 个下游服务 `AOLO_REGISTRY_NACOS_ENABLED=true`（docker profile 默认开；dev 默认关） | 置 `false` 后重启对应服务；或停 `nacos` | 注册失败仅 warn/重试、不阻塞启动；停止注册不影响业务请求 |
| Phase 4.3 通知 MQ 通道 | `AOLO_NOTIFY_TRANSPORT=rabbitmq`（docker/CI 默认；dev 默认 `redis-stream`） | trade 与 notify **同时**置 `AOLO_NOTIFY_TRANSPORT=redis-stream` 并重启 / 重建两端 | 回到既有 Redis Stream 链路（`aolo.notify.stream.*` 指标），`notify_outbox` 表结构/状态语义不变、无需 DB 迁移；两端必须一致 |
| 代码级回滚 | — | `git revert` 对应提交（`c771d85` 4.1 / `3d4ab1b` 4.2 / `c0d0ab5` 4.3 / 本次收尾提交）并重建受影响镜像 | 均为独立增量提交，可按 Phase 单独回退 |

- 回滚后通用检查：`docker compose restart gateway web merchant platform prometheus`（刷新容器 DNS）→ 三端 5173/5174/5175 200、`/api/public/health` UP、Prometheus 6 job up。

### 20.4 最终验收（Docker 真栈 15 容器 + observability）

- **环境**：备份分域基线 `.tmp/backup-docker-pre-p44-domains.sql`（36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知、`notify_outbox` NEW=0、outbox 共 43、Redis DBSIZE=0、RabbitMQ 三队列 ready=0）；15 个 aolo 容器 up（mysql/redis/nacos/rabbitmq/gateway/backend/notify/account/product/trade healthy；prometheus/grafana/web/merchant/platform up）；Prometheus 6/6 job up、Grafana health ok、Nacos readiness 200、RabbitMQ 管理台 200。
- **全量回归**：`gateway-auth.mjs` **13/13**（经 8081）、`nacos-discovery.mjs` **5/5**、`rabbitmq-notify.mjs` **5/5**；经 5173 `run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**（WS 经 MQ→notify→Redis Pub/Sub）、`security` **9/9**；UI 烟测 **5/5**（WS 推送 **109ms**、三端 console 0）；秒杀 54 并发两轮 **成功 5=库存、零超卖**、49 个 409（RPS 194.81/P95 265.23ms、246.84/P95 167.32ms）；压测 **0 错误**（public 424.02~457.44 RPS / P95 47.64~51.04ms、dashboard 102.98~165.99 RPS / P95 100.14~130.52ms、checkout 冷 7.96 RPS/avg 109.5ms、复跑 8.95 RPS/avg 96.7ms/P95 126.55ms）。
- **静态检查**：`node scripts/check-module-boundaries.mjs` 0 违规；`docker compose config --quiet` 通过；Grafana 看板 JSON 合法。
- **还原**：Docker 分域基线 **36/1290/361/74/43**、`notify_outbox` NEW=0（总 43）；Redis `FLUSHALL`+`SAVE`（DBSIZE=0）；RabbitMQ 三队列 ready=0/unacked=0；三端 200、`/api/public/health` UP（DB/Redis UP）、Prometheus 6/6 up、Grafana ok。
- **Phase 4 总结**：4.1 网关统一鉴权（`c771d85`）→ 4.2 Nacos 单机注册发现（`3d4ab1b`）→ 4.3 RabbitMQ 通知 Outbox→MQ + 幂等/重试/DLQ（`c0d0ab5`）→ 4.4 观测补全 + 文档收口 + 最终验收（本提交）。对外 REST/WS 契约（180 路径）、三端前端、DB schema/迁移均零改动；Docker 真栈 6 个服务（gateway/backend/account/product/trade/notify）+ 中间件（MySQL/Redis/Nacos/RabbitMQ）+ 观测（Prometheus/Grafana）与 GitHub Actions CI（6 job）全部可用，CI 以本次推送后的 run 为准。

## 21. 平台超管「运维监管」页（免二次登录内嵌 Grafana + 中文告警中心，2026-12-21）

> 目标：在平台端超级管理员账号内新增「运维监管」页，把内网 Prometheus / Grafana 可观测性能力收进平台治理界面——免二次登录内嵌两张 Grafana 中文看板 + 中文告警中心（Grafana Alerting），仅 `SUPER_ADMIN` 可见可用；不新增业务接口，不改既有服务间契约与业务表。

### 21.1 改动清单

- **菜单与权限（`db/v6_ops_monitor.sql`，幂等）**：`platform_menu` 新增 `ops-monitor`「运维监管」（`path=/ops`、`permission=platform:ops:view`、`type=MENU`、`icon=monitor`、`sort_order=200`），仅授权 `SUPER_ADMIN` 并清理其他角色的误授权；已拆分域时通过 `information_schema` 判断并同步写入 `aolo_account.platform_menu`/`platform_role_menu`（新库由 `db/v5_domain_schemas.sql` 统一从 `aolo` 复制）；`docker/mysql-init/01-schema.sh`、`.github/workflows/ci.yml`、`scripts/sync-local-db.ps1` 的 SQL 列表同步加入 v6。
- **BFF 运维监管接口（`aolo-admin` 新增 `com.aolo.admin.ops`）**：
  - `OpsController`（`/api/platform/ops`）：`GET /status`（探测 Grafana `/api/health` + Prometheus `/-/ready`，返回中文状态与两张看板代理路径）、`GET /alerts`（读 Grafana `/api/prometheus/grafana/api/v1/rules`，仅返回 firing/pending 规则并映射中文状态/级别，附规则总数 `totalRules`）、`POST /embed-ticket`（签发随机票据写入 Redis + 下发 HttpOnly Cookie）、`DELETE /embed-ticket`（按当前超管整批吊销票据并清 Cookie）；全部接口除平台 RBAC 权限点 `platform:ops:view`（`ApiPermissionService.PLATFORM_RULES` 新增 `/api/platform/ops/**`）外，再执行 `platformStpLogic.checkRole("SUPER_ADMIN")` 双重校验。
  - `OpsTicketService`：票据 `aolo:ops:ticket:<32位随机>` → 用户 ID（TTL 默认 1h，`AOLO_OPS_TICKET_TTL`），并按用户维护索引集合 `aolo:ops:user-tickets:<userId>`；票据 Cookie `AOLO_OPS_TICKET` 为 `HttpOnly`、`Path=/api/ops`、`SameSite=Lax`（`Secure=false` 适配本机 HTTP）。
  - `OpsProxyController` + `OpsGrafanaClient`（`/api/ops/grafana/**`）：只认票据 Cookie，无/无效/已吊销统一返回 401 JSON `{"code":401,"msg":"运维监管会话已失效，请刷新运维监管页面","data":null}`；校验通过后剥离 `/api/ops/grafana` 前缀转发内网 Grafana（保留方法/查询串/请求体；过滤 `Host`/`Authorization`/**全部 Cookie**/客户端传入的 `X-WEBAUTH-*` 等——不透传任何浏览器 Cookie，避免同机 `localhost` 下残留的 Grafana 会话 Cookie 触发 Grafana Cookie 鉴权与 Origin 校验，仅由 BFF 注入 `X-WEBAUTH-USER: aolo-ops-viewer` 与 `X-WEBAUTH-EMAIL`；`Location` 重写回代理前缀；上游不可用返回 503 中文 JSON）。`POST /api/ops/grafana/api/user/auth-tokens/rotate` 在票据校验通过后由 BFF 直接应答：200 `{"message":"ok"}` + `Set-Cookie: grafana_session_expiry=<now+7d>; Path=/api/ops/grafana; Max-Age=604800; SameSite=Lax`（非 HttpOnly，供 Grafana 前端 `document.cookie` 读取；更长路径 Cookie 在 `document.cookie` 中排在旧根路径 Cookie 之前，从而覆盖同机 `localhost` 残留的 Grafana 管理台过期 expiry Cookie，避免无会话的 auth.proxy 访问触发 401→`setLoggedOut()`→reload 死循环）。
  - `OpsProperties` + `application.yml`：`aolo.ops.grafana-base-url`（`AOLO_OPS_GRAFANA_BASE_URL`，compose 默认 `http://grafana:3000`）、`prometheus-base-url`（`AOLO_OPS_PROMETHEUS_BASE_URL`，默认 `http://prometheus:9090`）、`grafana-proxy-user`（`AOLO_OPS_GRAFANA_PROXY_USER`，默认 `aolo-ops-viewer`）、`ticket-ttl`（`AOLO_OPS_TICKET_TTL`，默认 `1h`）。
- **网关**：`/api/ops/**` 不属于三端登录前缀，按既有 PASSTHROUGH 默认路由到 `backend:8082`；`/api/platform/ops/**` 走网关平台登录态校验 + BFF RBAC/角色校验。
- **平台端前端（`aolo-platform`）**：新增 `src/api/ops.ts`、`src/views/ops/OpsMonitorView.vue`；路由 `/ops`（`name=ops-monitor`、`meta.permission=platform:ops:view`）；`BasicLayout.vue` 侧栏新增「运维」分组与「运维监管」入口（`AppIcon` 新增 `monitor` 图标），退出登录前先 `DELETE /api/platform/ops/embed-ticket` 吊销票据（失败不阻塞退出）。页面结构：顶部状态 pill（监控服务运行中/未启用）+ 刷新；4 个摘要卡（监控服务 / Prometheus / Grafana / 当前活动告警，note 显示「已配置 N 条 Grafana 告警规则」）；三个 Tab——「后端服务总览」「通知域与网关」（`iframe` 指向 `/api/ops/grafana/d/<uid>/<slug>?...&kiosk`，票据签发成功后才设置 `src`，支持重新加载与新窗口打开）、「告警中心」（活动告警表格：状态/级别/告警名称/摘要/触发时间，Tab 显示 firing 数角标，空态显示已配置规则数）；监控未启用时展示中文空状态占位。
- **Grafana 配置（`docker-compose.yml`）**：Prometheus 9090 / Grafana 3000 宿主机端口改为仅绑定 `127.0.0.1`（`${PROMETHEUS_PORT:-9090}` / `${GRAFANA_PORT:-3000}`）；Grafana 新增 `GF_USERS_DEFAULT_LANGUAGE=zh-Hans`、`GF_USERS_DEFAULT_THEME=light`、`GF_USERS_AUTO_ASSIGN_ORG_ROLE=Viewer`、`GF_SECURITY_ALLOW_EMBEDDING=true`、`auth.proxy`（`GF_AUTH_PROXY_ENABLED=true` / `HEADER_NAME=X-WEBAUTH-USER` / `HEADER_PROPERTY=username` / `AUTO_SIGN_UP=true` / `SYNC_TTL=60` / `HEADERS=Email:X-WEBAUTH-EMAIL`）、`GF_AUTH_ANONYMOUS_ENABLED=false`、`GF_SERVER_ROOT_URL=${AOLO_OPS_GRAFANA_ROOT_URL:-http://localhost:5175/api/ops/grafana/}`、`GF_SERVER_DOMAIN=localhost`、`GF_LIVE_MAX_CONNECTIONS=0`（Grafana 11 关闭 Live，避免 iframe 内 `/api/live/ws` 连接报错；旧 `GF_LIVE_ENABLED` 已不生效）。
- **告警规则（`docker/observability/grafana/provisioning/alerting/rules.yml`）**：Grafana Alerting provisioning，规则组 `aolo-ops-alerts`（folder `Aolo`、`interval 1m`），7 条中文规则（表达式 → reduce `last` → threshold 统一告警标准模型）：

| uid | 名称 | PromQL | 阈值 | for | 级别 |
|---|---|---|---|---|---|
| `aolo-service-down` | 服务不可用 | `1 - up{job=~"aolo-.*"}` | `> 0` | 30s | critical |
| `aolo-gateway-5xx-rate` | 网关 5xx 比例过高 | `sum(rate(aolo_gateway_requests_total{status=~"5.."}[5m])) / clamp_min(sum(rate(aolo_gateway_requests_total[5m])), 1)` | `> 0.05` | 1m | critical |
| `aolo-gateway-auth-rejected` | 网关鉴权拒绝激增 | `sum(increase(aolo_gateway_auth_rejected_total[5m]))` | `> 20` | 1m | warning |
| `aolo-gateway-failover` | 网关上游故障切换 | `sum(increase(aolo_gateway_failover_total[5m]))` | `> 0` | 30s | warning |
| `aolo-notify-outbox-pending` | 通知 Outbox 待发布积压 | `max(aolo_notify_outbox_pending)` | `> 20` | 2m | warning |
| `aolo-notify-outbox-failed` | 通知 Outbox 发布失败 | `sum(increase(aolo_notify_outbox_failed_total[5m]))` | `> 0` | 30s | critical |
| `aolo-notify-mq-dlq` | 通知消息进入死信队列 | `sum(increase(aolo_notify_mq_dlq_total[5m]))` | `> 0` | 30s | critical |

  - `noDataState=NoData`、`execErrState=Error`；无数据指标（尚未发生故障切换/DLQ 时）为 `NoData` 而非告警；BFF 仅展示 firing/pending，`inactive/NoData` 不进入活动告警列表。
- **运维文档/配置样例**：`docker/env.example` 新增 `PROMETHEUS_PORT`/`GRAFANA_PORT`/`GRAFANA_PASSWORD`/`AOLO_OPS_GRAFANA_ROOT_URL` 等说明；`README.md` 同步功能概览、Docker 可观测性与升级步骤。

### 21.2 安全边界

- **仅超级管理员**：页面路由/菜单依赖 `platform:ops:view`（仅 `SUPER_ADMIN` 自动拥有全部启用菜单），BFF 接口再做 `checkRole("SUPER_ADMIN")`；即使误把菜单权限授给其他角色，接口仍返回 403。
- **免二次登录但不暴露 Grafana 管理面**：浏览器只访问同源 `/api/ops/grafana/**`（BFF 校验 HttpOnly 票据 Cookie），看不到内网 Grafana 地址；Grafana 侧由 `auth.proxy` 统一映射为 Viewer 只读用户 `aolo-ops-viewer`（自动创建、非管理员、不可编辑看板/数据源/告警规则），匿名访问关闭；Grafana 自身管理仍走 `127.0.0.1:3000` 的 admin 登录。
- **票据生命周期**：随机 32 位十六进制票据，Redis TTL 默认 1h；`HttpOnly` + `Path=/api/ops` + `SameSite=Lax`，前端 JS 不可读；退出登录调用 `DELETE /api/platform/ops/embed-ticket` 按超管整批吊销（Cookie Path 限制导致该接口读不到票据，因此按 `aolo:ops:user-tickets:<userId>` 索引整批删除），旧票据访问代理立即 401；监控未启用/接口未就绪时页面给出中文占位而非报错。

### 21.3 验证记录（2026-12-21，Docker 真栈 + observability）

- **环境说明**：本机 Windows TCP 保留区间 `5141-5240` 占用默认 5173/5174/5175，验证时以 `WEB_PORT=15173 MERCHANT_PORT=15174 PLATFORM_PORT=15175 AOLO_OPS_GRAFANA_ROOT_URL=http://localhost:15175/api/ops/grafana/` 启动三端与 Grafana（compose 默认端口保持 5173/5174/5175）；后端与前端镜像重建后 15 个 aolo 容器 + Prometheus/Grafana 全部 up。
- **接口与权限（HTTP 实测）**：
  - `admin/admin123` 登录 → `GET /api/platform/ops/status` 200：`monitoringEnabled=true`、`grafanaReachable=true`、`prometheusReachable=true`、`message=监控服务运行正常`、2 个看板（`/api/ops/grafana/d/aolo-overview/overview?...&kiosk`、`/api/ops/grafana/d/aolo-microservices/microservices?...&kiosk`）；`GET /api/platform/ops/alerts` 200：`alerts=[]`、`totalRules=7`；`POST /api/platform/ops/embed-ticket` 200 并下发 `AOLO_OPS_TICKET=...; Path=/api/ops; Max-Age=3600; HttpOnly; SameSite=Lax`。
  - 带票据 Cookie：`GET /api/ops/grafana/d/aolo-overview/overview?orgId=1&kiosk` 200（HTML 52660 字节，含 `<base href="/api/ops/grafana/" />` 且 `<html lang="zh-Hans">`）；`GET /api/ops/grafana/api/search` 200 返回两张看板；`GET /api/ops/grafana/public/build/runtime.*.js` 200（15134 字节）；`GET /api/ops/grafana/api/health` 200（Grafana 11.4.0，database ok）。
  - 无 Cookie 访问 `/api/ops/grafana/**` → 401 中文 JSON；无平台 Token 访问 `/api/platform/ops/status` / `embed-ticket` → 401；`DELETE /api/platform/ops/embed-ticket` 后原票据再访问 `/api/ops/grafana/api/health` → 401（吊销生效）。
  - 权限边界（临时用户 `ops_probe`，角色 `PLATFORM_ADMIN`，测后已清理）：无 `platform:ops:view` 时 `status`/`embed-ticket` 均 403；临时授予 `platform:ops:view` 后仍 403（`SUPER_ADMIN` 角色门槛生效）；清理后仅 `SUPER_ADMIN` 持有 `ops-monitor` 授权（1 条），临时用户 0。
- **UI 验收（Playwright，`.tmp/pw/ops-monitor-verify.mjs` 26/26）**：UI 登录 → 侧栏出现「运维 / 运维监管」→ 摘要卡 4 项正常（在线/离线、已配置 7 条规则）→ 两张看板 iframe 同源加载并渲染中文面板（总览：HTTP QPS / HTTP 延迟 P95 / P99（按 URI）/ 接口 P95 Top / JVM 堆内存等；通知域与网关：三服务 HTTP QPS/延迟/响应状态、网关转发 QPS 等）→ 切 Tab、重新加载、整页刷新后重新签发渲染、新窗口打开成功 → 告警中心空态「当前没有活动告警 · 已配置 7 条 Grafana Alerting 规则」→ 票据 Cookie 为 HttpOnly 且 `document.cookie` 不可见 → 退出登录后本地 token 清空、旧票据探针 401 → 390 窄屏无横向溢出（`overflowX=0`）、页面正常展示；`pageerror=0`，无应用/代理 console 错误（仅 Grafana 内部 `[Metrics]` 性能埋点与退出后主动探测的 401 噪声）。截图 `.tmp/ops-monitor/01-ops-overview.png`、`02-ops-microservices.png`、`03-ops-alerts-empty.png`、`04-ops-narrow-390.png`。
- **告警触发演练（`.tmp/pw/ops-alert-drill.mjs` 9/9）**：`docker stop aolo-notify-1` 后约 40s 规则进入 `pending`、约 101s 进入 `firing`；`GET /api/platform/ops/alerts` 返回 `{"name":"服务不可用","state":"firing","stateLabel":"告警中","severity":"critical","severityLabel":"严重","summary":"有监控目标连续 30 秒不可达（up=0），请检查对应服务容器","activeAt":"2026-12-21T05:55:00Z"}`，`totalRules=7`；Playwright 打开告警中心表格显示「告警中 / 严重 / 服务不可用 / 中文摘要 / 2026-12-21 13:55」，顶部活动告警数=1、Tab 角标=1（截图 `.tmp/ops-monitor/05-ops-alerts-firing.png`）；`docker start aolo-notify-1` 后约 40s 告警自动恢复为空，监控状态恢复「监控服务运行正常」。
- **静态检查**：`mvn -q -DskipTests compile` 通过；`node scripts/check-module-boundaries.mjs` 0 违规；`docker compose config --quiet` 通过；Grafana 规则 `/api/prometheus/grafana/api/v1/rules` 7 条规则 5 条 `health=ok`（Normal）、2 条 `health=nodata`（故障切换/死信指标尚无数据，`NoData` 非错误）。
- **验证期间修复的问题**：① 菜单权限未生效——account-service 读 `aolo_account.platform_menu`，v6 增加已拆分域同步逻辑并应用到运行库；② 退出登录无法吊销票据——Cookie `Path=/api/ops` 导致 `DELETE /api/platform/ops/embed-ticket` 收不到票据，改为 Redis 用户票据索引整批吊销；③ 告警规则 `failed to parse expression 'B': no reducer specified`——初版规则模型用了旧式 `conditions[].reducer`，改为统一告警标准模型（`reducer: last`、`conditions[0].evaluator`）并按 Grafana 导出格式重整 `rules.yml`；④ iframe 内 `/api/live/ws` 握手 400 console 噪声——Grafana 11 以 `GF_LIVE_MAX_CONNECTIONS=0` 关闭 Live（`liveEnabled:false`）；⑤ 用户真实浏览器仍显示 No data——服务器访问日志显示带 `requestId` 的 `POST /api/ops/grafana/api/ds/query` 与字体请求返回 403（19 字节 `origin not allowed`），根因是同机 `localhost` 域名跨端口共享 Cookie，浏览器残留此前直连 Grafana 管理台（`localhost:3000`）的 `grafana_session`，代理原样透传后被 Grafana 按 Cookie 会话鉴权并对带 `Origin` 的非 GET 请求做 CSRF/Origin 校验（页面 `http://localhost:15175` 与代理子路径 root_url 不一致）；修复为 `OpsGrafanaClient` 不透传任何浏览器 Cookie（仅 `auth.proxy` 头认证），重建 backend 后以带过期 `grafana_session` Cookie 的浏览器回归：两看板 103 个代理请求全 200、无 `No data`、告警中心 7 条正常；⑥ 随后用户浏览器出现「面板高速刷新死循环」——访问日志见 `GET /api/ops/grafana/d/aolo-*/...` 200 → `POST /api/ops/grafana/api/user/auth-tokens/rotate` 401（39B `invalid session token`）→ 立即重新加载，每秒 ~7~12 次；根因是 Grafana 11 前端 `ContextSrv` 读取 `document.cookie` 中非 HttpOnly 的 `grafana_session_expiry`（同机 `localhost` 跨端口共享，来自此前直连 Grafana 管理台的过期 Cookie）并调度 auth-tokens 轮换，而 auth.proxy 免登录本无 Grafana 会话，轮换 401 触发 `setLoggedOut()` → `window.location.reload()` 死循环；修复为代理在票据校验通过后直接应答该轮换请求（200 + 续期 `grafana_session_expiry`，Path=/api/ops/grafana、7 天，长路径在 `document.cookie` 中优先于旧根路径 Cookie）；重建 backend 后回归：手动调用 rotate 返回 200 且 `document.cookie` 顺序为 `grafana_session_expiry=1798440572; grafana_session_expiry=1700000000; ...`（新值生效）、过期 Cookie 场景两看板正常渲染无循环、`ops-monitor-verify.mjs` 26/26、`ops-rotate-fix-verify.mjs` PASS。
- **已知限制**：Grafana 11.4 自带 `zh-Hans` 语言包未覆盖时间范围选择器少量文案（`Last 1 hour` / `Refresh` 仍为英文，上游翻译覆盖范围所致），看板标题/图例/面板与平台端文案均为中文；Grafana 默认邮件联系点未配置 SMTP，告警触发时 Grafana 日志会有发送失败告警，不影响平台端告警中心展示。
- **契约文档与本地环境收尾（12-21）**：`docs/openapi-all.json` 补 `GET /api/platform/ops/status`、`GET /api/platform/ops/alerts`、`POST/DELETE /api/platform/ops/embed-ticket`（3 路径 4 操作，路径 180→183；schema 261→269；`/api/ops/**` 为 iframe 内部代理不入公共契约），引用校验无悬空，并同步 Apifox（`endpointFailed=0`、`schemaFailed=0`）；本机新增本地 `.env`（gitignored，不提交）固定 `WEB_PORT=15173`/`MERCHANT_PORT=15174`/`PLATFORM_PORT=15175`/`AOLO_OPS_GRAFANA_ROOT_URL=http://localhost:15175/api/ops/grafana/`，之后直接 `docker compose up -d` 即可（仓库默认仍为 5173/5174/5175）。
