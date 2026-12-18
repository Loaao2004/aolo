# Phase 4.2 设计：Nacos 单机注册发现（服务自注册 + 网关动态发现/静态回退）

> 2026-12-18｜作者：Trae｜状态：**已实施并验收通过（2026-12-18，见 §8 实施与验证记录）；Phase 4.4 收尾最终回归通过（见 `docs/plan-b-microservices.md §20`）**｜前序：Phase 3.1~3.6 域拆分与数据层收口、T-1217/T-1218 三端 V4 全站适配（`f471323`）、Phase 4.1 网关统一鉴权（`c771d85`）
> 关联：`docs/phase4-gateway-auth-design.md`（Phase 4.1）、`docs/plan-b-microservices.md`、`docs/perf-report.md`

## 1. 目标与非目标

### 1.1 目标

1. 在 Docker 栈新增 **Nacos 单机**（standalone，内嵌存储，无外置 MySQL 依赖），作为账户/商品/交易/后端/通知 5 个服务的注册中心。
2. 5 个业务服务启动后**异步自注册**（临时实例 + 心跳），注册失败自动重试且**不阻塞/不阻断服务启动**；Nacos 重启后自动恢复注册。
3. 网关 `aolo-gateway`（8081）从 Nacos 发现各路由健康实例，按请求轮询、连接失败切换；**保留现有 `AOLO_GATEWAY_*_URI` 静态上游作为回退**：发现关闭 / Nacos 不可用 / 无健康实例时自动回退静态地址，不影响转发。
4. 不重写网关代理（仍为 Spring MVC + JDK HttpClient + `UpstreamPool` 轮询/失败切换），**不引入 Spring Cloud Gateway / Spring Cloud Alibaba**，只新增 `nacos-client` 轻量 SDK。
5. 对外行为、契约（`docs/openapi-all.json` 180 路径）、三端前端、数据库/Redis 数据、Phase 4.1 统一鉴权口径全部不变；Nacos 不作为网关/服务的健康检查强依赖（Nacos 挂了业务仍可用）。

### 1.2 非目标（明确不做）

- **不做 Nacos 配置中心**：仅用服务注册/发现（Naming），不迁 `application*.yml` 到 Nacos Config。
- **不引入 Spring Cloud Alibaba / Spring Cloud LoadBalancer**：`spring-cloud-starter-alibaba-nacos-discovery` 会带入 Spring Cloud 版本线与自动负载均衡，与现有自定义网关/固定 Spring Boot 3.5.16 冲突风险大；使用官方 `nacos-client` 直接注册/发现。
- **不把 5 个服务之间的内部 HTTP 调用（`AOLO_ACCOUNT_SERVICE_BASE_URL` / `AOLO_PRODUCT_SERVICE_BASE_URL`）改为 Nacos 发现**：本次只接入网关对外入口的动态发现（保持内部地址静态可回退，范围可控）；后续如有需要再扩展。
- **不注册网关自身**：网关是边缘入口（Nginx 经 Docker DNS 固定连 `gateway:8081`），无上游消费者，注册无收益。
- **不改 Nginx / 三端前端 / 数据库 / Redis / Phase 4.1 鉴权过滤器**；不改业务服务安全层。
- **不启用 Nacos 鉴权/集群**：单机 `NACOS_AUTH_ENABLE=false`（内网 compose 网络），不配置外置 MySQL、不搭集群。
- 不改变现有 Prometheus 6 个应用 job 的抓取目标（Nacos 自身指标不做强制接入）。

## 2. 现状盘点（2026-12-18 实测）

```
三端 Nginx /api/、/uploads/、/demo/ → gateway:8081（Spring MVC 自定义代理）
                                      ├─ 鉴权：GatewayAuthFilter（Phase 4.1，Sa-Token 共享 Redis）
                                      ├─ 路由：GatewayRouter（NOTIFY / ACCOUNT / TRADE / PRODUCT / BACKEND）
                                      └─ 上游：GatewayProxyController + Map<Route, UpstreamPool>
                                                ↑ 当前仅来自静态配置：
          AOLO_GATEWAY_BACKEND_URI  → http://backend:8082
          AOLO_GATEWAY_NOTIFY_URI   → http://notify:8083
          AOLO_GATEWAY_ACCOUNT_URI  → http://account:8084
          AOLO_GATEWAY_PRODUCT_URI  → http://product:8085
          AOLO_GATEWAY_TRADE_URI    → http://trade:8086
                                                │
              ┌────────────┬────────────┬───────┴──────┬──────────────┐
              ▼            ▼            ▼              ▼              ▼
        account:8084  product:8085  trade:8086   backend:8082   notify:8083
        spring.application.name：aolo-account-service / aolo-product-service /
        aolo-trade-service / aolo-backend / aolo-notify-service
```

- 网关 `GatewayProperties` 支持每路由逗号分隔多上游；`UpstreamPool` 构造后不可变（轮询游标 + `host:port` 指标标签）；`GatewayProxyController` 在构造时 build 5 个池。
- 5 个业务服务均以 `java -jar` / Docker 单进程运行（端口 8082~8086），无注册中心依赖。
- Docker 环境：Compose 网络内以服务名互访；Nacos 客户端 2.x 需要 HTTP `8848` 与 gRPC `9848`（= 8848 + 1000）两个端口。
- 本机 Maven 使用腾讯云镜像，`com.alibaba.nacos:nacos-client:2.4.3` 可拉取；Docker 镜像 `nacos/nacos-server:v2.4.3` 经现有 registry mirror 可拉取。

## 3. 方案设计

### 3.1 总体架构

```
┌──────────────────────── Docker Compose 网络（aolo）────────────────────────┐
│                                                                            │
│  web/merchant/platform ──▶ gateway:8081 ── 轮询/故障切换 ──▶ 5 个下游服务     │
│                              │   ▲                          ▲               │
│                   ① 每 5s 拉取健康实例    ② 启动后异步注册/续报（nacos-client）  │
│                              ▼                              │               │
│                        nacos:8848/9848（standalone，内嵌存储）                 │
│                                                                            │
│  回退：Nacos 不可用 / 未发现实例 / discovery 关闭 → 用 AOLO_GATEWAY_*_URI 静态地址 │
└────────────────────────────────────────────────────────────────────────────┘
```

### 3.2 Nacos 单机（docker-compose `nacos` 服务）

- 镜像 `nacos/nacos-server:v2.4.3`，`MODE=standalone`、`PREFER_HOST_MODE=hostname`、`NACOS_AUTH_ENABLE=false`、`JVM_XMS=256m`、`JVM_XMX=512m`、`JVM_XMN=128m`、`TZ=Asia/Shanghai`。
- 端口映射：`${NACOS_PORT:-8848}:8848`（HTTP/OpenAPI/控制台）、`${NACOS_GRPC_PORT:-9848}:9848`（客户端 gRPC；本机进程以 `127.0.0.1:8848` 访问时客户端自动推导 9848）。单机不需要 9849（集群间 gRPC）。
- 数据卷 `nacos-data:/home/nacos/data`（内嵌 Derby，仅持久化 Nacos 元数据；服务实例为临时实例，重建容器后由服务自动重新注册）。
- 健康检查：`curl` 请求 `/nacos/v1/console/health/readiness` 返回 `OK`（以镜像内实际工具为准）。
- **服务不 `depends_on` Nacos**：保证 Nacos 启动慢/故障时业务仍能启动并经静态回退工作；网关的 `depends_on` 也不含 Nacos。

### 3.3 服务自注册（新模块 `aolo-registry`，自动配置）

新增轻量共享模块 `aolo-backend/aolo-registry`（仅依赖 `nacos-client` + Spring Boot 自动配置，不依赖任何 `aolo-*` 业务模块）：

- `NacosRegistryProperties`（`@ConfigurationProperties("aolo.registry.nacos")`）：
  - `enabled`（默认 `false`）、`register-enabled`（默认 `true`）、`server-addr`（默认 `127.0.0.1:8848`）、`namespace`（默认 `public`）、`group`（默认 `DEFAULT_GROUP`）、`username`/`password`（默认空）、`service-name`（留空取 `spring.application.name`）、`ip`（留空自动探测本机非回环 IPv4）、`port`（<=0 取 `server.port`，默认 8080）、`retry-interval`（默认 `5s`）、`re-register-interval`（默认 `15s`）。
- `NacosServiceRegistrar`（`SmartLifecycle`，异步后台线程 `nacos-registrar`）：
  - `start()`：未启用直接跳过；启用则提交后台循环，**不阻塞应用启动**（Web 容器先正常就绪）。
  - 注册：`NacosFactory.createNamingService(props)` → `registerInstance(serviceName, group, instance)`；实例 `ephemeral=true`（临时实例，由 nacos-client 自动心跳）、`healthy=true`、`enabled=true`、`weight=1`、`clusterName=DEFAULT`，元数据含 `app`、`profile`、`startTime`。
  - 失败：捕获日志 warn，`closeClient()` 后按 `retry-interval` 重试，**从不抛出到主流程**；Nacos 不在线时服务启动/健康检查/对外接口不受影响。
  - 续报：已注册后每 `re-register-interval` 幂等再 `registerInstance` 一次（兜底 Nacos 重启/会话断连后自动恢复注册）；续报异常则降级为重试。
  - 停止：`stop()` 中断线程 → `deregisterInstance`（best-effort）→ `shutDown()`。
- `NacosRegistryAutoConfiguration` + `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`：`aolo.registry.nacos.enabled=true` 且 `register-enabled=true` 时装配 `NacosServiceRegistrar`；业务服务零 Java 代码改动，仅在各自 `pom.xml` 增加 `aolo-registry` 依赖。
- 5 个服务（`aolo-account-service` / `aolo-product-service` / `aolo-trade-service` / `aolo-admin` / `aolo-notify-service`）pom 增加 `com.aolo:aolo-registry`。

**服务名（Nacos 注册名 = 现有 `spring.application.name`）**：`aolo-account-service`、`aolo-product-service`、`aolo-trade-service`、`aolo-backend`、`aolo-notify-service`；分组 `DEFAULT_GROUP`，命名空间 `public`。`backend2`（scale profile）复用同一镜像/环境，注册为同服务第二实例，Nacos 发现天然兼容多实例。

### 3.4 网关动态发现与静态回退

网关 `pom.xml` 仅新增 `com.alibaba.nacos:nacos-client`（版本由父 POM 管理），新增 `com.aolo.gateway.discovery` 与代理层小幅改造：

- **`RouteUpstreams`（proxy 包）**：每路由持有 `staticPool`（现有 `AOLO_GATEWAY_*_URI` 构造，不变）与 `volatile discoveredPool`。
  - `current()`：有 Nacos 发现实例 → `discoveredPool`；否则 → `staticPool`（回退）。
  - `updateDiscovered(List<String> uris)`：空列表 → 清空发现池（回退静态）；非空 → 列表无变化时保持原池（不重置轮询游标），变化才替换为新的 `UpstreamPool`。
- **`UpstreamRegistry`（`@Component`）**：按 5 个路由构建 `RouteUpstreams`（使用 `GatewayProperties` 既有静态配置与 fallback，口径不变）；对外 `current(route)` / `updateDiscovered(route, uris)` / `staticPool(route)`。
- **`GatewayProxyController`**：不再自行 build `Map<Route, UpstreamPool>`，每请求按 `upstreamRegistry.current(route)` 取当前快照池（轮询/连接失败切换/超时/响应透传/指标逻辑不变；指标 `upstream` 标签自然变为发现到的 `ip:port` 或静态 `host:port`）。
- **`GatewayDiscoveryProperties`（`@ConfigurationProperties("aolo.gateway.discovery")`）**：
  - `enabled`（默认 `false`；docker profile 默认 `true`）、`server-addr`（默认 `127.0.0.1:8848`；docker `${...:nacos:8848}`）、`namespace`（默认 `public`）、`group`（默认 `DEFAULT_GROUP`）、`username`/`password`（默认空）、`refresh-interval`（默认 `5s`）；
  - 服务名默认值：`account-service=aolo-account-service`、`product-service=aolo-product-service`、`trade-service=aolo-trade-service`、`backend-service=aolo-backend`、`notify-service=aolo-notify-service`。
- **`GatewayNacosDiscovery`（`@Component`，`@ConditionalOnProperty(aolo.gateway.discovery.enabled=true)`）**：
  - 启动后单线程 daemon 调度器每 `refresh-interval` 执行刷新：`NamingService.selectInstances(serviceName, group, true, true)` → 过滤 `healthy && enabled && weight>0`、规范为 `http://ip:port`（IPv6 加方括号）、去重并按字典序排序（稳定顺序）→ `upstreamRegistry.updateDiscovered(route, uris)`。
  - 路由级异常或空列表 → 清空该路由发现池回退静态（不保留陈旧实例），错误状态变化时打 warn，避免刷屏；客户端级异常 → 全路由回退静态并关闭客户端下轮重建。
  - 关闭（`@PreDestroy`）：停调度器 + `shutDown()`。
  - `enabled=false` 时 Bean 不创建，网关行为与 Phase 4.1 完全一致（静态上游）。

**回退语义（明确）**：
| 场景 | 网关路由行为 |
|---|---|
| `discovery.enabled=false`（默认/dev/CI 关闭） | 全量使用 `AOLO_GATEWAY_*_URI` 静态上游（与 Phase 4.1 一致） |
| 启用且 Nacos 正常、服务已注册 | 使用 Nacos 健康实例 `ip:port`（多实例轮询 + 连接失败切换） |
| 启用但 Nacos 暂时不可用/首次未就绪/服务尚未注册 | 该路由回退静态 `AOLO_GATEWAY_*_URI`；恢复后下个刷新周期自动切回发现实例 |
| 某路由 Nacos 无健康实例 | 该路由回退静态；其他路由不受影响 |

### 3.5 可观测性与日志

- 网关新增 Micrometer 指标（随现有 `aolo-gateway` Prometheus job 暴露）：
  - Gauge `aolo_gateway_discovered_instances{route="account|product|trade|backend|notify"}`：当前 Nacos 健康实例数（0 = 正在使用静态回退）。
  - 现有 `aolo_gateway_requests_total{route,upstream,status}` 的 `upstream` 标签在发现模式下为 `ip:port`（可对照 Nacos 实例列表验证确实走发现实例）；静态回退时为 `host:port`。
- 日志（不打印敏感配置）：服务注册成功/失败/注销 `info/warn`（`service`、`instance`、`server`）；网关发现切换/回退 `info`（路由、实例列表/静态回退），路由级异常仅状态变化时 `warn`。
- 健康检查：**不把 Nacos 加入 gateway/服务 `/actuator/health`**（避免 Nacos 抖动导致业务被判 DOWN）；Nacos 自身有 compose healthcheck。Prometheus 仍为现有 6 个应用 job。

### 3.6 配置与环境变量

| 位置 | 变量/配置 | 默认（dev） | Docker（compose） |
|---|---|---|---|
| 5 个业务服务 | `AOLO_REGISTRY_NACOS_ENABLED` | `false`（`application.yml`） | `true` |
| 5 个业务服务 | `AOLO_REGISTRY_NACOS_SERVER_ADDR` | `127.0.0.1:8848` | `nacos:8848` |
| 5 个业务服务 | `AOLO_REGISTRY_NACOS_IP` | 自动探测本机非回环 IPv4 | 自动探测容器 IP（可覆盖） |
| 5 个业务服务 | `AOLO_REGISTRY_NACOS_NAMESPACE` / `_GROUP` | `public` / `DEFAULT_GROUP` | 同左 |
| 网关 | `AOLO_GATEWAY_DISCOVERY_ENABLED` | `false` | `true` |
| 网关 | `AOLO_GATEWAY_DISCOVERY_SERVER_ADDR` | `127.0.0.1:8848` | `nacos:8848` |
| 网关 | `AOLO_GATEWAY_DISCOVERY_REFRESH_INTERVAL` | `5s` | `5s` |
| 网关 | `AOLO_GATEWAY_{BACKEND,NOTIFY,ACCOUNT,PRODUCT,TRADE}_URI` | 既有静态地址（回退用） | 既有静态地址（回退用） |
| compose Nacos | `NACOS_PORT` / `NACOS_GRPC_PORT` | — | `8848` / `9848` |

- 服务 `application.yml` / `application-docker.yml` 增补 `aolo.registry.nacos.*` 说明性配置；各服务 env 在 `docker-compose.yml` 显式传入（backend2 复用 anchor 同步生效）；网关 `application*.yml` 增补 `aolo.gateway.discovery.*`。
- 本地 dev 默认关闭 Nacos（静态上游，零影响）；需要本地验证时先 `docker compose up -d nacos`（暴露 127.0.0.1:8848/9848），再以 `AOLO_REGISTRY_NACOS_ENABLED=true`、`AOLO_GATEWAY_DISCOVERY_ENABLED=true` 启动 6 服务即可（`start-local.ps1` 可选提示）。
- CI：`api` job 增加 `nacos` service 容器（v2.4.3 standalone，8848/9848），各服务/网关步骤开启注册/发现（`127.0.0.1:8848`，服务注册 IP `127.0.0.1`），新增 `Run Nacos discovery suite` 步骤；`backend` build job 不变。
- `docker/env.example` 增加 Nacos 开关/地址说明。

### 3.7 边界与安全

1. 复用 Phase 4.1 鉴权口径：发现只改变网关「转发目标地址选择」，不改变鉴权、路由匹配、请求/响应头处理；被拒 401/503 请求不触达上游。
2. 网关不信任客户端可伪造头；Nacos 实例仅取 `ip/port`，不读取实例 metadata 作路由/鉴权依据。
3. Nacos 控制台/OpenAPI 仅绑定本机默认端口（compose ports），仅在 Docker 网络与宿主机本地可达；生产化需开启 Nacos 鉴权/改内网，本期单机内网演示环境保持 `NACOS_AUTH_ENABLE=false` 并在文档标注。
4. Nacos 不受信为健康判据之外的业务逻辑：服务自身 `/actuator/health`、DB/Redis 依赖不变；仅 `healthy && enabled && weight>0` 的实例被使用。
5. 回退地址回退顺序固定为「发现实例 → 静态」，不合并两者（避免把同一实例重复计入轮询或把废弃静态地址混入）。
6. 不在 Nacos 注册敏感信息；实例 metadata 仅 `app/profile/startTime`。

### 3.8 需要改动的文件清单

| 文件 | 变更 |
|---|---|
| `aolo-backend/pom.xml` | `<modules>` 加 `aolo-registry`；`dependencyManagement` 加 `aolo-registry` 与 `nacos-client`（2.4.3）；property `nacos-client.version` |
| `aolo-backend/aolo-registry/pom.xml` + `src/main/java/com/aolo/registry/*` + `AutoConfiguration.imports`（新模块） | `NacosRegistryProperties`、`NacosServiceRegistrar`、`NacosRegistryAutoConfiguration`、自动配置导入文件；单测 |
| 5 个服务 `pom.xml` | 新增 `com.aolo:aolo-registry` 依赖 |
| 5 个服务 `application.yml` / `application-docker.yml` | 新增 `aolo.registry.nacos` 配置块（enabled/server-addr 等） |
| `aolo-backend/aolo-gateway/pom.xml` | 新增 `com.alibaba.nacos:nacos-client` |
| `.../gateway/discovery/GatewayDiscoveryProperties.java`（新） | 发现配置与服务名映射 |
| `.../gateway/proxy/RouteUpstreams.java`（新） | 静态池 + 发现池 + 回退 |
| `.../gateway/proxy/UpstreamRegistry.java`（新） | 5 路由注册表 |
| `.../gateway/proxy/UpstreamPool.java` | 补 `upstreams()` 只读访问器（比较/测试用） |
| `.../gateway/proxy/GatewayProxyController.java` | 改用 `UpstreamRegistry.current(route)`；其余代理逻辑不变 |
| `.../gateway/discovery/GatewayNacosDiscovery.java`（新） | 定时拉取 Nacos 实例 → 更新注册表 + Gauge 指标 + 降级日志 |
| `.../gateway/AoloGatewayApplication.java` | `@EnableConfigurationProperties` 增 `GatewayDiscoveryProperties` |
| `aolo-gateway/src/test/java/...`（新） | `RouteUpstreamsTest`、`GatewayNacosDiscoveryTest`（实例过滤/URI 规范化/回退切换/轮询保持） |
| `docker-compose.yml` | 新增 `nacos` 服务与 `nacos-data` 卷；5 服务 env 增 `AOLO_REGISTRY_NACOS_*`；gateway env 增 `AOLO_GATEWAY_DISCOVERY_*` |
| `docker/env.example` | Nacos 开关/地址/端口说明 |
| `.github/workflows/ci.yml` | `api` job 增加 `nacos` service；服务/网关 env 开启注册/发现；新增 `Run Nacos discovery suite` |
| `tests/api/nacos-discovery.mjs`（新） | 注册/发现/回退/指标 e2e 回归脚本（见 §5.2） |
| `scripts/start-local.ps1` | 可选：当 `AOLO_REGISTRY_NACOS_ENABLED=true`/`AOLO_GATEWAY_DISCOVERY_ENABLED=true` 时检查 `127.0.0.1:8848` 并提示 |
| `docs/phase4-nacos-discovery-design.md`（本文） | 设计+验收 |
| `docs/plan-b-microservices.md` / `docs/perf-report.md` / `README.md` | 实施后补 §18 / §14 / 架构与配置说明 |

> 不改：三端前端、`docs/openapi-all.json`、SQL/DB、Redis 数据结构、各业务服务安全层与业务代码、`GatewayRouter` 路由规则、Phase 4.1 鉴权过滤器逻辑、Nginx 配置。

## 4. 实施步骤

1. 新增 `aolo-registry` 模块（父 POM + 5 服务 pom + yml 配置块）。
2. 网关 `RouteUpstreams` / `UpstreamRegistry` / `GatewayNacosDiscovery` / 配置与单测；`GatewayProxyController` 改接注册表。
3. `docker-compose.yml` 新增 `nacos` + 环境变量；`docker/env.example`；`scripts/start-local.ps1` 可选提示。
4. `tests/api/nacos-discovery.mjs` + CI `nacos` service 与步骤。
5. 构建与验证：`mvn -q -pl aolo-registry,aolo-gateway -am test` → `mvn -q -DskipTests package` → 备份 Docker 分域基线 → `docker compose up -d nacos` → 重建 5 服务 + gateway 镜像 → `docker compose restart gateway web merchant platform prometheus` → 注册/发现/回退/恢复验证 + 专项脚本 + 既有回归 + UI 烟测 + 秒杀/压测 → 还原 Docker DB/Redis。
6. 文档与收尾：更新 `docs/phase4-nacos-discovery-design.md` 验收记录、`docs/plan-b-microservices.md §18`、`docs/perf-report.md §14`、`README.md`、四份本地 readme 卡片；提交推送 `main`（排除三端 `components.d.ts`、`.miora`、四份 readme、本地 `application-dev.yml`）。

## 5. 验证方案与门禁

### 5.1 单测（`mvn test`）

- `RouteUpstreamsTest`：无发现实例 → 静态池；`updateDiscovered` 非空 → 使用发现池 `ip:port`；发现列表不变不重建池（保持轮询游标）；发现列表变化替换；空列表 → 回退静态；静态列表逗号分隔/回退默认保持既有行为。
- `GatewayNacosDiscoveryTest`：`toUpstreamUris` 过滤不健康/禁用/零权重/非法端口、去重排序、IPv6 括号；服务名映射默认值；刷新成功更新注册表与计数、异常/空回退静态。

### 5.2 e2e 脚本 `tests/api/nacos-discovery.mjs`（Docker/CI 通用）

环境变量：`AOLO_NACOS_URL`（默认 `http://127.0.0.1:8848`）、`AOLO_BASE_URL`（默认 `http://127.0.0.1:8081`）、`AOLO_NACOS_REPORT`（默认 `.tmp/nacos-discovery-report.json`）。

1. Nacos 就绪：`GET /nacos/v1/console/health/readiness` → `OK`。
2. 5 个服务注册：`GET /nacos/v1/ns/instance/list?serviceName=<name>&groupName=DEFAULT_GROUP&namespaceId=public&healthyOnly=true` 对 `aolo-account-service`/`aolo-product-service`/`aolo-trade-service`/`aolo-backend`/`aolo-notify-service` 均返回 `hosts.length >= 1`，host `healthy=true`、`enabled=true`、`port` 对应 8084/8085/8086/8082/8083。
3. 网关发现指标：`GET /actuator/prometheus` 含 `aolo_gateway_discovered_instances{route="..."}`，5 路由均 `>= 1`。
4. 网关经发现实例转发：通过网关访问 5 个路由各 1 个只读接口（backend `/api/public/health`、product `/api/public/home`、account 登录或公开接口、trade `/api/public/banners`、notify `/api/member/notifications` 带买家 token）均 200；随后查询网关指标 `aolo_gateway_requests_total{route="...",upstream="..."}`，断言各路由最新 `upstream` 标签等于 Nacos 返回的 `ip:port`（而非静态主机名 `account:8084` 等），证明实际走了 Nacos 实例。
5. 多实例/回退（可选环境开关，人工/专项验证为主）：见 §5.3。

### 5.3 Docker 真栈专项验证（不写入脚本的实操项）

- **注册**：`docker compose up -d nacos` 后重建/重启 5 服务 + gateway，Nacos 控制台 API 查到 5 服务实例（IP 为容器 IP，端口 8082~8086，healthy）；服务日志出现 `Nacos 注册成功`。
- **发现**：网关日志 `路由 xxx 使用 Nacos 实例 [http://...:port]`；Prometheus/Grafana 网关面板指标含发现实例标签。
- **发现优先于静态**：启动一个临时网关容器（同一镜像、同一网络、映射 18081），把 `AOLO_GATEWAY_*_URI` 全设为不可达静态地址（如 `http://127.0.0.1:1`）但保持 `AOLO_GATEWAY_DISCOVERY_ENABLED=true`，验证经 18081 请求仍 200（证明路由来自 Nacos 而非静态地址）；测后删除临时容器。
- **静态回退**：`docker compose stop nacos`（或重启网关时 Nacos 停止）→ 经 5173/网关请求 `/api/public/health`、`/api/public/home`、登录等仍 200（静态回退生效），指标 `aolo_gateway_discovered_instances=0`。
- **恢复**：`docker compose start nacos` → 等待服务续报/重注册，Nacos 实例恢复、网关发现计数恢复 `>=1`（日志再次出现使用 Nacos 实例）。
- **服务启动不依赖 Nacos**：Nacos 停止时重启某个服务（如 `docker compose restart notify`），服务仍 healthy（仅注册重试日志），网关经静态回退可正常转发通知接口。
- **回归门禁**：同 Phase 4.1——`nacos-discovery.mjs` 全绿；经 5173 `run` 38/38（1 skipped）、`funds` 14/14、`sla-ws` 10/10、`security` 9/9；网关鉴权 `gateway-auth.mjs` 13/13（经 8081）；UI 烟测 5/5；秒杀 54 并发零超卖；压测 public/dashboard/checkout 0 错误（记录 `docs/perf-report.md §14`）；`node scripts/check-module-boundaries.mjs` 0 违规；Prometheus 6 job 全 up。
- **还原**：测后 Docker 分域基线还原 36/1290/361/74/43、`notify_outbox` NEW=0，Redis `FLUSHALL+SAVE`；`nacos` 与 13 个 aolo 容器保持运行。

## 6. 风险、回滚与应急

| 风险 | 影响 | 缓解 |
|---|---|---|
| Nacos 未就绪/宕机 | 服务注册失败或发现为空 | 注册异步重试不阻塞；网关发现为空/异常自动回退 `AOLO_GATEWAY_*_URI` 静态上游；服务健康检查不依赖 Nacos；实测停 Nacos 全链路仍可用 |
| Nacos 客户端与 Spring Boot 3.5 依赖冲突（jackson/netty/guava） | 启动失败 | 使用 `nacos-client`（不引 Spring Cloud），依赖由 Boot BOM 对齐；构建 + 6 服务真栈启动验证；不兼容可单独在 `aolo-registry`/gateway 管理版本 |
| 发现实例为容器 IP 变化/陈旧 | 转发 502 | 临时实例心跳剔除 + 网关每 5s 刷新快照；连接失败自动切换下一实例；异常即回退静态 |
| 网关刷新阻塞 | 转发延迟 | 刷新在独立 daemon 单线程，`selectInstances` 读客户端本地缓存（subscribe），不在请求线程做 Nacos 调用；每请求仅 volatile 快照读取 |
| 服务注册 IP 选了错误网卡（多网卡/本机） | 网关连不上 | 自动探测优先 hostname/非回环 IPv4；支持 `AOLO_REGISTRY_NACOS_IP` 覆盖；Docker 容器内 hostname 解析为容器 IP（验证） |
| Nacos 控制台无鉴权暴露到宿主 8848 | 演示环境风险 | 仅绑定本地开发端口，内网演示栈；文档标注生产需开鉴权/网络隔离；本期不映射到公网 |
| 回归失败 | — | 一键关闭：`AOLO_GATEWAY_DISCOVERY_ENABLED=false`（网关回静态）+ `AOLO_REGISTRY_NACOS_ENABLED=false`（服务不注册），或 `git revert` 本次提交重建；不改 DB/Redis/契约，回滚无数据影响 |

## 7. 后续衔接（不在本次实施）

- **Phase 4.3 RabbitMQ**：通知 Outbox Relay → RabbitMQ（保留 `notify_outbox`、幂等消费/重试/DLQ），与 Nacos 独立。
- **Phase 4.4**：文档/观测/压测/验收收口；可评估把服务间内部调用（account/product base-url）也接入 Nacos 发现、Nacos 鉴权与 Grafana 面板、Prometheus 采集 Nacos 自身指标。

## 8. 实施与验证记录（2026-12-18，已完成）

### 8.1 实施落点

- **自注册模块**：新增 `aolo-backend/aolo-registry`（parent `<modules>` 与 `dependencyManagement` 纳入，`nacos-client.version=2.4.3`）：`NacosRegistryProperties`（`aolo.registry.nacos.*`）、`NacosServiceRegistrar`（`SmartLifecycle`，`nacos-registrar` 后台 daemon 线程异步注册/5s 重试/15s 幂等续报/注销，失败不抛出主流程）、`NacosRegistryAutoConfiguration` + `AutoConfiguration.imports`；5 个业务服务（account/product/trade/admin/notify）pom 新增 `aolo-registry` 依赖，`application.yml`/`application-docker.yml` 增补 `aolo.registry.nacos.enabled`/`server-addr`（dev 默认 false/127.0.0.1:8848；docker 默认 true/nacos:8848）；`NacosServiceRegistrarTest` 6 个方法。
- **网关发现/回退**：`aolo-gateway` pom 新增 `nacos-client`；新增 `GatewayDiscoveryProperties`、`GatewayNacosDiscovery`（`@ConditionalOnProperty(aolo.gateway.discovery.enabled=true)`，daemon 调度器默认 5s 拉取 `selectInstances(serviceName, group, true, true)`，过滤 `healthy && enabled && weight>0`，`http://ip:port` 去重排序，路由级/客户端级异常与空列表清空发现池回退静态；Gauge `aolo_gateway_discovered_instances{route}`；`@PreDestroy` 停调度与客户端）、`RouteUpstreams`（静态池 + `volatile` 发现池，列表不变不重建池保持轮询游标）、`UpstreamRegistry`（5 路由注册表）；`UpstreamPool` 增加只读 `upstreams()`；`GatewayProxyController` 每请求改取 `upstreamRegistry.current(route)`（轮询/失败切换/超时/透传/指标逻辑不变）；`AoloGatewayApplication` 启用 `GatewayDiscoveryProperties`；`RouteUpstreamsTest` 5 个方法、`GatewayNacosDiscoveryTest` 4 个方法（Mockito 模拟成功/异常/空列表回退）。
- **配置/部署/CI**：`aolo-gateway/application.yml` 增 `aolo.gateway.discovery.*`（dev 默认 enabled=false、127.0.0.1:8848、5s；docker 默认 enabled=true、nacos:8848）；`docker-compose.yml` 新增 `nacos` 服务（`nacos/nacos-server:v2.4.3`，standalone/内嵌存储/`NACOS_AUTH_ENABLE=false`/JVM 256m~512m/`nacos-data` 卷/8848+9848 端口/readiness healthcheck）、5 个上游服务（含 `backend2` anchor）env 增 `AOLO_REGISTRY_NACOS_ENABLED`+`AOLO_REGISTRY_NACOS_SERVER_ADDR`、gateway env 增 `AOLO_GATEWAY_DISCOVERY_ENABLED`+`AOLO_GATEWAY_DISCOVERY_SERVER_ADDR`；`docker/env.example` 增 Nacos 端口与开关说明；`scripts/start-local.ps1` 增启用发现/注册但 8848 不可达提示；`.github/workflows/ci.yml` 的 `api` job 新增 `nacos` service（v2.4.3，8848/9848，curl readiness healthcheck）、6 个启动步骤增注册/发现 env（`127.0.0.1:8848`、`AOLO_REGISTRY_NACOS_IP=127.0.0.1`）、网关鉴权套件后新增 `Run Nacos discovery suite`（`tests/api/nacos-discovery.mjs`）；`scripts/check-module-boundaries.mjs` 登记 `aolo-registry`；新增 `tests/api/nacos-discovery.mjs`（5 项用例）。
- **未改**：三端前端、`docs/openapi-all.json`、SQL/DB、Redis 数据结构、各业务服务安全层与业务代码、`GatewayRouter` 路由规则、Phase 4.1 鉴权过滤器逻辑、Nginx 配置、Prometheus 抓取配置（仍 6 个应用 job）。

### 8.2 验证结果（2026-12-18）

- **单测/构建/边界**：`mvn -pl aolo-registry,aolo-gateway -am test` → `NacosServiceRegistrarTest` **6/6**、`GatewayAuthRulesTest` **7/7**、`GatewayNacosDiscoveryTest` **4/4**、`RouteUpstreamsTest` **5/5**（gateway 合计 16/16）；`mvn -DskipTests package` 全 15 模块 **BUILD SUCCESS**；`node scripts/check-module-boundaries.mjs` → **0 违规**（含 aolo-registry 3 源文件）；`docker compose config --quiet` 通过。
- **本机网关回退冒烟**：本机 `java -jar aolo-gateway`（dev profile、临时端口 18081、`AOLO_GATEWAY_DISCOVERY_ENABLED=true` + 不可达 `127.0.0.1:18848`）：7.3s 正常启动（不阻塞），日志 5 路由「Nacos 服务发现失败，回退静态上游」，经静态上游 `/api/public/health` **200**、无 token `/api/member/cart` **401**，Gauge `aolo_gateway_discovered_instances{route=*}=0`。（完整本机 6 服务栈未跑：本机 Java/本地 Redis 已停、Docker 占用端口；行为与 Docker 同一镜像代码。）
- **Nacos 单机**：`docker compose up -d nacos` → `aolo-nacos-1` **healthy**（启动约 20s，readiness `OK`；`/nacos/v1/console/health/readiness` 200，控制台 `/nacos/` 200；内嵌存储 standalone）。
- **服务注册**：Docker 重建 `gateway` + 5 个业务镜像（BuildKit 缓存复用，`mvn package` 成功）并 `docker compose up -d account product trade backend notify gateway` + `restart web merchant platform prometheus`；Nacos 服务列表 `count=5`，实例均为 `healthy=True, enabled=True, ephemeral=True`：`aolo-account-service=172.20.0.4:8084`、`aolo-product-service=172.20.0.5:8085`、`aolo-trade-service=172.20.0.8:8086`、`aolo-backend=172.20.0.6:8082`、`aolo-notify-service=172.20.0.7:8083`；各服务日志 `Nacos 注册成功: service=... instance=...`。
- **网关发现**：网关日志 5 路由全部「使用 Nacos 实例 [http://172.20.0.x:port]」；`aolo_gateway_discovered_instances{route}` 5 路由均为 **1**；`tests/api/nacos-discovery.mjs` **5/5 passed**（报告 `.tmp/nacos-discovery-report.json`）：Nacos readiness OK、5 服务注册健康、Gauge >=1、经网关五路由接口（account/profile、product/home、trade/banners、backend/health、notify/notifications）均 200、`aolo_gateway_requests_total` 的 `upstream` 标签等于 Nacos 实例 `ip:port`（`172.20.0.x:port`，非静态主机名）。
- **发现优先于静态（Bogus 静态地址测试）**：同镜像临时网关容器（`aolo_default` 网络、宿主 18081、`AOLO_GATEWAY_*_URI` 全部设为不可达 `http://127.0.0.1:1`、发现开启）→ `nacos-discovery.mjs`（`AOLO_BASE_URL=AOLO_GATEWAY_ORIGIN=http://127.0.0.1:18081`）**5/5 passed**，五路由 200 且 `upstream=172.20.0.x:port`（报告 `.tmp/p42/nacos-discovery-bogus-static.json`），证明请求实际经 Nacos 发现实例转发；测后删除临时容器。
- **多实例发现（scale）**：`docker compose --profile scale up -d backend2` → Nacos `aolo-backend` hosts=`172.20.0.6:8082, 172.20.0.16:8082`，网关 Gauge `backend=2`，连续 8 次 `/api/public/health` 后 `aolo_gateway_requests_total{route="backend"}` 两个发现实例均有计数（172.20.0.16=4、172.20.0.6=5，另 1 条为切换前静态标签）；`docker compose --profile scale rm -sf backend2` 后 Nacos 实例自动摘除回 1、Gauge 回 1。
- **静态回退（Nacos 停止）**：`docker compose stop nacos` 后 `restart notify`（**18s healthy**，日志 `Nacos 注册失败，PT5S 后重试`，不阻塞启动）与 `restart gateway`（**18s healthy**，日志 5 路由「回退静态上游」）；经 5173 访问 `/api/public/health` 200、买家登录 `code=200`、`/api/public/home` 200、`/api/public/banners` 200、带 token `/api/member/notifications` 200（notify 静态路由），网关 Gauge 5 路由均为 **0**。
- **恢复（Nacos 重启）**：`docker compose start nacos` → readiness OK 后约 22s 内 5 服务全部重新注册成功（含被重启的 notify 在多次重试后 `14:52:33 Nacos 注册成功`），服务列表 `count=5`；网关日志 `Nacos 服务发现恢复` + 5 路由「使用 Nacos 实例」，Gauge 回 1；`nacos-discovery.mjs` 再次 **5/5 passed**。
- **既有回归（同栈，经 5173 / 网关 8081）**：`gateway-auth.mjs` **13/13**（经 8081）、`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**、UI 烟测 **5/5**（WS 推送 113ms、三端 console 0）。
- **秒杀 54 并发**（两轮）：均 **成功 5 = 库存、零超卖**、49 个 409（限购 25 + 售罄 24）、7/7 断言；RPS 115.52 / P95 445.80ms、RPS 149.07 / P95 304.67ms（报告 `.tmp/p42/load-seckill-{1,2}.json`）。
- **压测（0 错误，报告 `.tmp/p42/load-*.json`，详见 `docs/perf-report.md §14`）**：public 200/20 两轮 318.55 / 404.56 RPS、P95 65.67 / 63.03ms；dashboard 100/20 两轮 109.85 / 141.67 RPS、P95 187.70 / 116.13ms；checkout 10/1 冷 7.43 RPS / avg 118.26ms / P95 152.20ms、复跑 7.30 RPS / avg 123.49ms / P95 159.91ms —— 与 Phase 4.1（§13：public 373.56~433.72 / dashboard 103.13~110.98 / checkout avg 128.55ms）同量级，0 错误，请求线程仅读 volatile 快照池（无每请求 Nacos 调用）。
- **可观测性**：Prometheus 6 个应用 job（account/backend/gateway/notify/product/trade）全部 `up`；Nacos 不纳入服务/网关健康检查（Nacos 停止时 gateway/服务 `/actuator/health` 仍健康）。
- **还原**：测后 Docker 分域基线 **36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知**、`notify_outbox` NEW=0；Redis `FLUSHALL`+`SAVE`（仅剩系统键 `aolo:notify:requested`）；14 个容器（13 个 aolo + `aolo-nacos-1`）全部 up/healthy，三端 5173/5174/5175 200、Nacos 200、网关 health 200、无 token 401。
- **CI**：`nacos` service 与 `Run Nacos discovery suite` 已写入 `.github/workflows/ci.yml`（本地未运行 GitHub Actions，推送后随 CI 验证；脚本与 Docker 真栈使用同一 `nacos-discovery.mjs`）。
