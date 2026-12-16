# 方案 B：最小微服务化（通知推送服务独立化）

> 2026-12-16｜实施人：Trae｜状态：**已完成本机跨进程验证 + Docker 真栈重建验收（5 镜像：backend/notify/web/merchant/platform）**。
> 相关：`docs/t1216-ux-design.md` §2（WebSocket 协议）、`docs/perf-report.md`（压测基线）。

## 1. 目标与边界

- 目标：在不动前端、不改接口与消息协议、尽量不动业务代码的前提下，用**绞杀者模式（Strangler Fig）**做第一次服务拆分，验证“可独立部署 + 可水平扩展 + 事件解耦”的架构路径。
- 拆分对象：**通知 WebSocket 推送通道** → 新服务 `aolo-notify-service`（`aolo-backend/aolo-notify-service`，端口 8083）。
- 不拆：商品、交易、资金、账户、鉴权仍由原模块化单体 `aolo-admin`（端口 8082）承载；通知的落库、列表、未读数、已读/全部已读 REST 接口仍留在单体。
- 不动：前端三端代码零改动（WS URL 仍为 `/api/ws/notify?token=`，消息帧格式不变）。

## 2. 为什么先拆通知推送

1. **有状态**：WS 会话在进程内存里，是单体里唯一不能多实例的水平扩展瓶颈；重启单体即断所有长连接。
2. **边界清晰**：推送只需要「收件箱 key + 未读数 + 通知内容」，不参与任何业务写事务。
3. **收益直接**：notify 服务无业务写入、可独立扩缩容/重启；单体变为无状态（只保留 REST + 定时任务，可后续多实例化）。
4. **风险最小**：拆分只涉及通知产出后的“最后一跳”，失败可降级（前端仍保留 60s 轮询兜底与 `onopen` 校准）。

## 3. 架构对比

**拆分前（T-1216-02）**
```
三端 Nginx ── /api/**（含 /api/ws/）──▶ aolo-admin 单体 :8082
                                          ├─ REST 业务
                                          ├─ NotificationService 落库
                                          └─ NotificationPushListener → 进程内 WebSocket 会话
```

**拆分后（方案 B）**
```
                    ┌─ /api/ws/  ─────────▶ aolo-notify-service :8083（WS 订阅 Redis 频道）
三端 Nginx（边缘网关）┤                          ├─ 握手鉴权（Sa-Token 共享 Redis 会话）
                    └─ 其余 /api/ ───────▶ aolo-admin 单体 :8082（REST 业务）
                                               └─ 通知落库提交后 publish → Redis Pub/Sub 频道 aolo:notify:push
                                                                          │
                                    ┌─────────────────────────────────────┴─────────────────────┐
                                    ▼                                                           ▼
                         notify 实例 A（本地 WS 会话）                                 notify 实例 B（本地 WS 会话）
```

- 事件载荷（Redis 频道 `aolo:notify:push`）：`{"receiverType","receiverId","unreadCount","notification":{...同 REST Notification...}}`。
- notify 输出帧（与拆分前完全一致）：`{"type":"notification","unreadCount":n,"notification":{...}}`；`ping` → `pong`；无/错 token `close(4401)`。
- 多实例：所有 notify 实例订阅同一频道，各自只推给本实例持有的会话；任一实例在线即可收到（客户端可经 Nginx 轮询/任意实例接入）。

## 4. 代码与配置改动

**新增模块 `aolo-backend/aolo-notify-service`**
- `AoloNotifyApplication`：3 个 Sa-Token `StpLogic`（member/merchant/platform）。
- `ws/NotificationWebSocketHandler`：`/api/ws/notify` 握手鉴权（依次校验三端 token；商家按 `merchant_user JOIN merchant` 只读校验 `NORMAL + APPROVED + deleted=0`，归到 `MERCHANT:{merchantId}` 共享收件箱）、会话管理、`push`、ping/pong、4401。
- `ws/NotificationWebSocketConfig`：注册 `/api/ws/notify`。
- `push/NotificationPushSubscriber` + `config/RedisSubscriberConfig`：订阅 `aolo:notify:push` 并转为前端帧下发。
- `application*.yml`：端口 8083、Sa-Token（共享 Redis 会话）、MySQL 只读查询（独立 Hikari 池 4 连接）、actuator health。
- 依赖：`spring-boot-starter-websocket`、`spring-boot-starter-data-redis`、`spring-boot-starter-jdbc`、`spring-boot-starter-actuator`、`sa-token-spring-boot3-starter`、`sa-token-redis-jackson`、`mysql-connector-j`。

**单体 `aolo-trade`**
- 删除 `notification/ws/*` 与 `notification/service/NotificationPushListener`；移除 `spring-boot-starter-websocket` 依赖。
- 新增 `notification/service/NotificationPushPublisher`：`@TransactionalEventListener(AFTER_COMMIT, fallbackExecution=true)` 计算未读数后 `StringRedisTemplate.convertAndSend("aolo:notify:push", payload)`；`NotificationService` 的落库与事件不变。

**路由与部署**
- Nginx（`docker/nginx/frontend.conf`）：`location /api/ws/ { proxy_pass http://notify:8083; Upgrade/Connection/3600s }`；其余 `/api/` 仍 → `backend:8082`。
- `docker-compose.yml`：新增 `notify` 服务（`docker/notify.Dockerfile`，8083，actuator healthcheck，`${NOTIFY_PORT:-8083}`）；三端 `depends_on: notify healthy`（Nginx 启动需能解析 `notify`）。
- `docker/notify.Dockerfile`：复用后端 Maven 多模块构建上下文，产出 `aolo-notify-service` 镜像。
- 三端 `vite.config.ts`：新增 `/api/ws` → `ws://127.0.0.1:8083`（dev 代理）；`scripts/start-local.ps1` 同时启动 8082 与 8083；`docker/env.example` 增 `NOTIFY_PORT`。
- CI（`.github/workflows/ci.yml`）api job：额外启动 notify jar（8083）并等待 `/actuator/health`；`sla-ws.mjs` 传 `AOLO_WS_BASE_URL=http://127.0.0.1:8083`（直连单体时 WS 不在 8082）。
- `tests/api/sla-ws.mjs`：支持 `AOLO_WS_BASE_URL`；经 Nginx（如 `AOLO_BASE_URL=http://localhost:5173`）时同源默认可用。

## 5. 设计决策与权衡

| 决策 | 选择 | 理由 |
|---|---|---|
| 数据库 | 共享 MySQL（不拆库），notify 仅只读 2 张表 | 最小改动；服务边界先在“进程/连接”层验证，按域分库留到 Phase 2 |
| 通知 REST | 仍留单体 | 列表/已读依赖 RBAC 与商家访问校验逻辑，迁移收益低、改动大 |
| 事件总线 | 复用 Redis Pub/Sub | 零新中间件；消息可丢（客户端有轮询兜底 + 重连校准），无需持久化队列 |
| 网关 | 复用前端 Nginx 按路径路由 | 不引入新依赖与端口变更；后续可平滑替换为 Spring Cloud Gateway/Kong |
| 会话鉴权 | Sa-Token 共享 Redis（三套 StpLogic + `getLoginIdByToken`） | 与单体同一登录态，无需新签发/网关鉴权 |
| 商家校验 | notify 内 JDBC 只读 `merchant_user`/`merchant` | 与 `MerchantAccessService.requireActive` 同口径（NORMAL/APPROVED/未删除），避免跨服务同步调用 |

## 6. 本地跨进程验证（2026-12-16，本机 MySQL/Redis）

环境：`aolo-admin` 新 jar（18082）+ `aolo-notify-service` jar（18083，另起 18084 验证多实例）；本机 Redis 8 / MySQL 8；测试前备份、测后还原本机库（`withdrawal_apply=2 / platform_user=1 / SLA 24/48 / order_main=360`）。

| 验证项 | 结果 |
|---|---|
| `mvn -q -DskipTests package`（含新模块） | ✓ |
| `sla-ws.mjs`（REST→18082，WS→18083） | **10/10**：SLA 配置/校验/联动/恢复、审核员 403、WS 4401、三端握手、提现申请→平台推送、驳回→商家推送（跨进程 Sa-Token 会话校验 + Redis Pub/Sub 下发正常） |
| `run.mjs`（18082 只读 38 项） | **38/38** |
| 多实例广播（notify 18083 + 18084，管理员 WS 各连一个） | **通过**：同一提现通知两实例均收到（A 40ms / B 0ms，自请求发出 ~80ms），`unreadCount` 与 `bizNo` 一致 |
| REST 压测（18082，同机另跑 2 个 notify + Docker 栈） | 0 错误：public 402.19 RPS / P95 56.84ms；dashboard 127.7 / 117.82ms；checkout 9.98 / 112.95ms（仅本机冒烟，不作对比基线） |

> **Docker 真栈验收（12-16 下午，重建 5 镜像 `49d3b9c`）**：`run.mjs` 38/38；`funds.mjs` 14/14；`sla-ws.mjs` 经 5173 Nginx（`/api/ws/` → `notify:8083`）**10/10**；真栈 UI 烟测 **5/5**（平台 1440 WS 推送角标 5ms +1、Tabbar 56/55、商家 SLA、买家通知中心 1440/390、console 0）；压测复测与 §7 对比见 `docs/perf-report.md §8`（REST 0 错误，秒杀 54 并发零超卖）；Docker 库已用 `.tmp/backup-docker-pre-planb.sql` 还原。

## 7. 风险与回滚

- 风险：notify 服务不可用 → WS 断开，前端自动重连并降级 60s 轮询（未读数/通知仍可见）；单体 `publish` 失败只记 warn，不影响通知落库与业务事务。
- 回滚：`git revert` 本提交即可恢复单体内置 WS（`/api/ws/` 指回 `backend:8082`）；数据无变更、无需迁移。
- 注意：直连单体 8082 时 `/api/ws/notify` 不再提供服务（需走 Nginx 517x 或 `AOLO_WS_BASE_URL` 指 8083）。

## 8. 后续路线（Phase 2+）

1. **独立网关**：Spring Cloud Gateway（或 Kong）+ 路由/限流/鉴权前置，`/api/ws` → notify，`/api/{domain}` → 各域服务。
2. **按域拆分**：账户（auth/account）、商品（product）、交易（trade：购物车/订单/支付/售后/资金）；接口契约已由 `docs/openapi-all.json` 固定，MyBatis Mapper 边界清晰。
3. **数据拆分**：各服务独立 schema/库，跨域查询改本地冗余/事件同步/API 组合；通知服务接管通知 REST（需把商家访问校验下沉到账户服务）。
4. **可观测性**：notify 暴露连接数/推送量/广播延迟指标并接入 Prometheus/Grafana（当前仅 actuator health）。
