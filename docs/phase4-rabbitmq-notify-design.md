# Phase 4.3 设计：RabbitMQ 单机消息队列（通知 Outbox Relay → MQ + 幂等消费/重试/DLQ）

> 2026-12-18｜作者：Trae｜状态：**已实施并验收通过（2026-12-18，见 §8 实施与验证记录）；Phase 4.4 收尾最终回归通过 + 队列空闲探测加固（见 `docs/plan-b-microservices.md §20`）**｜前序：Phase 3.1~3.6 域拆分与数据层收口、T-1217/T-1218 三端 V4、Phase 4.1 网关统一鉴权（`c771d85`）、Phase 4.2 Nacos 单机注册发现（`3d4ab1b`）
> 关联：`docs/phase4-nacos-discovery-design.md`、`docs/phase4-gateway-auth-design.md`、`docs/plan-b-microservices.md`（§12 通知 Outbox/Redis Stream、§19 Phase 4.3）、`docs/perf-report.md`

## 1. 目标与非目标

### 1.1 目标

1. Docker 栈新增 **RabbitMQ 单机**（`rabbitmq:3.13-management-alpine`，含管理台 15672，持久化卷 `rabbitmq-data`），作为通知事件通道。
2. **迁移通知 Outbox Relay → RabbitMQ**：trade-service 的 `NotifyOutboxRelay` 仍从 `notify_outbox` 表扫描 `NEW` 记录（同事务写入、Redis 锁防并发、事务提交后立即触发 + 500ms 定时兜底、指数退避最多 10 次 → FAILED 全部保留），成功投递改为发布到 RabbitMQ（发布确认 `publisher-confirm` + `mandatory`），成功标记 `SENT`。
3. **保留 `notify_outbox` 表结构与状态语义不变**（NEW / SENT / FAILED、retry_count、next_retry_at、last_error、sent_at）；数据库 schema/迁移零改动。
4. notify-service 从 RabbitMQ 消费通知事件：**手动 ACK + 幂等落库**（沿用 `aolo_notify.notification` 的 `dedupe_key` 唯一键；唯一键冲突按重复处理并 ACK，不重复推送）+ 后续 WebSocket 推送（仍走 Redis Pub/Sub `aolo:notify:push`，不变）；**消费失败重试**（TTL 重试队列 `aolo.notify.retry`，默认 2s、最多 3 次）+ **死信队列**（`aolo.notify.dlq`，记录重试次数与最后错误，可人工检查/重放）。
5. 保留 `AOLO_NOTIFY_TRANSPORT=redis-stream` **应急回退开关**（trade 与 notify 同时配置，走既有 Redis Stream 链路；dev 默认 `redis-stream`，Docker/CI 默认 `rabbitmq`），便于 RabbitMQ 故障时秒级切回与对比验证。
6. 对外 REST/WS 契约、三端前端、现有通知查询/推送逻辑、数据库/Redis 数据、Phase 4.1 鉴权、Phase 4.2 Nacos 发现全部不变；RabbitMQ **不纳入** trade/notify 的 `/actuator/health`（避免 broker 抖动导致业务服务被判 DOWN，由 RabbitMQ 容器健康检查 + 指标/日志观测）。

### 1.2 非目标（明确不做）

- **不做全站业务事件总线**：只迁移通知 Outbox 事件（`NOTIFICATION_REQUESTED`）到 RabbitMQ，其他业务模块不接 MQ。
- **不删 Redis Stream 代码**：`AOLO_NOTIFY_TRANSPORT=redis-stream` 时可完整回退（同一 `notify_outbox` 表、同一消费幂等逻辑）；默认生产路径为 RabbitMQ。
- **不引入 RabbitMQ 集群 / quorum queue / 延迟插件**：单机 classic durable queue；重试用「TTL 队列 + 死信回主队列」实现，不依赖 `rabbitmq_delayed_message_exchange`。
- **不做自动死信重放**：DLQ 消息保留供排查/人工重放（管理台或管理 API），本次提供手动验证与清理方法。
- **不改 `notification` / `notify_outbox` 表结构与索引**；不改通知 REST/WS 响应字段；不改前端；不改 `aolo:notify:push` Redis Pub/Sub。
- **不新增 Prometheus 抓取 job**（仍 6 个应用 job）；RabbitMQ 管理台/容器健康检查承载 broker 可观测性，应用侧新增 MQ 消费/重试/死信指标随 notify/trade 既有 job 暴露。

## 2. 现状盘点（2026-12-18 实测，Phase 3.2 起）

```
trade-service（8086）
  业务事务内 NotificationService.create() → INSERT notify_outbox(status=NEW, dedupe_key 唯一)
  NotifyOutboxRelay：@Scheduled(500ms) + 事务 afterCommit 立即触发；Redis 锁 aolo:task:notify-outbox-relay
    → XADD aolo:notify:requested {eventId,eventType,payload,createdAt}
    → 成功 UPDATE notify_outbox SET status=SENT；失败 retry_count+1、next_retry_at 指数退避（1/2/4…60s，10 次后 FAILED）
notify-service（8083）
  NotificationEventConsumer：@Scheduled(200ms) 轮询 Redis Stream consumer group aolo-notify
    → 按 dedupe_key INSERT IGNORE 写 aolo_notify.notification → 查未读数 → Redis PUBLISH aolo:notify:push → 通知 WS 推送
    → 失败不 ACK，>30s pending 每 5s XCLAIM 回收到当前实例重试
指标：
  trade  aolo_notify_outbox_pending / aolo_notify_outbox_published_total / aolo_notify_outbox_failed_total
  notify aolo_notify_stream_consumed_total{result} / aolo_notify_stream_push_total{result} / aolo_notify_stream_claimed_total
```

- `notify_outbox`：与业务同库 `aolo_trade`（InnoDB），`uk_event_id`、`uk_outbox_dedupe`、`idx_status_next`；基线 NEW=0。
- `aolo_notify.notification`：`uk_dedupe(dedupe_key)`，`title varchar(100)`、`content varchar(500)`、`type varchar(40)` 等。
- 相关回归：`tests/api/funds.mjs`（通知最终一致断言）、`tests/api/sla-ws.mjs`（提现申请/驳回 → 平台/商家 WS 实时推送、unreadCount 一致）、UI 烟测 B1（平台 WS 角标 +1）。
- Docker：已有 `nacos`（Phase 4.2）、`mysql`、`redis` 等 14 容器；宿主机 5672 / 15672 端口空闲；本地镜像可拉取 `rabbitmq:3.13-management-alpine`（277MB）。

## 3. 方案设计

### 3.1 总体架构

```
┌──────────────────────────── trade-service（8086）────────────────────────────┐
│ 业务事务 ──▶ notify_outbox（NEW，表结构不变）                                    │
│                 │  NotifyOutboxRelay（Redis 锁 + afterCommit 立即 + 500ms 兜底）   │
│                 ├─ transport=rabbitmq（Docker/CI 默认）                          │
│                 │     RabbitTemplate（publisher-confirm=correlated + mandatory） │
│                 │       send aolo.notify.exchange / notify.requested（持久化）     │
│                 │       waitForConfirmsOrDie(5s) → 成功标 SENT；失败走原退避重试    │
│                 └─ transport=redis-stream（dev 默认/应急回退）→ XADD 原逻辑       │
└──────────────────────────────────────────────────────────────────────────────┘
                    ▼ aolo.notify.exchange (direct, durable)
      ┌─────────────────────────────┼───────────────────────────────┐
      ▼ notify.requested            ▼ notify.retry                  ▼ notify.dead（DLX）
 aolo.notify.requested (durable)  aolo.notify.retry (durable)      aolo.notify.dlq (durable)
  x-dead-letter → aolo.notify.dlx  无消费者；消息 expiration=      仅留档/人工重放
       │                           retryDelayMs(2s)；过期后 DLX 回主交换机 notify.requested
       ▼
┌──────────────────────────── notify-service（8083）────────────────────────────┐
│ @RabbitListener(manual ack, prefetch 20) → NotificationEventProcessor（共享）   │
│   解析信封 → INSERT notification（uk_dedupe 幂等；DuplicateKeyException→重复）→ 查未读 → PUBLISH │
│   aolo:notify:push → WS 推送（不变）                                            │
│   · inserted / duplicate / invalid / ignored → ACK                             │
│   · ERROR（落库异常）：retryCount<maxRetries(3) → 发布 notify.retry（retryCount+1，  │
│     expiration=2s）→ ACK；否则发布 aolo.notify.dlx/notify.dead（带重试次数与最后错误）│
│     → ACK；重试/死信发布失败 → 原消息 nack requeue 由 broker 重投                   │
│   · transport=redis-stream 时本监听器不创建，原 NotificationEventConsumer 生效     │
└──────────────────────────────────────────────────────────────────────────────┘
```

- **消息信封**（JSON body，`content_type=application/json`，`delivery_mode=PERSISTENT`）：
  ```json
  {"eventId":"<outbox event_id>","eventType":"NOTIFICATION_REQUESTED","payload":"<NotificationRequestedPayload JSON 字符串>","createdAt":"2026-12-18T15:00:00"}
  ```
  `payload` 与原 Redis Stream 字段 `payload` 完全同构（`receiverType/receiverId/type/title/content/bizType/bizNo/dedupeKey/createTime`）。
- 消息属性/头：`messageId=eventId`；`x-event-id=<eventId>`；`x-retry-count=<已重试次数，默认 0>`；重试/死信附加 `x-last-error`、死信附加 `x-failed-at`。

### 3.2 拓扑与交换机/队列

| 对象 | 类型 | 声明参数 | 说明 |
|---|---|---|---|
| `aolo.notify.exchange` | direct exchange, durable | — | 主发布交换机（新事件与重试返回） |
| `aolo.notify.requested` | queue, durable | `x-dead-letter-exchange=aolo.notify.dlx`、`x-dead-letter-routing-key=notify.dead`；绑定 `notify.requested` → 主交换机 | 正常消费队列；手动 reject 也会进 DLQ |
| `aolo.notify.retry` | queue, durable | `x-dead-letter-exchange=aolo.notify.exchange`、`x-dead-letter-routing-key=notify.requested`；绑定 `notify.retry` → 主交换机；无消费者 | 重试队列：消息级 `expiration=retryDelayMs`（默认 2000ms），到期死信回主交换机 → 主队列重新投递 |
| `aolo.notify.dlx` | direct exchange, durable | — | 死信交换机 |
| `aolo.notify.dlq` | queue, durable | 绑定 `notify.dead` → 死信交换机 | 死信队列：重试耗尽的消息永久留档 |

- 拓扑由 trade-service 与 notify-service 在 `transport=rabbitmq` 时**各自声明同一份 `Declarables`**（Spring `RabbitAdmin` 在首次连接时幂等声明），保证 notify 未启动时生产端也能先把消息路由进主队列（durable queue 暂存）；名称/参数完全一致，避免 `PRECONDITION_FAILED`。
- 使用消息级 `expiration` 而非队列级 `x-message-ttl`，调整 `retry-delay-ms` 不需删除重试队列；重试队列无消费者，消息到期即被 RabbitMQ 死信回主队列。
- 队列/交换机均为 durable，消息 `delivery_mode=2` 持久化；RabbitMQ 容器挂 `rabbitmq-data` 卷，broker 重启后队列与消息保留。

### 3.3 生产端（trade-service / `NotifyOutboxRelay`）

- 新增配置 `app.notify.transport`（env `AOLO_NOTIFY_TRANSPORT`，`rabbitmq` | `redis-stream`）：base `application.yml` 默认 `redis-stream`（本地 dev 无需 RabbitMQ），`application-docker.yml` 默认 `rabbitmq`（Docker/CI 主路径）；两个服务必须配置一致（同一 `AOLO_NOTIFY_TRANSPORT` 注入 compose 的 `trade` 与 `notify`）。
- `NotifyOutboxRelay`：扫描/锁/事务触发/退避/标记 `SENT`/`FAILED` 逻辑全部保留；仅 `publish(row)` 按 transport 分派：
  - `rabbitmq`：构造信封 JSON + 持久化消息 → `rabbitTemplate.invoke(ops -> { ops.send(EXCHANGE, ROUTING_KEY, message); ops.waitForConfirmsOrDie(5000); })`；broker nack/超时/未路由（`spring.rabbitmq.template.mandatory=true` + returns）抛异常 → 既有 `markFailed`（`retry_count+1`、指数退避 `next_retry_at`、10 次后 `FAILED`，`last_error` 截断 480 字符）。
  - `redis-stream`：保持原 `XADD aolo:notify:requested`。
- 指标名称不变（`aolo_notify_outbox_pending` / `aolo_notify_outbox_published_total` / `aolo_notify_outbox_failed_total`），描述更新为「成功投递到消息队列（RabbitMQ / Redis Stream）」。
- RabbitMQ 连接参数走 Spring Boot 标准 `spring.rabbitmq.*`（base 默认 `127.0.0.1:5672` / `aolo` / `aolo123456`；compose 传 `RABBITMQ_HOST=rabbitmq`），`publisher-confirm-type: correlated`、`publisher-returns: true`、`template.mandatory: true`。

### 3.4 消费端（notify-service）

- **共享处理器** `NotificationEventProcessor`（新）：把原 `NotificationEventConsumer` 的解析/校验/幂等落库/推送逻辑抽出，入参 `(eventId, eventType, payloadJson, metricPrefix)`，返回 `Outcome`：`INSERTED` / `DUPLICATE` / `INVALID` / `IGNORED`（非 `NOTIFICATION_REQUESTED` 事件）/ `ERROR`（落库或未知异常，带 errorMessage）。
  - 幂等：普通 `INSERT INTO notification (... dedupe_key ...)` + 捕获 `DuplicateKeyException` → `DUPLICATE`（不重复推送）；不使用 `INSERT IGNORE`——避免 `IGNORE` 把字段超长等真实数据错误降级为 warning 静默截断，确保落库异常可被识别为 `ERROR` 进入重试/DLQ，并发重复由 `uk_dedupe` 唯一键兜底；仅 `INSERTED` 才查未读数并 `PUBLISH aolo:notify:push`（WS 推送链路完全不变）。
  - 指标：`${metricPrefix}.consumed{result=inserted|duplicate|invalid|error}`、`${metricPrefix}.push{result=ok|failed}`；Redis Stream 消费者继续传 `aolo.notify.stream`（原指标名/语义不变），RabbitMQ 消费者传 `aolo.notify.mq`。
- **Redis Stream 消费者**（原 `NotificationEventConsumer` 保留）：加 `@ConditionalOnProperty(name="app.notify.transport", havingValue="redis-stream", matchIfMissing=true)`；逻辑改为调用共享处理器，`ERROR` 不 ACK 保留 pending + XCLAIM 逻辑不变。
- **RabbitMQ 消费者** `RabbitNotificationEventConsumer`（新，`@ConditionalOnProperty(name="app.notify.transport", havingValue="rabbitmq")`）：
  - `@RabbitListener(queues="aolo.notify.requested", containerFactory="notifyRabbitListenerContainerFactory")`；容器工厂 `AcknowledgeMode.MANUAL`、`prefetch=20`、`missingQueuesFatal=false`、单消费者（多实例即竞争消费者，天然水平扩展）。
  - 流程（每条消息手动 `basicAck`）：
    1. 解析信封（失败/missing → 记 `mq.consumed{invalid}` → ACK，避免毒消息循环）。
    2. 调共享处理器：`INSERTED/DUPLICATE/INVALID/IGNORED` → ACK（处理器已记 consumed 指标）。
    3. `ERROR`：
       - 读取头 `x-retry-count`（默认 0）；若 `< max-retries`（默认 3）：发布到 `aolo.notify.exchange` / `notify.retry`（消息级 `expiration=retry-delay-ms` 默认 2000ms，头 `x-retry-count+1`、`x-last-error`），发布确认成功后 ACK 原消息；`aolo.notify.mq.retry` +1；warn 日志（eventId、retry/max、err）。
       - 若 `>= max-retries`：发布到 `aolo.notify.dlx` / `notify.dead`（头保留 `x-retry-count`、`x-event-id`、`x-last-error`、`x-failed-at`），发布确认成功后 ACK 原消息；`aolo.notify.mq.dlq` +1；error 日志。
       - 若重试/死信发布本身失败（broker 异常）：不 ACK，`basicNack(tag, false, true)` 重新入队等待重投（幂等由 dedupe 兜底）。
  - 处理失败次数语义：初始投递 `retryCount=0`；共尝试 `1 + max-retries` 次（默认 4 次），第 4 次仍失败进 DLQ；重试总耗时约 `max-retries × retryDelayMs`（默认约 6s）。
- 配置类 `NotifyRabbitConfig`（`@ConditionalOnProperty(transport=rabbitmq)`）：声明拓扑 `Declarables`、`SimpleRabbitListenerContainerFactory`（手动 ACK）；`NotifyMqProperties`（`app.notify.mq.retry-delay-ms`、`max-retries`、`prefetch`）。trade-service 侧新增 `NotifyRabbitTopologyConfig` 声明同一拓扑（`transport=rabbitmq` 时）。
- **健康检查**：trade/notify `management.health.rabbit.enabled=false`（RabbitMQ 非健康依赖；broker 健康由容器 healthcheck + 管理台/消息积压指标观测，避免连接型健康检查造成服务 DOWN 误判与重启风暴）。

### 3.5 回退开关与开关协同

| 开关值（trade 与 notify 一致） | 生产端 | 消费端 | 默认环境 |
|---|---|---|---|
| `rabbitmq` | RabbitMQ 主交换机（发布确认） | `@RabbitListener` 手动 ACK + 重试/DLQ；stream 消费者不创建 | Docker / CI |
| `redis-stream` | 原 `XADD aolo:notify:requested` | 原 `NotificationEventConsumer`；Rabbit 消费者不创建、拓扑不声明 | 本地 dev（无 RabbitMQ 也可用）/ 应急回退 |

- 切换方式：compose 设 `AOLO_NOTIFY_TRANSPORT=redis-stream` 后重建 `trade`、`notify`（或 `.env` 配置）；两端必须同时切换，避免生产端与消费端通道错位（文档明确；健康检查/日志启动时打印当前 transport）。
- RabbitMQ 波动时（仍为 rabbitmq 模式）：trade Outbox 发布失败自动按原退避重试（最长 10 次后 FAILED）；notify 监听容器自动重连；恢复后继续消费队列中持久化消息（幂等不重复）。

### 3.6 配置与环境变量

| 位置 | 变量/配置 | 默认（dev） | Docker / CI |
|---|---|---|---|
| trade & notify | `AOLO_NOTIFY_TRANSPORT` → `app.notify.transport` | `redis-stream` | `rabbitmq` |
| trade & notify | `RABBITMQ_HOST` → `spring.rabbitmq.host` | `127.0.0.1` | `rabbitmq`（CI：`127.0.0.1`） |
| trade & notify | `RABBITMQ_PORT` | `5672` | `5672` |
| trade & notify | `RABBITMQ_USERNAME` / `RABBITMQ_PASSWORD` | `aolo` / `aolo123456` | 同左（CI 密码 `123456`） |
| trade & notify | `RABBITMQ_VHOST` | `/` | `/` |
| notify | `AOLO_NOTIFY_MQ_RETRY_DELAY_MS` → `app.notify.mq.retry-delay-ms` | `2000` | `2000` |
| notify | `AOLO_NOTIFY_MQ_MAX_RETRIES` → `app.notify.mq.max-retries` | `3` | `3` |
| notify | `AOLO_NOTIFY_MQ_PREFETCH` → `app.notify.mq.prefetch` | `20` | `20` |
| RabbitMQ 容器 | `RABBITMQ_DEFAULT_USER` / `RABBITMQ_DEFAULT_PASS` | — | `aolo` / `aolo123456` |
| RabbitMQ 宿主端口 | `RABBITMQ_PORT` / `RABBITMQ_MANAGEMENT_PORT` | — | `5672` / `15672` |

- Spring Rabbit 公共配置（trade/notify `application.yml`）：`publisher-confirm-type: correlated`、`publisher-returns: true`、`template.mandatory: true`、`management.health.rabbit.enabled: false`；`application-docker.yml` 只覆盖 `app.notify.transport` 默认值。
- 本地 dev 启用 MQ：启动 `docker compose up -d rabbitmq`（暴露 127.0.0.1:5672 / 15672）后，以 `AOLO_NOTIFY_TRANSPORT=rabbitmq` 启动 trade/notify（`scripts/start-local.ps1` 在 transport=rabbitmq 且 5672 不可达时打印提示）。

### 3.7 可观测性与指标

- trade（名称不变）：`aolo_notify_outbox_pending`（gauge, NEW 数）、`aolo_notify_outbox_published_total`、`aolo_notify_outbox_failed_total`。
- notify RabbitMQ 路径（新增）：
  - `aolo_notify_mq_consumed_total{result=inserted|duplicate|invalid|error}`（由共享处理器按 `aolo.notify.mq` 前缀打点；error 为每次失败尝试计数）；
  - `aolo_notify_mq_push_total{result=ok|failed}`；
  - `aolo_notify_mq_retry_total`（进入重试队列次数）；
  - `aolo_notify_mq_dlq_total`（转入死信队列次数）。
- notify Redis Stream 回退路径（保持原样）：`aolo_notify_stream_consumed_total{result}`、`aolo_notify_stream_push_total{result}`、`aolo_notify_stream_claimed_total`。
- 日志：trade Outbox 失败 warning 保留；notify MQ 消费失败/重试/进 DLQ 均有结构化 warn/error 日志（eventId、retryCount、err），不打印 payload 全文；启动时打印当前 transport。
- RabbitMQ：容器 healthcheck `rabbitmq-diagnostics -q ping`；管理台 `http://localhost:15672`（aolo/aolo123456）可查队列深度、消息速率、DLQ 内容与手动重放/清理；Prometheus 仍 6 个应用 job（不新增 scrape job）。

### 3.8 边界与安全

1. 消息内容与既有 Stream 字段一致（同一 `NotificationRequestedPayload`），不额外携带 token/密码等敏感信息；RABBITMQ 首发队列仅内部 Docker 网络可达（管理台/AMQP 端口映射到本机环回由 Docker Desktop 默认绑定 0.0.0.0，演示环境；生产需改密码/网络隔离，文档标注）。
2. 幂等仍由 DB 唯一键保证：broker 至少一次投递、重试队列回投、手动重放 DLQ 均不会产生重复通知或重复 WS 推送（普通 INSERT + 捕获 DuplicateKeyException 判重为 DUPLICATE 直接 ACK、不推送；不用 INSERT IGNORE 以保留数据超长等真实落库错误进入重试/DLQ）。
3. 死信不丢：重试耗尽后显式发布到 DLQ 并带 `x-last-error`/`x-retry-count`/`x-failed-at`；发布失败则原消息 nack requeue，不 ACK。
4. 不改变 `aolo:notify:push` WS 推送与 offline 兜底（60s 轮询）；通知仍为最终一致（本地 RabbitMQ 预期毫秒级）。
5. RabbitMQ 不作为服务健康检查依赖；`AOLO_NOTIFY_TRANSPORT` 两端需成对切换（回退开关）。
6. 不修改通知 Outbox 与 notification 表结构/索引/迁移脚本；历史 Stream 待处理消息在切换 rabbitmq 前应确认 Stream lag=0（本环境 `aolo:notify:requested` 仅系统键、无积压；如线上切换需先排空 Stream）。

### 3.9 需要改动的文件清单

| 文件 | 变更 |
|---|---|
| `aolo-trade/.../notification/NotifyMqConstants.java`（新）与 `aolo-notify-service/.../notification/NotifyMqConstants.java`（新） | 两端各自维护同名同参数的 MQ 交换机/队列/路由键/消息头常量（notify-service 不依赖 aolo-common，避免引入额外模块依赖） |
| `aolo-backend/aolo-trade/pom.xml` | 新增 `org.springframework.amqp:spring-rabbit`（Outbox 生产端模板/消息） |
| `aolo-backend/aolo-trade-service/pom.xml` + `src/main/java/com/aolo/tradeservice/config/NotifyRabbitTopologyConfig.java`（新） | `spring-boot-starter-amqp` + 拓扑声明（`transport=rabbitmq`） |
| `.../aolo-trade/.../NotifyOutboxRelay.java` | 按 `app.notify.transport` 分派 RabbitMQ（确认+持久化）/ Redis Stream；指标描述更新、构造注入 `RabbitTemplate`/`ObjectMapper`/transport；`NotificationService` 注释更新 |
| `aolo-backend/aolo-notify-service/pom.xml` | 新增 `spring-boot-starter-amqp` |
| `.../notify/notification/NotificationEventProcessor.java`（新） | 共享解析/校验/幂等落库/推送逻辑 + `${prefix}.consumed/push` 指标 |
| `.../notify/notification/NotificationEventConsumer.java` | 改为调用共享处理器 + 条件仅 `redis-stream` 生效（保留常量/XCLAIM） |
| `.../notify/notification/RabbitNotificationEventConsumer.java`（新） | RabbitMQ 手动 ACK 消费者（幂等/重试/DLQ/发布确认） |
| `.../notify/config/NotifyMqProperties.java`（新）+ `NotifyRabbitConfig.java`（新） | `app.notify.mq.*` 配置、拓扑声明、手动 ACK 监听容器工厂 |
| `aolo-trade-service`/`aolo-notify-service` 的 `application.yml` / `application-docker.yml` | `spring.rabbitmq.*`（confirm/returns/mandatory）、`app.notify.transport`（dev `redis-stream` / docker `rabbitmq`）、notify `app.notify.mq.*`、`management.health.rabbit.enabled=false` |
| `docker-compose.yml` | 新增 `rabbitmq` 服务（`rabbitmq:3.13-management-alpine`，5672/15672，`rabbitmq-data` 卷，`rabbitmq-diagnostics -q ping` 健康检查）；trade/notify env 增 `AOLO_NOTIFY_TRANSPORT` + `RABBITMQ_*`；volumes 增 `rabbitmq-data` |
| `docker/env.example` | RabbitMQ 账号/端口/`AOLO_NOTIFY_TRANSPORT` 说明 |
| `scripts/start-local.ps1` | `AOLO_NOTIFY_TRANSPORT=rabbitmq` 且 127.0.0.1:5672 不可达时提示 |
| `.github/workflows/ci.yml` | `api` job 新增 `rabbitmq` service（5672/15672 + healthcheck）；trade/notify 启动步骤增 transport/Rabbit env；新增 `Run RabbitMQ notify suite`（`tests/api/rabbitmq-notify.mjs`） |
| `tests/api/rabbitmq-notify.mjs`（新） | RabbitMQ 通知链路 e2e（拓扑、Outbox→MQ、幂等、重试→DLQ、指标/队列） |
| `docs/phase4-rabbitmq-notify-design.md`（本文） | 设计+验收 |
| `docs/plan-b-microservices.md` / `docs/perf-report.md` / `README.md` | 实施后补 §19 / §15 / 架构与配置说明 |

> 不改：三端前端、`docs/openapi-all.json`、SQL/DB/迁移脚本、通知 REST/WS 响应、`aolo:notify:push`、Phase 4.1 鉴权、Phase 4.2 Nacos 发现、其他服务与网关。

## 4. 实施步骤

1. `aolo-common` 常量 + trade/notify pom 依赖。
2. trade 生产端：`NotifyRabbitTopologyConfig`、`NotifyOutboxRelay` 分派与 yml 配置。
3. notify 消费端：共享 `NotificationEventProcessor`、Stream 消费者条件化、Rabbit 消费者 + `NotifyRabbitConfig`/`NotifyMqProperties` + yml。
4. compose 新增 `rabbitmq` 与 env；`docker/env.example`；`scripts/start-local.ps1`；CI service/env/步骤；`tests/api/rabbitmq-notify.mjs`。
5. 构建与验证：`mvn -q -DskipTests package` → 备份 Docker 分域基线 → `docker compose up -d rabbitmq` → 重建 trade/notify 镜像 → `docker compose up -d --build trade notify`（或 up -d）+ `restart gateway web merchant platform prometheus` → 专项脚本 + 宕机追赶/持久化/回退开关 + 既有回归 + UI 烟测 + 秒杀/压测 → 还原 DB/Redis、清理测试队列。
6. 文档与收尾：更新设计验收记录、`plan-b §19`、`perf-report §15`、`README`、四份本地 readme；提交推送 `main`（排除三端 `components.d.ts`、`.miora`、四份 readme、本地 dev 配置）。

## 5. 验证方案与门禁

### 5.1 构建与静态检查

- `mvn -pl aolo-trade,aolo-trade-service,aolo-notify-service,aolo-common -am test` / 全量 `mvn -DskipTests package` 通过；`node scripts/check-module-boundaries.mjs` 0 违规（`aolo-common` 常量无跨模块引用；trade 仅允许 common；notify-service 仅 allow common）。

### 5.2 e2e 脚本 `tests/api/rabbitmq-notify.mjs`（Docker/CI 通用）

环境变量：`AOLO_BASE_URL`（默认 `http://127.0.0.1:8081`）、`AOLO_NOTIFY_ORIGIN`（默认 `http://127.0.0.1:8083`，读 notify 指标）、`AOLO_TRADE_ORIGIN`（默认 `http://127.0.0.1:8086`，读 trade 指标）、`AOLO_RABBITMQ_MGMT_URL`（默认 `http://127.0.0.1:15672`）、`AOLO_RABBITMQ_USER`/`AOLO_RABBITMQ_PASS`（默认 `aolo`/`aolo123456`）、`AOLO_RABBITMQ_REPORT`（默认 `.tmp/rabbitmq-notify-report.json`）。

1. **管理台/拓扑**：RabbitMQ management `/api/overview` 200；队列 `aolo.notify.requested`/`aolo.notify.retry`/`aolo.notify.dlq` 存在且 durable，交换机 `aolo.notify.exchange`/`aolo.notify.dlx` 存在 direct+durable。
2. **Outbox → RabbitMQ 端到端**：记录 trade `aolo_notify_outbox_published_total` 与 notify `aolo_notify_mq_consumed_total{result="inserted"}` 及平台未读；以 `merchant01` 发起小额提现申请（与 `sla-ws.mjs` 同接口，生成本地通知事件）→ 轮询平台通知列表/未读出现 `WITHDRAW_APPLY`；随后由平台驳回（生成商家 `WITHDRAW_REJECTED`）；断言两事件均经 MQ 消费（`mq.consumed{inserted}` 至少 +2、`outbox.published` 增加、`aolo.notify.requested` 队列 `message_stats.ack` 增长、队列 ready/unacked 回 0、`aolo_notify_outbox_pending` 回 0）（注：脚本会写入提现/通知数据，Docker 验收后按备份还原；CI 使用临时库）。
3. **幂等消费**：直接经管理台 publish 一条合法信封到 `aolo.notify.exchange` / `notify.requested`（`receiverType=MEMBER, receiverId=buyer01 id, dedupeKey=MQ-TEST-<runId>`）→ 轮询买家通知列表出现 1 条；再发布同一 `dedupeKey` 的重复信封 → 等待后该 `bizNo` 仍仅 1 条，`aolo_notify_mq_consumed_total{result="duplicate"}` 增加 ≥1；队列归零、pending=0。
4. **重试 → DLQ**：发布一条必失败消息（合法信封 + `title` 长度 150 > varchar(100)，DB 严格模式每次 INSERT 失败）：断言 `aolo_notify_mq_consumed_total{result="error"}` 增加（≥4 次尝试）、`aolo_notify_mq_retry_total` 增加 3、约 6s 后 `aolo_notify_mq_dlq_total` 增加 1；管理台确认 `aolo.notify.dlq` 出现该 `x-event-id` 消息，headers 含 `x-retry-count=3` 与非空 `x-last-error`；随后调用管理台清空 DLQ 与本脚本测试消息，重试队列为空、主队列 ready/unacked=0。
5. **队列健康**：结束前断言 `aolo.notify.requested`/`aolo.notify.retry` 无积压（ready=0、unacked=0），DLQ 已清理，report 写入 `.tmp/rabbitmq-notify-report.json`。

> 试跑/本地执行注意：脚本会创建提现/通知记录；Docker 真栈验收后还原 `.tmp/backup-docker-pre-p43-domains.sql` 并清 Redis，DLQ 测试消息由脚本清理。

### 5.3 Docker 真栈专项验证（实操项）

- **栈与健康**：`docker compose up -d rabbitmq` → `aolo-rabbitmq-1` healthy（`rabbitmq-diagnostics -q ping`）；重建 trade/notify 镜像并 `up -d` + `restart gateway web merchant platform prometheus`；14+1 容器（含 rabbitmq）up/healthy；RabbitMQ 管理台 `http://127.0.0.1:15672` 登录 200。
- **主链路**：trade/notify 日志显示 transport=rabbitmq；`rabbitmq-notify.mjs` 全绿；`sla-ws.mjs` 10/10（提现申请/驳回 WS 推送，走 MQ）；`funds.mjs` 14/14（通知最终一致）。
- **消费宕机追赶**：`docker compose stop notify` → 通过 API 触发通知事件（如商家提现申请）→ Outbox 标记 SENT、RabbitMQ `aolo.notify.requested` ready=1、`aolo_notify` 通知行数未变；`docker compose start notify` → 消息被消费，通知落库且 REST 可查、WS 推送恢复、pending=0。
- **broker 重启持久化**：停 notify 同时向队列留下 1 条未消费消息 → `docker compose restart rabbitmq` → 等 healthy 后管理台队列仍 ready=1（durable + persistent + 卷）→ 启动 notify 完成消费；trade/notify 自动重连。
- **Redis Stream 应急回退**：`AOLO_NOTIFY_TRANSPORT=redis-stream` 重建 trade+notify（RabbitMQ 仍在）→ 触发事件 → 旧 Stream 消费路径落库/推送正常（`aolo_notify_stream_consumed_total{result="inserted"}` 增长、Rabbit 队列无新增）；随后恢复默认 `rabbitmq` 重建并验证主链路继续可用（可选但按开关语义验证一次）。
- **回归门禁**：`gateway-auth` 13/13、`nacos-discovery` 5/5、`run` 38/38（1 skipped）、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、UI 烟测 5/5、秒杀 54 并发零超卖、压测 public/dashboard/checkout 0 错误（记录 `docs/perf-report.md §15`）、模块边界 0 违规、Prometheus 6 job 全 up；`rabbitmq-notify.mjs` 全绿。
- **还原**：Docker 分域基线 36/1290/361/74/43、`notify_outbox` NEW=0、`aolo_notify.notification` 43；Redis FLUSHALL+SAVE；RabbitMQ 队列无积压/DLQ 清空；`rabbitmq` 与 13 个 aolo 容器（含 nacos）保持运行。

## 6. 风险、回滚与应急

| 风险 | 影响 | 缓解 |
|---|---|---|
| RabbitMQ 不可用/重启 | 通知延迟 | Outbox 发布失败按原退避重试（10 次后 FAILED 留待重放）；notify 监听自动重连；队列 durable + 消息持久化 + `rabbitmq-data` 卷；实测停机/重启后不丢消息；同时可 `AOLO_NOTIFY_TRANSPORT=redis-stream` 双端切回 |
| 重复投递/重放 | 重复通知/重复 WS 推送 | `aolo_notify.notification` 唯一键 `uk_dedupe` + `INSERT IGNORE`；重复返回 DUPLICATE 直接 ACK 不推送；实测重复消息仅 1 条 |
| 毒消息/持续失败 | 无限重试阻塞 | 仅对落库类 ERROR 重试 `max-retries=3` 次后进 DLQ；解析/字段非法消息直接 ACK（invalid 指标）；DLQ 留档可查 |
| 重试/死信发布失败 | 消息丢失 | 不 ACK，`basicNack(requeue=true)` 由 broker 重投；幂等兜底 |
| RabbitMQ 纳入健康检查导致误判 | 服务被重启 | 显式 `management.health.rabbit.enabled=false`，rabbit 仅由容器 healthcheck/管理台/指标观测 |
| 两端开关不一致 | 消息通道错位 | 同一 `AOLO_NOTIFY_TRANSPORT` 环境变量注入 trade 与 notify；文档与启动日志提示；默认 Docker 两端均 rabbitmq |
| 队列参数变更冲突 | 启动声明失败 | 队列名/参数固定并双端一致；重试延迟用消息级 expiration 而非队列 TTL，调参无需重建队列；如改队列名需先删除旧队列（文档说明） |
| 回滚 | — | 首选 `AOLO_NOTIFY_TRANSPORT=redis-stream` 重建 trade/notify（数据表结构与消息协议兼容）；或 `git revert` 本次提交重建 trade/notify；无 DB schema 变更，队列/DLQ 可保留或清理 |

## 7. 后续衔接（不在本次实施）

- **Phase 4.4**：文档/观测/压测/验收收口；可选评估 RabbitMQ Prometheus exporter/管理台指标采集、DLQ 自动重放工具、其它领域事件上 MQ、Nacos 配置中心/鉴权等。

## 8. 实施与验证记录（2026-12-18，已完成）

### 8.1 实施落点

- **生产端**：`aolo-trade/pom.xml` 增 `spring-rabbit`、`aolo-trade-service/pom.xml` 增 `spring-boot-starter-amqp`；新增 `NotifyRabbitTopologyConfig`（`transport=rabbitmq` 时声明主交换机 `aolo.notify.exchange`、主队列 `aolo.notify.requested`（DLX `aolo.notify.dlx`/`notify.dead`）、重试队列 `aolo.notify.retry`（DLX 回主交换机 `notify.requested`）、死信交换机/队列 `aolo.notify.dlx`/`aolo.notify.dlq`，与 notify 侧同名同参数幂等）；`NotifyOutboxRelay` 按 `app.notify.transport`（`@Value("${app.notify.transport:redis-stream}")`）分派：`rabbitmq` 走 JSON 信封 + 持久化消息 + `rabbitTemplate.invoke(send + waitForConfirmsOrDie(5s))`，失败沿用原 `markFailed` 指数退避/10 次 FAILED；`redis-stream` 保留原 XADD 逻辑；指标名不变、描述更新；`NotifyMqConstants` 在 trade/notify 各自维护同名同参数常量（notify-service 不依赖 aolo-common）。
- **消费端**：notify-service pom 增 `spring-boot-starter-amqp`；新增 `NotificationEventProcessor`（从原消费者抽出的共享解析/校验/幂等落库/推送逻辑，指标前缀参数化：stream 保持 `aolo.notify.stream.*`，MQ 用 `aolo.notify.mq.*`）；幂等由 `INSERT IGNORE` 改为普通 `INSERT` + 捕获 `DuplicateKeyException` 判重（首轮联调发现 `INSERT IGNORE` 会把 title 超长降级为 warning 截断插入，导致毒消息无法触发 ERROR/重试/DLQ，已修正并复验）；原 `NotificationEventConsumer` 改为调用共享处理器并 `@ConditionalOnProperty(name="app.notify.transport", havingValue="redis-stream", matchIfMissing=true)`；新增 `NotifyMqProperties`（`app.notify.mq.retry-delay-ms=2000`/`max-retries=3`/`prefetch=20`）、`NotifyRabbitConfig`（拓扑 + 手动 ACK 监听容器工厂 `AcknowledgeMode.MANUAL`、prefetch、missingQueuesFatal=false）、`RabbitNotificationEventConsumer`（`@RabbitListener(queues=aolo.notify.requested)`：插入/重复/非法/忽略直接 ACK；ERROR 时 `x-retry-count<max-retries` 发布到 `aolo.notify.exchange`/`notify.retry`（消息级 expiration=retryDelayMs、`x-retry-count+1`、`x-last-error`）并 ACK，耗尽后发布 `aolo.notify.dlx`/`notify.dead`（`x-retry-count`/`x-last-error`/`x-failed-at`）并 ACK；重试/死信发布失败原消息 `basicNack(requeue=true)`；`aolo.notify.mq.retry`/`dlq` 计数）。
- **配置/部署/CI/测试**：trade/notify `application.yml` 增 `spring.rabbitmq.*`（base `127.0.0.1:5672`/`aolo`/`aolo123456`、`publisher-confirm-type: correlated`、`publisher-returns: true`、`template.mandatory: true`）、`app.notify.transport`（dev `redis-stream` / docker `rabbitmq`）、notify `app.notify.mq.*`、`management.health.rabbit.enabled=false`；`docker-compose.yml` 新增 `rabbitmq` 服务（`rabbitmq:3.13-management-alpine`，5672/15672，`rabbitmq-data` 卷，`rabbitmq-diagnostics -q ping` healthcheck）及 trade/notify env、volumes；`docker/env.example` 增 RabbitMQ 账号/端口/传输开关/重试调优说明；`scripts/start-local.ps1` 增 transport=rabbitmq 且 5672 不可达提示；`.github/workflows/ci.yml` 的 api job 增 `rabbitmq` service、trade/notify 启动 env、`Run RabbitMQ notify suite`（`tests/api/rabbitmq-notify.mjs`）；新增 e2e 脚本 5 项用例。
- **未改**：三端前端、`docs/openapi-all.json`、SQL/DB 表结构与迁移、通知 REST/WS 响应、`aolo:notify:push`、Phase 4.1 鉴权、Phase 4.2 Nacos 发现、其他服务/网关。

### 8.2 验证结果（2026-12-18）

- **构建/静态**：`mvn -q -DskipTests package` 全模块 BUILD SUCCESS；`node scripts/check-module-boundaries.mjs` **0 违规**；`docker compose config --quiet` 通过；`python -c "import yaml; yaml.safe_load(...)"` CI YAML 通过。
- **RabbitMQ 单机**：`docker compose up -d rabbitmq` → `aolo-rabbitmq-1` **healthy**（RabbitMQ **3.13.7**，启动约 10s，管理台 `http://127.0.0.1:15672` 账号 `aolo/aolo123456` `/api/overview` 200）；重建 `trade`/`notify` 镜像并 `docker compose up -d trade notify` + `restart web merchant platform prometheus`；trade 日志 `通知 Outbox 投递传输方式: transport=rabbitmq`，notify 启动连接 `rabbitmq:5672` 并声明拓扑：`aolo.notify.requested`（durable，DLX `aolo.notify.dlx`/DLK `notify.dead`）、`aolo.notify.retry`（durable，DLX `aolo.notify.exchange`/DLK `notify.requested`）、`aolo.notify.dlq`（durable）与 direct durable 交换机 `aolo.notify.exchange`/`aolo.notify.dlx`。
- **e2e 脚本 `tests/api/rabbitmq-notify.mjs`**：**5/5 passed**（报告 `.tmp/rabbitmq-notify-report.json`、`.tmp/p43/rabbitmq-notify-report.json`）：① 管理台/拓扑；② Outbox→MQ 端到端（merchant01 提现申请 + admin 驳回：`mq.inserted` 0→2、`outbox.published` 0→2、`requested` 队列 ack 3→5、`outbox.pending=0`、平台/商家通知落库）；③ 幂等消费（直发合法信封 → buyer01 通知 1 条；重复投递同 dedupeKey → 仍 1 条、`mq.duplicate` 0→1）；④ 重试→DLQ（title 超长毒消息：`error +4`、`retry +3`、`dlq +1`，DLQ 消息 `x-retry-count=3`、`x-last-error=...Data truncation...`、`x-failed-at` 非空）；⑤ 队列健康（主/重试/DLQ 空闲、测试消息已清理）。
- **专项验证**：
  - **消费宕机追赶**：`docker compose stop notify` → API 触发提现申请（applyId=3）→ `notify_outbox` 最新行 `SENT/retry=0`、RabbitMQ `aolo.notify.requested` **ready=1**、`aolo_notify.notification` 保持 **43**；`docker compose start notify`（healthy）→ 队列 ready=0、通知 **43→44**（`WITHDRAW_APPLY`）、`outbox NEW=0`。
  - **broker 重启持久化**：停 notify 后触发驳回+新申请 2 条事件（队列 ready=2）→ `docker compose restart rabbitmq`（恢复 healthy、管理台 200）→ 队列仍 **ready=2**（durable 队列 + persistent 消息 + `rabbitmq-data` 卷）；启动 notify → 队列 0、通知 **44→46**；再触发事件验证 trade 自动重连 `rabbitmq:5672` 成功发布（通知 46→47、`outbox NEW=0`、队列 0）。
  - **Redis Stream 应急回退**：`AOLO_NOTIFY_TRANSPORT=redis-stream` 重建 trade/notify（日志 `transport=redis-stream`、notify 无 Rabbit 连接）→ 触发提现申请后通知 47→48、`aolo_notify_stream_consumed_total{result="inserted"}=1`、RabbitMQ 队列 0、Redis Stream `XLEN=1`；恢复默认 `rabbitmq` 重建后触发驳回 → 通知 48→49、`aolo_notify_mq_consumed_total{result="inserted"}=1`、`aolo_notify_mq_push_total{result="ok"}=1`、队列 0。
- **既有回归（同栈，经 5173 / 网关）**：`gateway-auth.mjs` **13/13**、`nacos-discovery.mjs` **5/5**、`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**（提现申请/驳回 WS 推送经 MQ→notify→Redis Pub/Sub）、`security` **9/9**、UI 烟测 **5/5**（WS 推送 111ms、三端 console 0）。
- **秒杀 54 并发**（两轮）：均 **成功 5 = 库存、零超卖**、49 个 409（限购 25 + 售罄 24）、7/7 断言；RPS 140.36 / P95 370.74ms、RPS 146.25 / P95 342.65ms（报告 `.tmp/p43/load-seckill-{1,2}.json`）。
- **压测（0 错误，报告 `.tmp/p43/load-*.json`，详见 `docs/perf-report.md §15`）**：public 200/20 两轮 351.67 / 472.47 RPS、P95 91.08 / 53.78ms；dashboard 100/20 两轮 140.72 / 159.92 RPS、P95 130.76 / 99.56ms；checkout 10/1 冷 8.19 RPS / avg 107.45ms / P95 134.40ms、复跑 8.86 RPS / avg 97.93ms / P95 110.79ms。
- **可观测性**：Prometheus 6 个应用 job 全 `up`；RabbitMQ 容器 healthcheck `healthy`、管理台 200（未新增 scrape job）。
- **还原**：Docker 分域基线 **36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知**、`notify_outbox` NEW=0；Redis `FLUSHALL`+`SAVE`（DBSIZE=0）；RabbitMQ 三队列 ready=0/unacked=0、DLQ 清空；15 容器（13 个 aolo + `nacos` + `rabbitmq`）up/healthy；三端 5173/5174/5175 200、网关 health 200、无 token 401、Nacos 200（5 服务注册实例：trade `172.20.0.16:8086`、notify `172.20.0.8:8083` 等）。
- **CI**：`rabbitmq` service、trade/notify env 与 `Run RabbitMQ notify suite` 已写入 `.github/workflows/ci.yml`。首次推送（`c0d0ab5`）API regression job 在 `Run RabbitMQ notify suite` 失败（3/5：`重试队列应清空，实际 1`、`重试队列仍有消息: 1`）——原因是 RabbitMQ 管理台 `/api/queues` 的 `messages/messages_ready` 来自统计聚合快照（默认 `collect_statistics_interval≈5s`，本地实测发布后 3s+ 仍显示 0、purge 后仍显示 1），测试对「队列空闲」做了即时断言遇到滞后窗口；业务链路与 DLQ 断言（`x-retry-count=3`、`x-last-error`、`x-failed-at`）均正确。已改为 `waitQueueIdle` 轮询等待统计收敛（并在清理后多等一个统计周期复核），本地 Docker 复跑 5/5 通过，推送后复验 CI。
- **Phase 4.4 收尾加固（2026-12-18）**：最终验收首跑本脚本 4/5，仅「队列健康」因 RabbitMQ 管理台统计陈旧快照（`aolo.notify.retry ready=1` 持续 >26s，实际队列与 `/get` 实时探测均为空；`mq.error +4 / retry +3 / dlq +1` 与 DLQ 消息头均正确）偶发误报。已为 `waitQueueIdle` 增加实时探测 `queueHasReadyMessage`（`/api/queues/%2F/{q}/get` + `ackmode=ack_requeue_true`，直接读取队列进程当前消息）：实时有消息即失败，实时为空且统计清零即通过，实时连续为空 8s 而统计仍停留旧值时以实时探测为准放行；本地 Docker 连续 2 次复跑 **5/5** 通过（详见 `docs/plan-b-microservices.md §20.2`）。
