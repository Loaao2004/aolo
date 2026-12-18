# Aolo 单体性能与可观测性报告（方案 A）

> 日期：2026-12-15（首版）；**2026-12-16 Docker 真栈复测见 §7 / §8，方案 B 完成版本机网关链路见 §9；Phase 3.4~3.6 见 §10~§12；2026-12-18 Phase 4.1 网关统一鉴权后 Docker 真栈复测见 §13、Phase 4.2 Nacos 单机注册发现后 Docker 真栈复测见 §14、Phase 4.3 RabbitMQ 通知通道迁移后 Docker 真栈复测见 §15、Phase 4.4 收尾最终复测见 §16**｜环境：本机 dev 栈（非 Docker）：Windows，Java 17，Spring Boot 3.5.16，本机 MySQL 8 + Redis，数据基线 1290 商品 / 2691 SKU / 360 订单 / 73 售后。
> 压测工具：Node 原生 fetch 单进程（`tests/api/load.mjs`、`tests/api/load-seckill.mjs`）；数值为单机循环压测，仅用于同一环境前后对比，不代表生产容量。

## 1. 复跑方式

```powershell
# 基础回归
node tests/api/run.mjs            # 只读 38 项
node tests/api/run.mjs --write    # 写入链路 46 项

# 安全回归（跨端 token、越权、限流、上传魔数）
node tests/api/security.mjs

# 吞吐压测：public / dashboard / checkout
$env:AOLO_LOAD_SCENARIO='public';  node tests/api/load.mjs
$env:AOLO_LOAD_SCENARIO='dashboard'; node tests/api/load.mjs
$env:AOLO_LOAD_SCENARIO='checkout'; node tests/api/load.mjs

# 秒杀并发一致性（创建临时活动 → 并发抢购 → 断言 → 自动取消/删除）
node tests/api/load-seckill.mjs
```

CI（`.github/workflows/ci.yml` 的 `api` job）已包含：只读回归 → 资金回归（`funds.mjs`）→ **售后 SLA 配置与通知 WebSocket 回归（`sla-ws.mjs`）** → 安全回归 → **网关统一鉴权回归（`gateway-auth.mjs`）** → **Nacos 注册发现回归（`nacos-discovery.mjs`）** → **RabbitMQ 通知通道回归（`rabbitmq-notify.mjs`）** → public 冒烟压测（100 请求 / 5 并发 / P95 ≤ 2000ms）。

## 2. 吞吐基线

| 场景 | 请求量 / 并发 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 487.84 | 30.45 | 48.47 | 57.07 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 155.37 | 61.02 | 101.67 | 110.72 | 0 |
| checkout（加购→下单→取消，单笔闭环）冷启动轮 | 10 / 1 | 7.30 | 117.25 | 275.90 | 275.90 | 0 |
| checkout 复跑（JIT/连接池预热后） | 10 / 1 | 9.30 | 91.09 | 105.09 | 105.09 | 0 |

结论：公开目录 98%+ 命中 Redis 缓存（压测期间 `aolo_cache_requests_total{result="hit"}` 332 vs `miss` 5），无持续慢 SQL；Hikari 池 20 连接在 20 并发下 `pending=0`。checkout 首轮 P95 偏高是冷启动（首单类加载 + 连接创建），预热后 P95 105ms。

## 3. 秒杀并发一致性

- 设计：临时活动（库存 5、每人限购 1），9 个买家账号 × 6 请求 = **54 并发**同时抢购。
- 结果：**成功 5 单 = 库存 5**；平台已售 `soldCount=5`、剩余 `remainingStock=0`；订单号 5 个互不重复；单人最多 1 单；49 个失败全部为业务冲突（409：限购 25 + 售罄 24），**零超卖**。
- 性能：54 并发整体 RPS 190.85，P95 205.88ms。
- 清理：脚本自动取消成功订单并删除测试商品/活动（均 code=200）；残留的 CLOSED 测试订单与 CANCELLED 秒杀记录按 §6 SQL 清理。

## 4. 安全回归（9/9 通过）

| 用例 | 结果 |
|---|---|
| 未登录访问平台接口 | HTTP 401 |
| 买家 Token 访问平台接口 | HTTP 401（三套登录态互不通用） |
| 平台 Token 访问买家接口 | HTTP 401 |
| 商家 Token 访问平台接口 | HTTP 401 |
| 员工子账号访问子账号管理 | HTTP 403 |
| 商家 A 删除商家 B 的商品 | 业务 404，商品仍可公开访问 |
| 商家 A 查看商家 B 的订单详情 | 业务 404 |
| 导出接口限流（10 次/分钟） | 前 10 次 200，第 11 次 HTTP 429，带 `Retry-After` |
| 伪造图片上传（文本 + image/png + .png） | 业务 400「文件内容与扩展名不匹配」 |

限流规则（`@RateLimit`，Redis 固定窗口，Redis 异常 fail-open）：
- 登录：60 次/分钟/IP
- 下单：60 次/分钟/Token（`aolo:rl:order-create:*`）
- 秒杀下单：30 次/分钟/Token
- 导出（商家 4 个 + 平台 1 个）：10 次/分钟/Token
- 超限返回 HTTP 429 + `Retry-After`，指标 `aolo_rate_limited_total{rule}`。

上传加固：在原有 5MB 大小、Content-Type、扩展名、每日配额校验之外，新增文件头魔数校验（JPEG `FF D8 FF`、PNG `89 50 4E 47`、WebP `RIFF....WEBP`）。

## 5. 可观测性

- 端点：`GET /actuator/health`、`/actuator/prometheus`、`/actuator/metrics`（`management.endpoints.web.exposure.include` 已配置；生产建议仅内网暴露）。
- 指标（`application="aolo-backend"` 公共标签）：
  - HTTP：`http_server_requests_seconds_{count,bucket}`（已开启 percentile histogram，支持 PromQL `histogram_quantile` 计算 P95/P99）
  - JVM：`jvm_memory_used_bytes`、GC、线程等默认指标
  - 连接池：`hikaricp_connections_{active,pending,max}`
  - 业务：`aolo_order_total`（下单）、`aolo_payment_success_total`（支付成功）、`aolo_after_sale_arbitrate_total{decision}`、`aolo_seckill_order_total{result=success|sold_out|limit|rejected|error}`、`aolo_export_total{type}`、`aolo_cache_requests_total{result=hit|miss}`、`aolo_slow_sql_total`、`aolo_rate_limited_total{rule}`
  - 注：Micrometer/Prometheus 命名会把 `aolo.order.created` 归一为 `aolo_order_total`（`_created` 为 Prometheus 保留后缀）。
- 日志：`TraceIdFilter` 已生成/透传 `X-Trace-Id` 并写入 MDC；慢 SQL（≥500ms）由 `SlowSqlInterceptor` 输出并计数。
- Prometheus + Grafana（Docker Compose 可选 profile，不影响默认栈）：
  ```powershell
  docker compose --profile observability up -d prometheus grafana
  # Prometheus: http://localhost:9090  Grafana: http://localhost:3000 (admin / admin123)
  # 预置数据源 + 两个看板（Grafana → Dashboards → Aolo）
  ```
  - `aolo-overview`「Aolo 后端总览」：单体 HTTP QPS、P95/P99（按 URI）、Top URI、JVM 堆、Hikari、缓存命中率、下单/支付、秒杀结果、慢 SQL、售后仲裁。
  - `aolo-microservices`「Aolo 通知域与网关（方案 B）」：三服务 HTTP QPS / P95 / 状态码（`application=aolo-backend|aolo-notify-service|aolo-gateway`）；网关按路由转发 QPS、按路由/状态码请求数、转发耗时 P95/P99（`aolo_gateway_requests_total{route,status}`、`aolo_gateway_proxy_duration_seconds_bucket{route}`）；通知域 WS 在线收件箱/会话、推送帧/离线推送/握手拒绝（`aolo_ws_*`）、通知 HTTP（按 uri/status）、JVM 堆、Hikari 连接池；网关 JVM 堆。
  - 采集：`docker/observability/prometheus.yml` 三个 job（`aolo-backend:8082`、`aolo-notify:8083`、`aolo-gateway:8081`，scrape 5s）；notify / gateway 已开启 `http.server.requests` 直方图桶、gateway 转发 Timer 开启 `publishPercentileHistogram`，支持 `histogram_quantile` 计算 P95/P99。
  - 实测（12-16）：三 job 全部 up、新看板 12 面板 / 19 条 PromQL 全部有数据、Grafana 正常渲染（`.tmp/observability-dash-check.mjs` 9/9、截图 `.tmp/grafana-aolo-microservices*.png`）。
  - 配置文件：`docker/observability/prometheus.yml`、`docker/observability/grafana/**`。

## 6. 优化结论与清理

- 压测未发现持续瓶颈（缓存命中 98%+、无并发排队、压测期间无新增慢 SQL），因此**不做无依据的索引/池调参**；保留 Hikari 20 连接。
- 唯一一条启动期慢 SQL：`PlatformUserMapper.selectCount` 982ms（应用启动首次连库冷查询），非稳态业务查询。
- 压测/回归产生的测试数据（`request_id` 前缀 `load-ck-` / `load-sk-`）清理 SQL：

```sql
DELETE FROM seckill_record WHERE request_id LIKE 'load-sk-%';
DELETE oi FROM order_item oi JOIN order_main om ON oi.main_order_id = om.id WHERE om.request_id LIKE 'load-%';
DELETE sr FROM stock_reservation sr JOIN order_main om ON sr.main_order_id = om.id WHERE om.request_id LIKE 'load-%';
DELETE os FROM order_sub os JOIN order_main om ON os.main_order_id = om.id WHERE om.request_id LIKE 'load-%';
DELETE FROM order_main WHERE request_id LIKE 'load-%';
```

## 7. 2026-12-16 复测（Docker 真栈：T-1216 重建镜像后）

> 环境：Docker Compose 真栈（12-16 12:49 重建的 backend/web/merchant/platform 镜像，commit `f810c61`），Windows + Docker Desktop，MySQL 8 / Redis 7 容器；数据 = 全量种子 + 12-15 `funds.mjs` 真栈留痕（36 商家 / 1290 商品 / 2691 SKU / 361 订单 / 74 售后）。客户端与服务同机，单进程 Node fetch，仅作同环境前后对比。

| 场景 | 请求量 / 并发 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 442.19 | 30.49 | 46.66 | 56.55 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 170.47 | 59.49 | 105.71 | 120.72 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | 10.33 | 71.58 | 83.77 | 83.77 | 0 |
| checkout 复跑（预热后） | 10 / 1 | 13.95 | 57.49 | 68.33 | 68.33 | 0 |

- 与 12-15 本机 dev 基线同量级（public RPS 487.84→442.19、dashboard 155.37→170.47、checkout 复跑 avg 91.09→57.49ms）；T-1216 新增的 SLA 配置查询与通知 WebSocket 通道未对既有接口造成可见退化（仅 SLA 配置读取与列表 SLA 计算取内存缓存，WS 未连接时零开销）。
- 秒杀并发一致性：9 买家 × 6 请求 = **54 并发**抢 5 件，成功 5 单 = 库存，平台已售 5 / 剩余 0 / 每人限购 1；49 个失败均为 409（限购 25 + 售罄 24），零超卖；RPS 359.48、P95 130.87ms（12-15 单轮样本 190.85 RPS / 205.88ms，同量级波动）。脚本自动取消成功订单并删除临时商品/活动。
- 报告文件：`.tmp/load-public-1216.json`、`.tmp/load-dashboard-1216.json`、`.tmp/load-checkout-1216-cold.json`、`.tmp/load-checkout-1216-warm.json`、`.tmp/load-seckill-1216.json`。测试后 Docker 库已用备份恢复（`.tmp/backup-docker-pre-quality.sql`），压测产生的订单/秒杀记录随恢复清理。

## 8. 2026-12-16 方案 B 复测（通知推送独立服务，Docker 真栈）

> 环境：同一 Docker 真栈，12-16 下午重建 5 镜像（commit `49d3b9c`）：`backend`（单体 8082，不再承载 WS）+ `notify`（通知推送微服务 8083，WebSocket + Redis Pub/Sub）+ 三端前端（Nginx `/api/ws/` → `notify:8083`）。数据同 §7（36 商家 / 1290 商品 / 2691 SKU / 361 订单 / 74 售后）。REST 处理路径未改（单体仅移除内置 WS、改为发布 Redis 事件），以下为拆分后同一环境复测（含两轮采样）。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 399.00 | 37.15 | 58.77 | 74.35 | 0 |
| public | 200 / 20 | 第 2 轮 | 359.69 | 42.25 | 58.70 | 73.06 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 121.56 | 69.09 | 102.27 | 132.89 | 0 |
| dashboard | 100 / 20 | 第 2 轮 | 175.48 | 59.90 | 89.16 | 97.31 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 7.44 | 119.75 | 146.05 | 146.05 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 10.06 | 84.08 | 100.07 | 100.07 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：两次复跑均 **成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），7/7 断言通过；第 1 轮 RPS 213.69 / P95 221.43ms，第 2 轮 RPS 249.49 / P95 177.63ms（§7 单轮样本 359.48 / 130.87ms）。
- 与 §7（拆分前）对比：REST 两轮存在 ±10%~30% 的单机单轮波动（dashboard 121.56~175.48 覆盖 §7 的 170.47；public P95 58.7ms vs §7 的 46.66ms；checkout 复跑 84~100ms vs §7 的 57~68ms），全部 **0 错误**、无功能差异；拆分不改 REST 路径，`notify` 无 WS 连接时无业务负载，差异判定为 Windows/Docker 单机波动，不做调参。
- WS 链路真栈验证（拆分后）：`sla-ws.mjs` 经 5173 Nginx（`/api/ws/` → `notify:8083`）**10/10**（WS 4401、三端握手、提现申请→平台 / 驳回→商家双向推送，`unreadCount` 与 REST 一致）；真栈 UI 烟测 **5/5**（平台 1440 收到提现推送角标 **5ms** 即时 +1、下拉首条为新申请；平台 390 Tabbar 56/55；商家 SLA；买家铃铛 + 通知中心 1440/390 无溢出；三端 console 0）；本机双 notify 实例广播 A 40ms / B 0ms（`docs/plan-b-microservices.md §6`）。
- 报告文件：`.tmp/load-{public,dashboard}-planb*.json`、`.tmp/load-checkout-planb-{cold,warm}.json`、`.tmp/load-seckill-planb*.json`；测试后 Docker 库已用备份 `.tmp/backup-docker-pre-planb.sql` 还原（withdrawal 2 / bill 62 / notification 43 / after_sale 74 / order 361 / platform_user 1 / SLA 24/48）。

## 9. 2026-12-16 方案 B 完成版复测（独立网关 8081 + 通知域 REST 迁入 notify）

### 9.1 本机跨进程验证（非 Docker）

> 环境：`aolo-gateway` 18080 → `aolo-admin` 单体 18082 / `aolo-notify-service` 18083，本机 MySQL 8 + Redis 8，dev profile（`com.aolo: debug` 日志开启）；数据 = 本机库（已还原至 360 订单基线）。仅验证网关链路可用与量级参考，**不与 §7/§8 的 Docker 真栈数值直接对比**。

| 场景 | 请求量 / 并发 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|
| public（CI 冒烟同配置，经网关 18080） | 100 / 5 | 266.18 | 11.30 | 17.54 | 24.94 | 0 |

- 本机功能：`run.mjs` 38/38、`funds.mjs` 14/14、`sla-ws.mjs` 10/10、`security.mjs` 9/9、专项网关验收 28/28（`docs/plan-b-microservices.md §7.1`）。

### 9.2 Docker 真栈复测（6 镜像重建后）

> 环境：Docker Compose 真栈统一重建 6 镜像 `backend` / `notify` / `gateway`（8081，新模块）/ `web` / `merchant` / `platform`，commit `d2c12ed` + 端口 8080→8081 调整（本机 Windows 保留端口段 7981–8080，8080 无法绑定/映射）；三端 Nginx `/api/`、`/uploads/`、`/demo/` → `gateway:8081`，`/api/ws/` 直通 `notify:8083`。数据与 §8 相同（36 商家 / 1290 商品 / 2691 SKU / 361 订单 / 74 售后）。客户端经 **5173 Nginx → gateway → backend/notify** 访问（`AOLO_BASE_URL=http://localhost:5173`），其余环境同 §8。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 320.05 | 41.78 | 70.53 | 82.19 | 0 |
| public | 200 / 20 | 第 2 轮 | 385.20 | 33.97 | 59.07 | 65.69 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 145.22 | 69.76 | 105.41 | 117.71 | 0 |
| dashboard | 100 / 20 | 第 2 轮 | 145.44 | 67.69 | 116.17 | 145.69 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 10.18 | 76.69 | 109.46 | 109.46 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 10.33 | 78.67 | 85.16 | 85.16 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：两次复跑 `passed=true`，均 **成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24）；第 1 轮 RPS 263.45 / P95 192.26ms，第 2 轮 RPS 304.62 / P95 164.14ms。
- 与 §8（通知推送独立、REST 仍由单体直出的 5 镜像栈）对比：public 320.05~385.20 RPS / P95 59.07~70.53ms（§8：399.00 / 359.69 RPS，P95 58.77 / 58.70），dashboard 145.22~145.44 RPS / P95 105.41~116.17ms（§8：121.56 / 175.48，P95 102.27 / 89.16），checkout 复跑 78.67ms（§8：84.08ms），全部 **0 错误**；网关新增一跳本机 HTTP 转发，未观察到超出单机单轮波动（±10%~20%）的可见退化，不做调参。
- 真栈功能验收（同一栈，经 5173）：`run.mjs` 38/38、`funds.mjs` 14/14、`sla-ws.mjs` 10/10（REST 经 Nginx→gateway，WS 经 Nginx `/api/ws/`→notify）、`security.mjs` 9/9、UI 烟测 5/5（平台 1440 WS 推送角标 10→11 **107ms**、平台 390 Tabbar 56/55 + SLA 弹窗 24/48、商家 SLA、买家通知中心 1440/390 无溢出、三端 console 0）；公网隧道 `https://7f2da435.r32.cpolar.top` `/` 与 `/api/public/health` 均 200。
- 指标（压测后实测）：gateway `/actuator/prometheus` 有 `aolo_gateway_requests_total{route="backend",status="200"} 1377`、`{route="notify",status="200"} 70` 等；notify `/actuator/prometheus` 有 `aolo_ws_push_frames_total 3`、`aolo_ws_push_offline_total 14`、`aolo_ws_handshake_rejected_total 2`、空闲时 `aolo_ws_connections 0 / aolo_ws_sessions 0`。
- 测试辅助说明：`.tmp/pw/t1216-realtstack-smoke.mjs` 的辅助 API 基址由 `http://127.0.0.1:8082/api` 改为 `http://localhost:5173/api`（同源经 Nginx→gateway）；原因：通知 REST 已迁入 notify、单体 8082 不再提供，仅测试脚本调整，前端业务代码零改动。
- 报告文件：`.tmp/load-public-planb2-{1,2}.json`、`.tmp/load-dashboard-planb2-{1,2}.json`、`.tmp/load-checkout-planb2-{cold,warm}.json`、`.tmp/load-seckill-planb2-{1,2}.json`；测试后 Docker 库已用备份还原（`.tmp/backup-docker-pre-planb2.sql`：notification 43 / platform_user 1 / withdrawal 2 / bill 62 / after_sale 74 / order_main 361）。
- 可观测性配置：Prometheus 已追加 `aolo-notify`（`notify:8083`）与 `aolo-gateway`（`gateway:8081`）两个 scrape job；指标名 `aolo_gateway_requests_total{route,status}`、`aolo_gateway_proxy_duration_seconds{route}`、`aolo_ws_connections`、`aolo_ws_sessions`、`aolo_ws_push_frames_total`、`aolo_ws_push_offline_total`、`aolo_ws_handshake_rejected_total`。

### 9.3 Docker 真栈双后端实例（方案 C：单体多实例化）功能验收

> 环境：Docker 真栈 `backend` + `backend2`（`--profile scale`，同镜像/环境/`./uploads` 卷）+ `gateway`（`AOLO_GATEWAY_BACKEND_URI=http://backend:8082,http://backend2:8082`），经 5173 Nginx → gateway 访问；数据同 §9.2（测后还原 `.tmp/backup-docker-pre-scale.sql`）。

- 功能：`run.mjs` 38/38、`funds.mjs` 14/14、`sla-ws.mjs` 10/10（含 SLA 配置跨实例即时生效）、`security.mjs` 9/9、UI 烟测 5/5（WS 推送 112ms、console 0）。
- 负载分布（Prometheus 5m increase）：`backend@backend:8082≈81.8` / `backend@backend2:8082≈82.1` / `notify@notify:8083≈13.6`，双后端约 1:1。
- 故障切换：`docker stop aolo-backend2-1` 后经 5173 连发 12 次 `/api/public/health` 12/12 成功，`aolo_gateway_failover_total{route="backend"}=6`。
- 本机双实例（gateway 18080 → backend 18082+18084）同样通过 run 38/38、funds 14/14、sla-ws 10/10，轮询 18082=59 / 18084=62，停 18084 后 12/12 成功且 failover=6；两台后端均输出定时任务「已被其他实例执行，跳过本轮」锁日志。详见 `docs/plan-b-microservices.md §10`（本批未做双实例吞吐压测，后续可选）。

## 10. 2026-12-17 Phase 3.4 商品域独立后复测（Docker 真栈）

> 环境：Docker Compose 真栈重建 `product`（新增 8085）+ `backend` + `gateway` 镜像（`account` 8084 / `notify` 8083 沿用 Phase 3.3 镜像），经 5173 Nginx → gateway 访问（`AOLO_BASE_URL=http://localhost:5173`）；数据基线 36 商家 / 1290 商品 / 2691 SKU / 167 分类 / 361 订单（测后还原 `.tmp/backup-docker-pre-p34-*.sql`）。交易域经 `ProductInternalClient` 调用商品内部 API（库存原子 lock/release + 商品/规格/隐藏分类，只读 5s Redis 短缓存 `aolo:cache:v1:product-client:*`）。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 369.32 | 38.51 | 58.14 | 72.84 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 122.26 | 93.22 | 137.54 | 156.68 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 7.89 | 111.13 | 149.00 | 149.00 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 8.44 | 105.39 | 122.56 | 122.56 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：**成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），RPS 163.25 / P95 310.14ms（测试后取消订单并删除临时活动）。
- 与 §9（方案 B 完成版）对比：public 369.32 RPS / P95 58.14ms（§9：320.05~385.20 RPS / 59.07~70.53ms）、dashboard 122.26 RPS / P95 137.54ms（§9：145.22~145.44 RPS / 105.41~116.17ms），同量级且 **0 错误**；checkout 复跑 P95 122.56ms（§9：85.16ms / §7：68.33ms），增加约 37~54ms，对应加购/下单/取消链路新增的商品域与账户域内部 HTTP 调用（库存 lock/release、商品/规格/隐藏分类查询等；只读商品/规格/隐藏分类已加 Redis 5s 短缓存），仍在单机单轮可解释波动范围，不做额外调参；后续可选优化：订单创建按 SKU 批量内部 API、减少每单重复查询。
- 功能回归（同一栈，经 5173）：`run.mjs` 38/38、`funds.mjs` 14/14、`sla-ws.mjs` 10/10、`security.mjs` 9/9、UI 烟测 5/5、Phase 3.4 专项 32/32；报告文件 `.tmp/p34-local/load-{public,dashboard,checkout}-docker-final*.json`。

## 11. 2026-12-17 Phase 3.5 交易/资金域独立后复测（Docker 真栈）

> 环境：Docker Compose 真栈重建 `trade`（新增 8086：购物车/订单/支付/售后/资金/营销/评价收藏 + 通知 Outbox/定时任务）+ `backend`（admin-bff 只读聚合层）+ `gateway` 镜像（account 8084 / product 8085 / notify 8083 沿用 Phase 3.3/3.4 镜像），经 5173 Nginx → gateway 访问；数据基线 36 商家 / 1290 商品 / 2691 SKU / 167 分类 / 361 订单（测后还原 `.tmp/backup-docker-pre-p35-*.sql`）。交易/资金/营销路径路由到 trade-service，看板/导出由 backend 只读 SQL 聚合，下单/加购链路不变（trade-service → account/product 内部 API）。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 414.37 | 33.83 | 58.26 | 79.63 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 145.92 | 70.71 | 105.10 | 119.53 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 7.58 | 116.41 | 208.42 | 208.42 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 8.99 | 98.30 | 109.67 | 109.67 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：**成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），RPS 193.28 / P95 269.57ms（测试后取消订单并删除临时活动）。
- 与 §10（Phase 3.4）对比：public 414.37 RPS / P95 58.26ms（§10：369.32 / 58.14ms）、dashboard 145.92 RPS / P95 105.10ms（§10：122.26 / 137.54ms）、checkout 复跑 8.99 RPS / avg 98.30ms / P95 109.67ms（§10：8.44 / 105.39ms / 122.56ms），同量级且 **0 错误**；交易域独立部署后 dashboard（看板 SQL 聚合 + 账户内部 API 校验）与 checkout（经 trade-service 串账户/商品内部 API）均未出现额外延迟回退。
- 功能回归（同一栈，经 5173）：`run.mjs` 38/38、`funds.mjs` 14/14、`sla-ws.mjs` 10/10、`security.mjs` 9/9、UI 烟测 5/5、Phase 3.5 专项 31/31；报告文件 `.tmp/p35-local/load-*docker*.json`。

## 12. 2026-12-17 Phase 3.6 数据层收口后复测（Docker 真栈）

> 环境：Docker Compose 真栈在现有库执行 `db/v5_domain_schemas.sql`（三域独立 schema `aolo_account`/`aolo_product`/`aolo_trade` + BFF 只读视图层 `aolo_bff` + 店铺名称快照），重建 `account`/`product`/`trade`/`backend` 镜像并重启 gateway/前端/Prometheus/Grafana，经 5173 Nginx → gateway 访问；数据基线 36 商家 / 1290 商品 / 2691 SKU / 167 分类 / 361 订单 / 433 子订单 / 74 售后（测后还原 `.tmp/backup-docker-post-p36-domains.sql`）。BFF 看板/导出经 `aolo_bff` 只读视图执行（`EXPLAIN` 与直查基表执行计划一致：视图合并、走相同索引）。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 374.38 | 38.80 | 62.64 | 80.51 | 0 |
| public 复跑 | 200 / 20 | 第 2 轮 | 379.07 | 35.56 | 57.99 | 72.83 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 多次复跑区间 | 87.33 ~ 119.72 | 98.31 ~ 124.16 | 154.16 ~ 222.40 | 167.77 ~ 258.02 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 5.76 | 155.70 | 214.39 | 214.39 | 0 |
| checkout 复跑（预热后） | 10 / 1 | 2 轮复跑 | 7.50 ~ 7.73 | 115.31 ~ 115.89 | 149.80 ~ 152.28 | 149.80 ~ 152.28 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：**成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24）。
- 与 §11（Phase 3.5）对比：public 374.38~379.07 RPS / P95 57.99~62.64ms（§11：414.37 / 58.26ms）同量级；dashboard 多次复跑 87.33~119.72 RPS / P95 154.16~222.40ms（§11：145.92 / 105.10ms）、checkout 复跑 7.50~7.73 RPS / avg 115~116ms / P95 149.80~152.28ms（§11：8.99 / 98.30ms / 109.67ms），存在单机单轮抖动；已用 `EXPLAIN` 确认 `aolo_bff` 视图与基表执行计划完全一致（视图合并），无额外索引/扫描回归，且全部 **0 错误**；如需更稳定的压测口径建议后续在专用压测机多次取中位数。
- 功能回归（同一栈，经 5173）：`run.mjs` 38/38、`funds.mjs` 14/14、`sla-ws.mjs` 10/10、`security.mjs` 9/9、UI 烟测 5/5、Phase 3.6 专项 19/19；报告文件 `.tmp/p36-local/load-*docker*.json`。

## 13. 2026-12-18 Phase 4.1 网关统一鉴权后复测（Docker 真栈）

> 环境：Docker Compose 真栈重建 `gateway`（8081，新增 Sa-Token 前置统一鉴权：共享 Redis 会话校验 + 统一 401/503 + 鉴权拒绝指标），`docker compose restart gateway web merchant platform prometheus` 刷新 DNS，经 5173 Nginx → gateway 访问；数据基线 36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知（测后还原 `.tmp/backup-docker-pre-p41-domains.sql`）。公开接口走白名单零 Redis 开销；受保护接口每请求增加 1 次网关侧 Redis 登录态读取（不缓存，登出即时生效）。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 373.56 | 35.23 | 54.31 | 76.49 | 0 |
| public 复跑 | 200 / 20 | 第 2 轮 | 433.72 | 32.76 | 46.39 | 58.98 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 103.13 | 101.71 | 150.29 | 178.16 | 0 |
| dashboard 复跑 | 100 / 20 | 第 2 轮 | 110.98 | 110.25 | 201.48 | 228.76 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 6.57 | 136.61 | 170.64 | 170.64 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 6.91 | 128.55 | 144.42 | 144.42 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：两轮均 **成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），7/7 断言通过；第 1 轮 RPS 122.30 / P95 405.41ms，第 2 轮 RPS 135.03 / P95 350.72ms（较 §12 历史区间 130~310ms 略高，对应 54 并发受保护请求每笔新增一次网关 Redis 校验与单机抖动，仍全部 0 错误）。
- 与 §12（Phase 3.6）对比：public 373.56~433.72 RPS / P95 46.39~54.31ms（§12：374.38~379.07 / 57.99~62.64ms）；dashboard 103.13~110.98 RPS / P95 150.29~201.48ms（§12：87.33~119.72 / 154.16~222.40ms）；checkout 复跑 6.91 RPS / avg 128.55ms / P95 144.42ms（§12：7.50~7.73 / 115.31~115.89ms / 149.80~152.28ms），avg 约 +13ms 与网关新增一次 Redis GET 一致，全部 **0 错误**，未观察到明显劣化，不做额外调参。
- 功能回归（同一栈）：`gateway-auth.mjs` 13/13（经网关 8081）、经 5173 `run` 38/38、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、UI 烟测 5/5；报告文件 `.tmp/gateway-auth-report.json`、`.tmp/p41/load-{public,dashboard,checkout,seckill}*.json`；测后 Docker 分域基线已还原 36/1290/361/74/43、`notify_outbox` NEW=0，Redis FLUSHALL+SAVE。

## 14. 2026-12-18 Phase 4.2 Nacos 单机注册发现后复测（Docker 真栈）

> 环境：Docker Compose 真栈新增 `nacos` 单机（`nacos/nacos-server:v2.4.3` standalone，8848/9848），重建 `gateway` 与 5 个业务服务镜像（`aolo-registry` 自注册 + 网关 Nacos 发现/静态回退），经 5173 Nginx → gateway 访问；数据基线 36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知（测后还原 `.tmp/backup-docker-pre-p42-domains.sql`）。网关请求线程仅读取 volatile 快照池（发现刷新在独立 daemon 线程每 5s 执行，不做每请求 Nacos 调用）；`upstream` 指标标签为发现实例 ip:port。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 318.55 | 40.06 | 65.67 | 89.51 | 0 |
| public 复跑 | 200 / 20 | 第 2 轮 | 404.56 | 34.20 | 63.03 | 81.27 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 109.85 | 101.51 | 187.70 | 217.42 | 0 |
| dashboard 复跑 | 100 / 20 | 第 2 轮 | 141.67 | 74.03 | 116.13 | 146.42 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 7.43 | 118.26 | 152.20 | 152.20 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 7.30 | 123.49 | 159.91 | 159.91 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：两轮均 **成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），7/7 断言通过；第 1 轮 RPS 115.52 / P95 445.80ms，第 2 轮 RPS 149.07 / P95 304.67ms。
- 与 §13（Phase 4.1）对比：public 318.55~404.56 RPS / P95 63.03~65.67ms（§13：373.56~433.72 / 46.39~54.31ms）；dashboard 109.85~141.67 RPS / P95 116.13~187.70ms（§13：103.13~110.98 / 150.29~201.48ms）；checkout 复跑 7.30 RPS / avg 123.49ms / P95 159.91ms（§13：6.91 / 128.55ms / 144.42ms），全部 **0 错误**、同量级单机波动，未观察到发现/回退机制带来的额外转发延迟，不做调参。
- 功能回归（同一栈）：`nacos-discovery.mjs` 5/5（含 Bogus 静态地址临时网关 5/5、`backend2` 多实例发现分流、停 Nacos 静态回退、重启 Nacos 自动恢复）、`gateway-auth.mjs` 13/13、经 5173 `run` 38/38、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、UI 烟测 5/5；报告文件 `.tmp/nacos-discovery-report.json`、`.tmp/p42/*.json`；测后 Docker 分域基线已还原 36/1290/361/74/43、`notify_outbox` NEW=0，Redis FLUSHALL+SAVE。

## 15. 2026-12-18 Phase 4.3 RabbitMQ 通知通道迁移后复测（Docker 真栈）

> 环境：Docker Compose 真栈新增 `rabbitmq` 单机（`rabbitmq:3.13-management-alpine`，AMQP 5672 / 管理台 15672，`rabbitmq-data` 卷），重建 `trade`/`notify` 镜像（Outbox Relay → RabbitMQ + 手动 ACK/重试/DLQ）、`restart web merchant platform prometheus`，经 5173 Nginx → gateway 访问；数据基线 36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知（测后还原 `.tmp/backup-docker-pre-p43-domains.sql`）。通知通道迁移仅影响异步通知投递（业务事务内写 `notify_outbox`，Relay 轮询发布），网关转发请求路径与业务读写链路不变。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 351.67 | 42.18 | 91.08 | 116.44 | 0 |
| public 复跑 | 200 / 20 | 第 2 轮 | 472.47 | 28.81 | 53.78 | 65.81 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 140.72 | 79.33 | 130.76 | 142.44 | 0 |
| dashboard 复跑 | 100 / 20 | 第 2 轮 | 159.92 | 67.61 | 99.56 | 149.07 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 8.19 | 107.45 | 134.40 | 134.40 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 8.86 | 97.93 | 110.79 | 110.79 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：两轮均 **成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），7/7 断言通过；第 1 轮 RPS 140.36 / P95 370.74ms，第 2 轮 RPS 146.25 / P95 342.65ms。
- 与 §14（Phase 4.2）对比：public 351.67~472.47 RPS / P95 53.78~91.08ms（§14：318.55~404.56 / 63.03~65.67ms）；dashboard 140.72~159.92 RPS / P95 99.56~130.76ms（§14：109.85~141.67 / 116.13~187.70ms）；checkout 复跑 8.86 RPS / avg 97.93ms / P95 110.79ms（§14：7.30 / 123.49ms / 159.91ms），全部 **0 错误**、同量级（本轮整体略优，属单机波动），通知通道从 Redis Stream 迁至 RabbitMQ 未对请求路径造成可见影响。
- 功能回归（同一栈）：`rabbitmq-notify.mjs` 5/5（拓扑、Outbox→MQ、幂等、重试→DLQ、队列健康）、`gateway-auth.mjs` 13/13、`nacos-discovery.mjs` 5/5、经 5173 `run` 38/38、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、UI 烟测 5/5；专项：停 notify 队列暂存与重启追赶、RabbitMQ 重启队列持久化与 trade 自动重连、`AOLO_NOTIFY_TRANSPORT=redis-stream` 回退与恢复；报告文件 `.tmp/rabbitmq-notify-report.json`、`.tmp/p43/*.json`；测后 Docker 分域基线已还原 36/1290/361/74/43、`notify_outbox` NEW=0，Redis FLUSHALL+SAVE，RabbitMQ 队列清空。

## 16. 2026-12-18 Phase 4.4 收尾最终复测（Docker 真栈）

> 环境：Docker Compose 真栈 15 容器 + observability（gateway 8081 / backend 8082 / notify 8083 / account 8084 / product 8085 / trade 8086 / web 5173~5175 / mysql / redis / nacos 8848 / rabbitmq 5672+15672 / prometheus 9090 / grafana 3000），网关统一鉴权 + Nacos 发现（5 路由各 1 实例）+ RabbitMQ 通知通道全开；Grafana 看板补齐 Phase 4 面板（18 面板）；经 5173 Nginx → gateway 访问；数据基线 36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知（测后还原 `.tmp/backup-docker-pre-p44-domains.sql`）。本阶段无运行时改动（仅 Grafana 看板 JSON + `rabbitmq-notify.mjs` 队列统计探测加固），与 §15 同一运行栈。

| 场景 | 请求量 / 并发 | 轮次 | RPS | avg (ms) | P95 (ms) | P99 (ms) | 错误 |
|---|---|---|---|---|---|---|---|
| public（健康检查、首页、分类树、商品列表、商品详情） | 200 / 20 | 第 1 轮 | 424.02 | 33.28 | 51.04 | 60.70 | 0 |
| public 复跑 | 200 / 20 | 第 2 轮 | 457.44 | 31.70 | 47.64 | 61.33 | 0 |
| dashboard（平台看板、类目占比、商家看板、商家订单、买家订单） | 100 / 20 | 第 1 轮 | 165.99 | 63.62 | 100.14 | 123.29 | 0 |
| dashboard 复跑 | 100 / 20 | 第 2 轮 | 102.98 | 83.17 | 130.52 | 167.31 | 0 |
| checkout（加购→下单→取消，冷启动轮） | 10 / 1 | — | 7.96 | 109.50 | 162.66 | 162.66 | 0 |
| checkout 复跑（预热后） | 10 / 1 | — | 8.95 | 96.70 | 126.55 | 126.55 | 0 |

- 秒杀并发（54 并发 / 9 买家 × 6 请求 / 库存 5 / 限购 1）：两轮均 **成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），7/7 断言通过；第 1 轮 RPS 194.81 / P95 265.23ms，第 2 轮 RPS 246.84 / P95 167.32ms。
- 与 §15（Phase 4.3）对比：public 424.02~457.44 RPS / P95 47.64~51.04ms（§15：351.67~472.47 / 53.78~91.08ms）；dashboard 102.98~165.99 RPS / P95 100.14~130.52ms（§15：140.72~159.92 / 99.56~130.76ms）；checkout 复跑 8.95 RPS / avg 96.70ms / P95 126.55ms（§15：8.86 / 97.93ms / 110.79ms），全部 **0 错误**、同量级单机波动，Phase 4 收尾未引入运行时变更，无性能劣化。
- 功能回归（同一栈）：`gateway-auth.mjs` 13/13、`nacos-discovery.mjs` 5/5、`rabbitmq-notify.mjs` 5/5（加固后连续 2 次通过）、经 5173 `run` 38/38（1 skipped）、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、UI 烟测 5/5（WS 推送 109ms、三端 console 0）；报告文件 `.tmp/{gateway-auth,nacos-discovery,rabbitmq-notify,api,funds,sla-ws,security}-report.json`、`.tmp/p44/load-*.json`。
- 可观测性：Prometheus 6/6 job 全 up；Grafana 18 面板重载成功，10 条新增 PromQL 经 Grafana 数据源代理全部 `success`；回归期间 5 分钟窗口实测指标均有数据（鉴权拒绝 +24.4、Outbox 已发布 +22.4 / pending=0、MQ consumed inserted +25.4 / duplicate +3.1 / error +12.2、MQ push +25.4、retry +9.2、dlq +3.1、发现实例五路由=1）。
- 还原：Docker 分域基线 36/1290/361/74/43、`notify_outbox` NEW=0；Redis FLUSHALL+SAVE（DBSIZE=0）；RabbitMQ 三队列 ready=0/unacked=0；15 容器 up（核心服务/中间件 healthy），三端 200、`/api/public/health` UP（DB/Redis UP）。
