# Phase 4.1 设计：网关统一鉴权（Sa-Token 统一校验）

> 2026-12-18｜作者：Trae｜状态：**已实施并验收通过（2026-12-18，见 §8 实施与验证记录）；Phase 4.4 收尾最终回归通过（见 `docs/plan-b-microservices.md §20`）**｜前序：Phase 3.1~3.6 域拆分与数据层收口、T-1217/T-1218 三端 V4 全站适配（`f471323`）
> 关联：`docs/plan-b-microservices.md`（方案 B / 方案 C / Phase 3 / Phase 4 路线）、`docs/phase3-domain-split-design.md`（域边界与安全层）、`docs/openapi-all.json`（180 路径契约，保持不变）

## 1. 目标与非目标

### 1.1 目标

1. 在独立网关 `aolo-gateway`（8081）统一完成三端**登录态（认证）前置校验**：无 token / 非法 token / 错端 token / 已登出 token 在网关直接拒绝（HTTP 401），不再把请求转发到下游服务。
2. **口径与现有一致**：白名单、三端会话隔离、HTTP 401/403 语义、错误响应体 `R`、`X-Trace-Id`、WS 直连 notify 等全部保持不变；前端、后端业务服务、`docs/openapi-all.json` 180 路径零改动。
3. 为后续 Phase 4.2（Nacos 注册发现）、4.3（RabbitMQ）提供稳定的网关接入层；本次**不引入 JWT**，继续使用 Sa-Token 不透明 UUID token + 共享 Redis 会话。

### 1.2 非目标（明确不做）

- **不做纯无状态 JWT**：现有登出、商家禁用/子账号禁用、踢人、会话过期都是「Redis 会话删除立即生效」，纯 JWT 需额外黑名单/版本机制且要改三端安全层与 WS，风险大收益小；用户已选定「Sa-Token 网关统一校验」。
- **不在网关做细粒度 RBAC/业务态校验**：角色/权限点（`ApiPermissionService`）、商家禁用拦截（403）、资源归属校验（404/403）继续由 account/product/trade/admin-bff 服务完成，保持原有 403/404 与业务码口径；各服务安全层保留为纵深防御。
- **不替换/重写网关代理**：保留现有 `GatewayProxyController` + `UpstreamPool`（轮询、连接失败切换、`X-Trace-Id`），不引入 Spring Cloud Gateway。
- **不改数据库表结构、不迁数据**；不改前端；不改业务接口；不改 WS `/api/ws/**` 链路（Nginx 直连 notify，由 notify 握手校验，close 4401 口径不变）。
- **不改变 token 格式与存储**：仍为 `Authorization: Bearer <uuid>`；Redis 键沿用 `Authorization:<loginType>:token:<token>` / `Authorization:<loginType>:session:<loginId>`。

## 2. 现状盘点（2026-12-18 实测）

### 2.1 认证链路现状

```
三端前端 ──Authorization: Bearer <token>──▶ 三端 Nginx（/api/ → gateway:8081；/api/ws/ → notify:8083）
                                                │
                                                ▼
                                         aolo-gateway (8081)
                                   只做路由/转发/多上游/失败切换/X-Trace-Id
                                   ❌ 当前不做任何鉴权，原样转发 Authorization
                                                │
            ┌───────────────────┬───────────────┼───────────────────┬──────────────────┐
            ▼                   ▼               ▼                   ▼                  ▼
     account-service     product-service   trade-service       admin-bff          notify-service
       (8084)              (8085)            (8086)             (8082)              (8083)
   SaTokenConfig       SaTokenConfig     SaTokenConfig      SaTokenConfig      StpLogic + Guard/WS
   三套 StpLogic        三套 StpLogic     三套 StpLogic      三套 StpLogic      REST 三端各自校验
   + ApiPermission     + ApiPermission   + ApiPermission    + ApiPermission     WS 握手 4401
```

- 网关模块 `aolo-gateway` 仅依赖 `spring-boot-starter-web` / `actuator` / `micrometer-registry-prometheus` / `lombok`，**尚无 Redis / Sa-Token 依赖**；代码仅 4 个类：`GatewayProperties`、`GatewayRouter`、`UpstreamPool`、`GatewayProxyController`。
- 网关只代理 `/api/**`、`/uploads/**`、`/demo/**`；`/actuator/**` 由网关自身提供。
- 各服务 `SaTokenConfig`（`aolo-auth`、admin、product-service、trade-service 四处副本）口径一致：

| 路径前缀 | 需要登录 | 白名单（不校验登录） |
|---|---|---|
| `/api/member/**` | member 登录 | `POST /api/member/auth/login`、`POST /api/member/auth/register`（logout 仍需登录） |
| `/api/merchant/**` | merchant 登录 | `POST /api/merchant/auth/login`（logout 仍需登录） |
| `/api/platform/**` | platform 登录 | `POST /api/platform/auth/login`（logout 仍需登录） |
| `/api/public/**` | 公开 | 全部公开（health/home/products/categories/stores/banners/seckill/payments/merchant/apply/公开商品评价等） |
| `/api/ws/**` | notify 握手校验（4401） | —（Nginx `/api/ws/` 直通 notify；不经过网关代理） |
| `/uploads/**`、`/demo/**` | 公开静态资源 | 全部公开 |

- 三端 token 互不通用（已验证）：`member`、`merchant`、`platform` 各一个 `StpLogic(loginType)`；Sa-Token 全局配置一致：`token-name: Authorization`、`token-prefix: Bearer`、`timeout: 2592000`、`active-timeout: -1`、`is-concurrent: true`、`is-share: false`、`token-style: uuid`、`is-log: false`。
- Redis 实测键结构（12-18 登录实测后已清空）：`Authorization:member:token:<uuid>`、`Authorization:member:session:<loginId>`；merchant/platform 同构。
- 异常响应口径：`NotLoginException` → HTTP 401 + `{"code":401,"msg":"未登录或 Token 失效","data":null}`；`NotPermissionException`/`NotRoleException` → HTTP 403 + `{"code":403,"msg":"无权限","data":null}`（`SaTokenExceptionHandler` / notify `GlobalExceptionHandler`）。
- 网关现有失败响应：HTTP 502 `网关转发失败：服务暂不可用`、HTTP 504 `网关转发超时`，均为 `R` 结构；`X-Trace-Id` 在响应头与下游日志透传（`[A-Za-z0-9_-]{8,64}` 合法沿用，否则生成 32 位 UUID）。
- 回归基线：`run` 38/38（1 skipped）、`funds` 14/14、`sla-ws` 10/10（含 WS 无/错 token close 4401）、`security` 9/9（含未登录 401、跨端 token 401、员工 403、商家越权 404/403、导出 429、上传校验）、UI 烟测 5/5、T-1217 视觉 13/13、T-1218 三端视觉 8/14/16。

### 2.2 现有测试对 401 的依赖（必须保持）

- `security.mjs`：未登录访问 `/api/platform/dashboard/overview` → 401；买家 token 访问平台接口 → 401；平台 token 访问买家接口 → 401；商家 token 访问平台接口 → 401；员工子账号访问 `/api/merchant/sub-accounts` → **403**（不能被网关误拦成 401）；商家越权详情 → 404/403。
- `sla-ws.mjs`：WS `/api/ws/notify` 无/错 token → close **4401**（直连 notify，不经过网关）。
- 其它套件/UI 烟测都携带合法 token 或访问公开接口，网关校验后应无感通过。

## 3. 方案设计

### 3.1 总体流程

```
请求 ──▶ GatewayTraceFilter（-200）：解析/生成 X-Trace-Id → 响应头 + MDC + request attribute
          │
          ▼
      GatewayAuthFilter（-100）：
        1) aolo.gateway.auth.enabled=false → 直接放行（应急开关）
        2) 路径安全校验（非法/歧义路径 → 400）
        3) GatewayAuthRules.requirementFor(method, path)：
             PUBLIC / PASSTHROUGH → 放行
             MEMBER / MERCHANT / PLATFORM →
                 a) 取 Authorization 头，按 token-prefix Bearer 解析 token；缺失/格式错 → 401
                 b) 对应 StpLogic(loginType).getLoginIdByToken(token)；空 → 401
                 c) 有效 → 放行（原样转发 Authorization）
             Redis 异常 → 503（fail-closed）
          │
          ▼
      GatewayProxyController（既有）：路由 → UpstreamPool → 转发（Authorization 原样带下去）
          │
          ▼
      下游服务：既有 SaTokenConfig.checkLogin() + ApiPermissionService + 业务校验（保持不变）
```

### 3.2 路径规则（`GatewayAuthRules`，单一事实来源）

纯函数 `Requirement requirementFor(String method, String path)`，与现有 `SaTokenConfig` 口径逐条对齐：

| 判定顺序 | 条件 | 结果 |
|---|---|---|
| 1 | `OPTIONS`（CORS 预检） | `PUBLIC`（放行，由下游返回 CORS 头） |
| 2 | 路径含可疑片段（`..`、`//`、`;`、`\`、`%2e`、`%2f`、控制字符；见 §3.6） | `BAD_REQUEST`（HTTP 400） |
| 3 | `/api/public` 或 `/api/public/**` | `PUBLIC` |
| 4 | `/uploads`、`/uploads/**`、`/demo`、`/demo/**` | `PUBLIC` |
| 5 | `/api/ws`、`/api/ws/**` | `PUBLIC`（notify 握手校验；Nginx 实际直连 notify） |
| 6 | `/api/member/auth/login`、`/api/member/auth/register`、`/api/merchant/auth/login`、`/api/platform/auth/login`（精确匹配） | `PUBLIC` |
| 7 | `/api/member`、`/api/member/**` | `MEMBER` |
| 8 | `/api/merchant`、`/api/merchant/**` | `MERCHANT` |
| 9 | `/api/platform`、`/api/platform/**` | `PLATFORM` |
| 10 | 其它（`/api/**` 未匹配、其它非代理路径） | `PASSTHROUGH`（不校验，保持现有行为） |

> 说明：logout 需要合法 token（与现有 `SaTokenConfig` 一致）；`/api/member/files/**` 归 member、`/api/merchant/files/**` 归 merchant；`/api/public/products/{id}/reviews` 走 PUBLIC。注意 `GatewayRouter` 目前还有 `NOTIFY_WS` 路由用于指标，但代理不转发 WebSocket Upgrade，WS 实际由边缘 Nginx `/api/ws/` 直连 notify。

### 3.3 Token 校验实现

- 网关新增依赖（版本由父 POM `dependencyManagement` 统一）：
  - `cn.dev33:sa-token-spring-boot3-starter:1.45.0`
  - `cn.dev33:sa-token-redis-jackson:1.45.0`
  - `org.springframework.boot:spring-boot-starter-data-redis`
  - `org.springframework.boot:spring-boot-starter-test`（test）
- 新增 `com.aolo.gateway.auth`：
  - `GatewayAuthProperties`（`@ConfigurationProperties("aolo.gateway.auth")`）：`enabled`（默认 `true`，env `AOLO_GATEWAY_AUTH_ENABLED`）、`tokenName`（默认 `Authorization`）、`tokenPrefix`（默认 `Bearer`）。
  - `GatewayAuthRules`：§3.2 纯函数；`AuthRequirement` 枚举 `PUBLIC / MEMBER / MERCHANT / PLATFORM / PASSTHROUGH / BAD_REQUEST`。
  - `GatewayTokenConfig`：定义三套 `StpLogic` Bean（`memberStpLogic` `@Primary`、`merchantStpLogic`、`platformStpLogic`，与各服务一致；`new StpLogic("member")` 等）。
  - `GatewayTokenValidator`：封装 `validate(AuthRequirement, token)`；对 `MEMBER/MERCHANT/PLATFORM` 选对应 `StpLogic.getLoginIdByToken(token)`；返回 `Long loginId` 或空；不查权限点、不调下游、**不做结果缓存**（保证登出/禁用/踢人即时生效）。
  - `GatewayAuthFilter`（`OncePerRequestFilter`，Order `HIGHEST_PRECEDENCE + 10`，仅作用于代理路径）：执行 §3.1 流程；失败写响应；成功 `chain.doFilter`。
  - `GatewayTraceFilter`（`OncePerRequestFilter`，Order `HIGHEST_PRECEDENCE`）：把现有 `GatewayProxyController.resolveTraceId` 上移为共享逻辑：合法入站 `X-Trace-Id` 沿用，否则生成 32 位 UUID；写响应头 `X-Trace-Id`、MDC `traceId`、request attribute；`finally` 清理 MDC。代理与鉴权失败响应都带同一 traceId。
- Sa-Token 配置（`aolo-gateway/src/main/resources/application.yml` 追加，与 account-service 完全一致）：

```yaml
sa-token:
  token-name: Authorization
  token-prefix: Bearer
  timeout: 2592000
  active-timeout: -1
  is-concurrent: true
  is-share: false
  token-style: uuid
  is-log: false

aolo:
  gateway:
    auth:
      enabled: ${AOLO_GATEWAY_AUTH_ENABLED:true}
      token-name: Authorization
      token-prefix: Bearer
```

- Redis 连接（新增，网关首次依赖 Redis）：

```yaml
# application-docker.yml（追加）
spring:
  data:
    redis:
      host: ${REDIS_HOST:redis}
      port: ${REDIS_PORT:6379}
      password: ${REDIS_PASSWORD:aolo123456}
      database: ${REDIS_DATABASE:0}
      timeout: 2s
```

  - 新增 `aolo-gateway/src/main/resources/application-dev.yml.example`（`localhost:6379`、`${AOLO_REDIS_PASSWORD:change-me}`、`database: 0`、`timeout: 2s`）并在本机生成 gitignored 的 `application-dev.yml`（本机 Redis 密码 `Joker55264`，与其它服务 dev 配置一致）。
  - 注意：网关此前无 `spring.data.redis`，本机 dev 必须提供 `application-dev.yml`，否则会连默认 localhost:6379 无密码失败；`scripts/start-local.ps1` 启动网关前检查该文件存在（缺失时打印提示）。
- Token 解析规则（与 Sa-Token `token-prefix=Bearer` 一致）：
  - `Authorization` 头为空/空白 → 401；
  - 去掉前缀 `Bearer `（一个空格；按 Sa-Token 现有行为大小写/空格处理，实现时用单测固定）后 token 为空 → 401；
  - 带前缀但格式异常（如 `Basic xxx`、`Bearer`、多个 token）→ 401；
  - 跨端 token（member 的 token 放 merchant/platform 路径）→ 对应 `StpLogic.getLoginIdByToken` 返回空 → 401（与现有 `security.mjs` 断言一致）；
  - 已登出/过期 token → Redis 键已删 → 401；
  - 有效 token → 放行，**原样转发 `Authorization`**；网关不向业务服务注入身份头（避免伪造信任面；下游继续自校验）。
- 不缓存校验结果：每请求一次 Redis 读取（Sa-Token 实际可能 1~2 次 GET），不引入本地缓存/短 TTL，确保登出/踢人/过期即时生效；仅受保护接口产生该开销（公开/静态资源零开销）。

### 3.4 响应口径

- 未登录/无效 token（401）：

```http
HTTP/1.1 401 Unauthorized
Content-Type: application/json;charset=UTF-8
X-Trace-Id: <traceId>

{"code":401,"msg":"未登录或 Token 失效","data":null}
```

- 鉴权依赖不可用（Redis 异常，fail-closed，503）：

```http
HTTP/1.1 503 Service Unavailable
Content-Type: application/json;charset=UTF-8
X-Trace-Id: <traceId>

{"code":503,"msg":"网关鉴权服务暂不可用","data":null}
```

- 可疑路径（400）：`{"code":400,"msg":"非法请求路径","data":null}`。
- 与既有 `R` 字段顺序/文案保持一致（`code`、`msg`、`data`）；不增加 `WWW-Authenticate` 头（保持现网 401 无该头）。
- 下游返回的 401/403/404/429 等**原样透传**，网关不拦截、不改写；`security.mjs` 的员工 403、越权 404/403 语义保持不变。

### 3.5 可观测性与指标

- 复用既有 `X-Trace-Id`：鉴权拒绝也写入响应头与网关日志 MDC（`GatewayTraceFilter` 统一处理），便于与下游日志串联。
- 新增指标：
  - `aolo_gateway_auth_rejected_total`（Counter，tags：`portal`=member/merchant/platform、`reason`=missing/malformed/invalid/redis_error/bad_path）；
  - 401/503 拒绝同时累加既有 `aolo_gateway_requests_total{route, upstream="gateway-auth", status="401|503"}`（route 用 `GatewayRouter.route(path)` 计算），确保 Grafana 现有网关 QPS/状态码面板可见被拒流量；`aolo_gateway_proxy_duration` 仅统计已转发请求（不包含被拒）。
- 日志：401 拒绝默认 `debug`（避免刷屏；含 method/path/portal/reason/traceId，**不打印 token**）；Redis 异常 `warn`；不再对每个拒绝打 `info`。
- 健康检查：引入 Redis 后 `/actuator/health` 自动包含 `redis` 指示器；Redis 不可用时网关健康态 DOWN（与鉴权依赖一致），compose 健康检查路径不变。
- Prometheus：网关 job 已有（6 job 之一），新增指标自动被抓取；Grafana 面板可后续补，不在 4.1 强制改 JSON。

### 3.6 绕过与安全边界（必须覆盖测试）

1. **路径绕过**：`/api/public/../member/cart`、`/api/public/%2e%2e/member/cart`、`//api/member/cart`、`/api/member;foo/cart`、反斜杠等；规则先做可疑片段检查（命中即 400），并通过单测 + e2e 验证不会绕过登录校验（Tomcat/Nginx 归一化行为一并验证）。
2. **跨端 token**：保持 401（现有测试已覆盖 member/merchant/platform 互串）。
3. **伪造身份头**：网关不注入、不信任任何身份头；客户端自带 `X-Aolo-User-Id`/`X-User-*` 之类头目前也不被下游读取（若未来要注入身份头，必须先加入 `SKIP_REQUEST_HEADERS` 清洗入站同名头，并单独评审）。
4. **fail-closed**：Redis 异常/超时返回 503，不降级放行；但下游仍有各自 Sa-Token 校验作为最后一道防线。
5. **WS 独立鉴权**：`/api/ws/**` 不在网关代理能力内（Upgrade 头不转发），Nginx 直连 notify；notify 握手无/错 token close 4401 不变。
6. **内部接口**：`/internal/**` 不在网关 `@RequestMapping` 内，仍 404。
7. **CORS 预检**：OPTIONS 放行，避免浏览器跨域预检被鉴权阻断；实际请求仍须 token。

### 3.7 需要改动的文件清单（实施阶段）

| 文件 | 变更 |
|---|---|
| `aolo-backend/aolo-gateway/pom.xml` | 新增 `sa-token-spring-boot3-starter`、`sa-token-redis-jackson`、`spring-boot-starter-data-redis`、`spring-boot-starter-test`(test) |
| `aolo-backend/aolo-gateway/src/main/java/com/aolo/gateway/auth/*` | 新增 `GatewayAuthProperties`、`GatewayAuthRules`、`AuthRequirement`、`GatewayTokenConfig`、`GatewayTokenValidator`、`GatewayAuthFilter`、`GatewayTraceFilter` |
| `.../proxy/GatewayProxyController.java` | 复用 `GatewayTraceFilter` 基于 request attribute 的 traceId（删除重复 resolve/header/MDC 逻辑）；其余代理逻辑不变 |
| `.../config/GatewayProperties.java` 或 `application.yml` | 新增 `aolo.gateway.auth.*` 配置与 `sa-token` 配置块 |
| `.../resources/application-docker.yml` | 追加 `spring.data.redis`（env 默认 redis:6379/密码 aolo123456） |
| `.../resources/application-dev.yml.example`（新）+ 本地 `application-dev.yml`（gitignored） | 本机 Redis 连接（localhost:6379 / Joker55264） |
| `aolo-backend/aolo-gateway/src/test/java/.../GatewayAuthRulesTest.java`（新） | 白名单/三端映射/OPTIONS/可疑路径单测（≥ 20 断言） |
| `docker-compose.yml`（gateway.environment） | 新增 `REDIS_HOST: redis`、`REDIS_PORT`、`REDIS_PASSWORD`、`REDIS_DATABASE`、`AOLO_GATEWAY_AUTH_ENABLED`（默认 true） |
| `.github/workflows/ci.yml`（Gateway step） | 补 `REDIS_HOST=127.0.0.1`、`REDIS_PORT=6379`、`REDIS_PASSWORD=''`、`AOLO_GATEWAY_AUTH_ENABLED=true`；新增 `Run gateway auth suite` 步骤（`AOLO_BASE_URL=http://127.0.0.1:8081 node tests/api/gateway-auth.mjs`） |
| `docker/env.example` | 说明 `AOLO_GATEWAY_AUTH_ENABLED`（默认 true，应急关闭）与网关 Redis 复用现有 `REDIS_*` |
| `scripts/start-local.ps1` | 启动网关前检查 `aolo-gateway/src/main/resources/application-dev.yml` 存在（缺失提示复制 example） |
| `tests/api/gateway-auth.mjs`（新） | 网关统一鉴权 e2e 回归脚本（见 §5） |
| `docs/phase4-gateway-auth-design.md`（本文） | 设计 |
| `docs/plan-b-microservices.md` / `README.md` | 实施完成后补 Phase 4.1 记录/架构图说明（本次仅设计可先不动） |

> 不改：`aolo-auth`/`aolo-admin`/`aolo-product-service`/`aolo-trade-service`/`aolo-notify-service` 的安全层与业务代码；数据库；`docs/openapi-all.json`；前端；`GatewayRouter`/`UpstreamPool` 路由规则（网关鉴权先于路由）。

## 4. 实施步骤（建议顺序）

1. **文档/设计确认**（本步）：确认白名单、401/503/400 口径、fail-closed、可疑路径拒绝策略。
2. **网关模块改造**：pom 依赖 → `GatewayTraceFilter`（抽 traceId，保证既有 traceId 测试不回归）→ `GatewayAuthRules` + 单测 → `GatewayTokenConfig`/`Validator`/`GatewayAuthFilter` → `application*.yml` 配置。
3. **部署配置**：compose gateway env、CI gateway env + 新测试步骤、`application-dev.yml.example`、`docker/env.example`、`start-local.ps1` 检查、本地 `application-dev.yml`。
4. **测试脚本**：`tests/api/gateway-auth.mjs`（并保留既有 `security.mjs` 等不改）。
5. **构建与验证**（§5）：`mvn -q -DskipTests clean package`（先停占用 target jar 的本地服务，Docker 栈可不动）→ JUnit 单测 `mvn -pl aolo-gateway test` → 备份 Docker 分域基线 → 重建 gateway 镜像（`docker compose up -d --build gateway`）→ `docker compose restart gateway web merchant platform prometheus` 刷新 DNS → 跑回归 + 专项 + 指标 → 还原 Docker DB/Redis，保持 observability。
6. **本地真栈**（可选但建议按 Phase 惯例补）：本机备份分域库 → `scripts/start-local.ps1`（或按现有方式起 8081~8086 + 三端）→ 同套回归与专项 → 停服务、还原本机库/Redis。
7. **文档与收尾**：更新 `docs/plan-b-microservices.md`（新增 §17 Phase 4.1）、`README.md`、`Trae_readme.md`（卡片 T-1219-01 或 Phase 4.1）、`docs/perf-report.md`（压测对比，如执行）、Docker `env.example`；提交并推送 `main`（排除 `components.d.ts`、四份 readme、`.miora`）；三份/四份 readme 同步卡片。

## 5. 验证方案与门禁

### 5.1 JUnit 单测（`aolo-gateway`）

- `GatewayAuthRulesTest`：
  - 三端前缀 → MEMBER/MERCHANT/PLATFORM（含 `/api/member` 根路径与 `/api/member/` 子路径）；
  - 白名单：`/api/public/**`、`/uploads/**`、`/demo/**`、`/api/ws/**`、四个 login/register 精确路径；`/api/member/auth/logout`、`/api/merchant/auth/logout`、`/api/platform/auth/logout` → 需登录；`/api/publicx/...`、`/api/memberx/...` 不得误判为公开/会员；
  - `OPTIONS` 任意路径 → PUBLIC；
  - 可疑路径（`..`、`//`、`;`、`%2e`、`%2f`、`\`）→ BAD_REQUEST；
  - 未匹配路径 → PASSTHROUGH。
- 可选 `GatewayAuthFilterTest`：无/坏 token → 401 响应体/状态/traceId；有效 token → 放行；Redis 异常 → 503；`enabled=false` → 放行。

### 5.2 e2e 脚本 `tests/api/gateway-auth.mjs`（默认经网关 `AOLO_BASE_URL`，Docker 经 5173 Nginx 亦可）

1. 三端受保护接口无 token → 401，响应体 `{code:401,msg:"未登录或 Token 失效",data:null}`，`X-Trace-Id` 存在且合法。
2. 畸形 Authorization：`Bearer`、`Bearer   `、`Basic xxx`、`Token xxx`、空串 → 均 401。
3. 跨端 token（member/merchant/platform 两两互访受保护接口）→ 401。
4. 三端合法 token 访问各自 `/profile` → 200。
5. 公开接口无 token：`/api/public/health`、`/api/public/home`、`/api/public/products/1`、`/api/public/banners`、`/api/public/seckill/...` → 200。
6. 登录公开：三端 login 无 token → 200；member logout 无 token → 401；带 token logout → 200，随后同一 token 再访问 → 401（网关即时拦截）。
7. 注册白名单：`POST /api/member/auth/register` 无 token（空 body）→ 非 401（业务 400/参数错）。
8. `OPTIONS /api/member/cart` 无 token → 非 401；`/uploads/...` 与 `/demo/...` 无 token → 200。
9. 下游 403/业务语义保留：员工 token 访问 `/api/merchant/sub-accounts` → 403；商家越权详情 404/403（已有 `security.mjs` 覆盖，脚本可抽一条）。
10. 不暴露内部接口：`/internal/account/health` 经网关 → 404。
11. 路径绕过尝试（raw `%2e%2e`/`..`/`//`/`;` 等）→ 400/401，不得 200 访问到受保护数据。
12. 既有 `security.mjs` 9 条回归全部继续通过（特别跨端 401、员工 403）。
13. 指标/健康：`/actuator/health` 含 `redis: UP`；测试使 401 拒绝后 Prometheus 查询 `aolo_gateway_auth_rejected_total` > 0 且 `aolo_gateway_requests_total{upstream="gateway-auth",status="401"}` > 0。

### 5.3 回归门禁（Docker 真栈经 5173 + 本机如执行）

| 检查 | 期望 |
|---|---|
| `run.mjs`（经 5173） | 38 passed / 0 failed / 1 skipped |
| `funds.mjs` | 14/14 |
| `sla-ws.mjs`（REST 经 5173，WS 同源 Nginx → notify） | 10/10（WS 无/错 token 仍 4401） |
| `security.mjs` | 9/9（401/403/越权/429/上传全保持） |
| `gateway-auth.mjs`（新） | 全绿（≥ 12 项） |
| UI 烟测 `.tmp/pw/t1216-realtstack-smoke.mjs` | 5/5（WS 推送、console 0） |
| 三端视觉（可选） | T-1217 13/13；无需改前端 |
| 秒杀 54 并发 `node tests/api/load-seckill.mjs` | 成功 5 = 库存、零超卖 |
| 压测 `tests/api/load.mjs` public/dashboard/checkout | 0 错误；public 不受影响；checkout 新增 1 次 Redis 校验，P95 与 3.6/3.5 基线（本机 ~143ms / Docker ~150ms）对比无明显劣化（记录到 `docs/perf-report.md §13`，实施时按结果更新） |
| 边界检查 `node scripts/check-module-boundaries.mjs` | 0 违规（网关不新增 aolo-* 依赖） |
| Docker 栈 | 全栈 healthy；保留 observability（Prometheus 6 job、Grafana 正常） |
| 数据还原 | 回归后 Docker 分域基线还原（36/1290/361/74/43、`notify_outbox` NEW=0），Redis FLUSHALL+SAVE |

## 6. 风险、回滚与应急

| 风险 | 影响 | 缓解 |
|---|---|---|
| Redis 连接配置/序列化不一致导致误判 401 | 全部受保护接口 401 | 使用与其它服务完全相同的 `sa-token` 配置与 `sa-token-redis-jackson` 同版本；先 JUnit/小流量单接口验证；`AOLO_GATEWAY_AUTH_ENABLED=false` 可秒级关闭网关鉴权（仍需重建/重启 gateway 容器，但无需回滚代码） |
| 路径规则误伤（新公开接口/特殊路径） | 正常请求 401 | 白名单按现有 `SaTokenConfig` 逐条对齐并有单测；公开接口全在 `/api/public/**`；上线后看 401 分布与日志；必要时用开关 |
| 网关多一跳 Redis 延迟 | checkout 等 P95 上升 | 每请求仅 1~2 次 Redis GET（同机 <1ms）；不缓存保证即时失效；压测对比设阈值（不明显劣化，如 P95 +10ms 内），若异常再评估连接池/Lettuce 参数 |
| Redis 不可用 | 网关鉴权失败 | fail-closed 返回 503（不误导客户端登出）；网关健康 DOWN 告警；下游仍有自校验 |
| 可疑路径拒绝误伤合法 URL | 400 | 仅拒绝 `..`/`//`/`;`/`\`/`%2e`/`%2f`/控制字符等明显歧义路径；清单列入单测与 e2e |
| 影响 WS/上传/下载/导出 | 功能回归 | WS 直连 notify 不改；`/uploads/**`、`/demo/**` 公开白名单；导出携带 Bearer token 正常通过；回归覆盖上传、导出 429、WS 4401 |
| 回滚 | 无数据变更 | `git revert`（仅网关模块+部署配置）+ 重建 gateway 镜像；或先置 `AOLO_GATEWAY_AUTH_ENABLED=false` 重启 gateway 应急 |

## 7. 后续衔接（不在本次实施）

- **Phase 4.2 Nacos 注册发现**：网关 `UpstreamPool` 从 Nacos 获取 account/product/trade/backend/notify 实例，保留 `AOLO_GATEWAY_*_URI` 静态回退；`GatewayAuthFilter` 与下游地址无关，无需改动。
- **Phase 4.3 RabbitMQ**：通知 Outbox Relay → RabbitMQ，与网关鉴权独立。
- **可选增强**：网关侧细粒度权限预检（需账户服务权限查询/缓存，当前不做，避免与各服务 RBAC 双源）、JWT 形态（本次明确不做）、Grafana 认证拒绝面板。

## 8. 实施与验证记录（2026-12-18，已完成）

### 8.1 实施落点

- **网关鉴权代码**：`aolo-gateway` 新增 `sa-token-spring-boot3-starter` / `sa-token-redis-jackson` / `spring-boot-starter-data-redis` / `spring-boot-starter-test`(test)；新增 `com.aolo.gateway.auth` 包：`GatewayAuthProperties`、`AuthRequirement`、`GatewayAuthRules`、`GatewayTokenConfig`、`GatewayTokenValidator`、`GatewayAuthFilter`（`HIGHEST_PRECEDENCE + 10`）、`GatewayTraceFilter`（`HIGHEST_PRECEDENCE`）；`GatewayProxyController` 改用 `GatewayTraceFilter.traceId(request)`（删除重复 traceId 逻辑），代理/多上游/失败切换/`Authorization` 透传保持不变；`AoloGatewayApplication` 启用 `GatewayAuthProperties`。
- **配置**：`application.yml` 追加 `aolo.gateway.auth.*`（`enabled: ${AOLO_GATEWAY_AUTH_ENABLED:true}`、`token-name`、`token-prefix`）与与 account-service 一致的 `sa-token` 配置块；`application-docker.yml` 追加 `spring.data.redis`（`REDIS_HOST:redis` / `REDIS_PORT:6379` / `REDIS_PASSWORD` / `REDIS_DATABASE` / `timeout:2s` / `connect-timeout:2s`）；新增 `application-dev.yml.example`（本地 gitignored `application-dev.yml` 已生成，指向本机 Redis）；`scripts/start-local.ps1` 启动网关前检查该文件并提示。
- **部署/CI**：`docker-compose.yml` gateway.environment 新增 `REDIS_HOST`/`REDIS_PORT`/`REDIS_PASSWORD`/`REDIS_DATABASE`/`AOLO_GATEWAY_AUTH_ENABLED`；`docker/env.example` 补 `AOLO_GATEWAY_AUTH_ENABLED` 说明；`.github/workflows/ci.yml` 网关启动 env 补 Redis 与开关变量，并在 security 后新增 `Run gateway auth suite` 步骤（`AOLO_BASE_URL=http://127.0.0.1:8081`、`AOLO_GATEWAY_ORIGIN=http://127.0.0.1:8081` 跑 `tests/api/gateway-auth.mjs`）。
- **测试**：`aolo-gateway/src/test/java/.../GatewayAuthRulesTest.java`（7 个测试方法，覆盖白名单/三端映射/相似前缀/OPTIONS/可疑路径/非法路径）；新增 `tests/api/gateway-auth.mjs`（13 个 e2e 用例，默认经网关 8081）。
- **未改**：各业务服务安全层/RBAC、前端、`docs/openapi-all.json`、数据库表结构、`GatewayRouter`/`UpstreamPool` 路由规则、WS 直连 notify 链路。

### 8.2 验证结果（Docker 真栈）

- **单测/边界**：`mvn -q -pl aolo-gateway -am test` → `GatewayAuthRulesTest` **Tests run: 7, Failures: 0, Errors: 0**；`node scripts/check-module-boundaries.mjs` → **0 违规**。
- **部署**：备份分域基线 `.tmp/backup-docker-pre-p41-domains.sql`（36/1290/361/74/43，`notify_outbox` NEW=0）→ `docker compose up -d --build gateway` → `docker compose restart gateway web merchant platform prometheus` 刷新 DNS；gateway healthy，三端 5173/5174/5175 200，`/api/public/health` UP。
- **网关鉴权 e2e**：`tests/api/gateway-auth.mjs` 经网关 8081 → **13 passed / 0 failed**（报告 `.tmp/gateway-auth-report.json`）：三端无 token 401 + `{code:401,msg:"未登录或 Token 失效",data:null}` + `X-Trace-Id`；6 种畸形 Authorization 头 401；4 组跨端 token 401；三端 profile 200；公开接口/静态资源放行；登录/登出（旧 token 立即 401、无 token logout 401）；注册白名单非 401；OPTIONS 非 401；员工访问 `/api/merchant/sub-accounts` 保留下游 **403**；`/internal/**` 404；5 种原始可疑路径（`/api/public/../member/cart`、`%2e%2e`、`//api/member/cart`、`;`、`%5c`）**400**；网关 health UP 且 Prometheus 存在 `aolo_gateway_auth_rejected_total` 与 `aolo_gateway_requests_total{upstream="gateway-auth",...}`。
- **既有回归（经 5173 真栈）**：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；UI 烟测 `.tmp/pw/t1216-realtstack-smoke.mjs` **5/5**（WS 推送 219ms、三端 console 0）。
- **秒杀 54 并发**（9 买家 × 6 请求 / 库存 5 / 限购 1，两轮）：均 **成功 5 = 库存、零超卖**，49 个失败均为 409（限购 25 + 售罄 24），7/7 断言通过；RPS 122.30 / P95 405.41ms、RPS 135.03 / P95 350.72ms（报告 `.tmp/p41/load-seckill{,-2}.json`）。
- **压测（0 错误，报告 `.tmp/p41/load-*.json`，详见 `docs/perf-report.md §13`）**：public 200/20 两轮 373.56 / 433.72 RPS、P95 54.31 / 46.39ms；dashboard 100/20 两轮 103.13 / 110.98 RPS、P95 150.29 / 201.48ms；checkout 10/1 冷 6.57 RPS / avg 136.61ms / P95 170.64ms、复跑 6.91 RPS / avg 128.55ms / P95 144.42ms —— 与 Phase 3.6（§12）同量级，checkout avg 较 §12（115.31~115.89ms）约 +13ms，与网关新增一次 Redis 登录态读取一致，无明显劣化。
- **可观测性**：Prometheus 6 job（account/backend/gateway/notify/product/trade）全部 `up`，网关 `/actuator/health` UP。
- **还原**：测后还原分域基线 **36 商家 / 1290 商品 / 361 订单 / 74 售后 / 43 通知**、`notify_outbox` NEW=0；Redis `FLUSHALL`+`SAVE`（仅剩系统键 `aolo:notify:requested`）；13 个 aolo 容器 up/healthy。
- **本地真栈（可选步骤）**：本次未执行——本机 Java 服务与本机 Redis 已停、Docker 占用 8081~8086/5173~5175；本地 dev 启动前需复制 `aolo-gateway/src/main/resources/application-dev.yml.example` 为 `application-dev.yml` 并填本机 Redis 密码（`scripts/start-local.ps1` 已加检查提示）。
- **应急回滚**：`AOLO_GATEWAY_AUTH_ENABLED=false` 重启 gateway 即关闭网关鉴权（下游自校验仍生效）；或 `git revert` 本次提交后重建 gateway 镜像。
