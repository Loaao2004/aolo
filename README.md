# Aolo 多商户电商平台

多商户电商系统：买家端、商家端、平台端三端分离；后端已完成按业务域拆分（Phase 3）：通知域（WebSocket 推送 + 通知 REST）为独立微服务 `aolo-notify-service`，账户域（三端登录/RBAC/商家店铺/平台账号与审计）为 `aolo-account-service`，商品域（商品/类目/店铺/文件/首页/库存）为 `aolo-product-service`，交易/资金域（购物车/订单/支付/售后/资金/营销/评价收藏 + 通知 Outbox/定时任务）为 `aolo-trade-service`，`aolo-admin` 收敛为只读聚合 BFF（看板/导出 + 平台超管「运维监管」只读代理），REST 统一入口为独立网关 `aolo-gateway`（方案 B + Phase 3 域拆分 + Phase 4.1 网关统一鉴权 + Phase 4.2 Nacos 单机注册发现 + Phase 4.3 RabbitMQ 通知消息队列，见 `docs/plan-b-microservices.md`、`docs/phase3-domain-split-design.md`、`docs/phase4-gateway-auth-design.md`、`docs/phase4-nacos-discovery-design.md`、`docs/phase4-rabbitmq-notify-design.md`）；前端独立 Vue 3 工程。

- 远程仓库：<https://github.com/Loaao2004/aolo>
- 当前版本（2026-12-21）：V1~V3.x 基础上，T-1214 商家/平台端 v3.3 与报表导出、T-1215 资金闭环（结算/提现/通知）与三端 H5 底部导航、方案 A 可观测性/限流/压测基线、T-1216 售后 SLA 阈值配置化与通知 WebSocket 实时推送（含买家通知中心）、方案 B 最小微服务化完成版（通知域独立服务 + 独立 API 网关 + Redis Pub/Sub + Prometheus 指标）均已收口；Phase 3.1 边界收口（trade/product 端口化 + `aolo-integration` 适配层 + 模块边界检查 + `X-Trace-Id` 统一透传）、Phase 3.2 通知域完全归属 notify（独立 schema `aolo_notify` + `notify_outbox` Outbox + Redis Stream 消费 + 幂等落库 + 迁移脚本）、Phase 3.3 账户域独立 `aolo-account-service`（网关账户路由 + `/internal/account/**` 内部 API + Redis 短缓存 + notify 去业务库连接）、Phase 3.4 商品域独立 `aolo-product-service`（网关商品路由 + `/internal/product/**` 内部 API + 库存原子接口/库存边界 + 商品/规格 Redis 短缓存 + BFF 只读聚合）、Phase 3.5 交易/资金域独立 `aolo-trade-service`（网关交易/资金/营销路由 + 定时任务/通知 OutboxRelay 随服务部署 + `aolo-admin` 收敛为看板/导出只读聚合 BFF）、Phase 3.6 数据层收口（账户/商品/交易三域独立逻辑 schema `aolo_account`/`aolo_product`/`aolo_trade` + BFF 只读视图层 `aolo_bff` + 订单/售后店铺名称快照 + 遗留 `aolo` 只读窗口）、Phase 4.1 网关统一鉴权（`aolo-gateway` 前置 Sa-Token 三端登录态校验 + 共享 Redis 会话 + 统一 401/503 + 鉴权拒绝指标，`AOLO_GATEWAY_AUTH_ENABLED` 可应急关闭）、Phase 4.2 Nacos 单机注册发现（`nacos:8848/9848` 单机注册中心 + 5 个下游服务经 `aolo-registry` 自动配置异步自注册 + 网关按 Nacos 健康实例动态发现/轮询，Nacos 不可用/无实例时回退 `AOLO_GATEWAY_*_URI` 静态上游，新增 `aolo_gateway_discovered_instances` 指标）、Phase 4.3 RabbitMQ 单机消息队列（`rabbitmq:3.13-management-alpine` 5672/15672；通知 Outbox Relay → MQ 持久化 + 发布确认，notify 手动 ACK + 幂等落库 + TTL 重试队列 + DLQ，保留 `notify_outbox` 表与 `AOLO_NOTIFY_TRANSPORT=redis-stream` 应急回退）、Phase 4.4 收尾（Grafana 看板补齐网关鉴权拒绝/Nacos 发现实例/故障切换/Outbox 积压发布失败/MQ 消费推送重试死信等 6 个 Phase 4 面板共 18 面板 + 文档收口与应急开关/回滚清单 + 全量回归/UI 烟测/秒杀/压测最终验收）已完成，Phase 4 全部收口；平台端超管「运维监管」页（2026-12-21：仅 SUPER_ADMIN 可见，BFF 状态/告警/短期票据接口 + `/api/ops/grafana/**` 同源只读代理免二次登录内嵌 Grafana 中文看板，告警中心对接 Grafana Alerting 7 条中文规则，Prometheus/Grafana 仅绑定 127.0.0.1，退出登录吊销票据）已完成；Docker/CI 链路可用，OpenAPI 183 路径（含平台运维监管 3 路径 4 操作）。
- 接口文档：[docs/openapi-all.json](docs/openapi-all.json)（权威全量）｜[docs/api-v1.md](docs/api-v1.md)（V1 基线）｜专题 `docs/t1215-funds-design.md`、`docs/t1216-ux-design.md`、`docs/plan-b-microservices.md`｜Swagger UI `http://127.0.0.1:8082/swagger-ui/index.html`
- 数据库脚本：[db/aolo_v1_schema.sql](db/aolo_v1_schema.sql)（增量脚本见 `db/v2_*.sql`、`db/v3_sla_config.sql`、`db/v4_notify_domain.sql`（通知域独立 schema `aolo_notify` + `notify_outbox` + 存量通知迁移）、`db/v5_domain_schemas.sql`（Phase 3.6：三域独立 schema `aolo_account`/`aolo_product`/`aolo_trade` + BFF 只读视图层 `aolo_bff` + 订单/售后店铺名称快照 + 存量迁移）、`db/v6_ops_monitor.sql`（超管「运维监管」菜单与权限点 `platform:ops:view`，同步 `aolo`/`aolo_account`））

## 项目结构

```
aolo/
├── aolo-backend/        # Spring Boot 多模块（common/account/auth/account-service/product/product-service/trade/trade-service/clients/integration/notify-service/gateway/admin）
├── aolo-web/            # 买家端（Vue 3 + Vite）
├── aolo-platform/       # 平台端
├── aolo-merchant/       # 商家端
├── tests/api/           # Node 原生 fetch 接口自动化 + 压测
├── db/                  # 数据库 DDL / 增量脚本
├── docker/              # Dockerfile、Nginx、MySQL 初始化与演示资源
└── docs/                # 接口文档、架构说明
```

## 技术栈

- 后端：Spring Boot 3.5、MyBatis-Plus 3.5、MySQL 8、Redis、RabbitMQ、Sa-Token、SpringDoc；通知微服务 `aolo-notify-service`（Spring WebSocket + 通知 REST + RabbitMQ 通知事件消费（手动 ACK/重试队列/DLQ，可回退 Redis Stream）+ Redis Pub/Sub + Micrometer/Prometheus）；账户域服务 `aolo-account-service`（account + auth 合并：三端登录/RBAC/商家店铺/平台账号与审计 + `/internal/account/**` 内部 API）；商品域服务 `aolo-product-service`（类目/SPU/SKU/图片/公开目录/店铺/首页/商家商品/平台审核与分类/文件上传与清理 + `/internal/product/**` 内部 API，含库存原子接口）；交易/资金域服务 `aolo-trade-service`（购物车/订单/支付/售后/资金/营销/评价收藏 + 通知 Outbox 投递与订单/售后定时任务，端口 8086）；BFF 聚合层 `aolo-admin`（看板/导出只读 SQL 聚合）；共享内部 API 客户端 `aolo-clients`；Nacos 自注册共享模块 `aolo-registry`（`nacos-client` 自动配置：异步注册/重试/注销）；独立网关 `aolo-gateway`（Spring MVC + JDK HttpClient 反向代理 + Sa-Token 三端登录态前置校验（共享 Redis 会话）+ Nacos 服务发现与静态回退 + Micrometer/Prometheus）。
- 前端：Vue 3 + Vite + TypeScript + Element Plus + Pinia + Vue Router + Axios。
- 端口：网关（REST 统一入口）`8081`，BFF 聚合层 `8082`（平台/商家看板与导出 + 健康检查），通知微服务 `8083`（WS + 通知域 REST），账户域服务 `8084`（登录/RBAC/商家店铺/平台账号），商品域服务 `8085`（商品/类目/店铺/文件/库存），交易/资金域服务 `8086`（购物车/订单/支付/售后/资金/营销），Nacos 单机注册中心 `8848`（HTTP/控制台）与 `9848`（gRPC），RabbitMQ 单机 `5672`（AMQP）与 `15672`（管理台），买家 `5173`，商家 `5174`，平台 `5175`（网关不用 8080：Windows 常见保留端口段 7981–8080 会导致绑定/映射失败，可用 `GATEWAY_PORT` 覆盖）。

## 本地启动

```powershell
cd aolo-backend
mvn -q -DskipTests package
java -jar aolo-account-service/target/aolo-account-service-0.0.1-SNAPSHOT.jar    # 账户域服务 8084（登录/RBAC/商家店铺/平台账号 + 内部 API）
java -jar aolo-product-service/target/aolo-product-service-0.0.1-SNAPSHOT.jar    # 商品域服务 8085（商品/类目/店铺/文件/首页/库存内部 API）
java -jar aolo-trade-service/target/aolo-trade-service-0.0.1-SNAPSHOT.jar        # 交易/资金域服务 8086（购物车/订单/支付/售后/资金/营销 + 定时任务）
java -jar aolo-admin/target/aolo-admin-0.0.1-SNAPSHOT.jar                        # BFF 聚合层 8082（看板/导出只读聚合 + 健康检查）
java -jar aolo-notify-service/target/aolo-notify-service-0.0.1-SNAPSHOT.jar      # 通知微服务 8083（WS + 通知域 REST）
java -jar aolo-gateway/target/aolo-gateway-0.0.1-SNAPSHOT.jar                    # 独立网关 8081（dev 默认转发 8082/8083/8084/8085/8086）
```

- 数据库/Redis 连接在 `aolo-account-service`、`aolo-product-service`、`aolo-trade-service`、`aolo-admin`、`aolo-notify-service` 各自的 `src/main/resources/application-dev.yml`（本地文件，不提交）；Phase 3.6 起各服务数据源分别指向独立 schema：account→`aolo_account`、product→`aolo_product`、trade→`aolo_trade`、admin-bff→`aolo_bff`（只读视图层）、notify→`aolo_notify`（本地首次需执行 `db/v5_domain_schemas.sql` 迁移，或直接运行 `scripts/sync-local-db.ps1` 一键重建含分域 schema 的种子库）；网关下游地址可用环境变量 `AOLO_GATEWAY_BACKEND_URI` / `AOLO_GATEWAY_NOTIFY_URI` / `AOLO_GATEWAY_ACCOUNT_URI` / `AOLO_GATEWAY_PRODUCT_URI` / `AOLO_GATEWAY_TRADE_URI` 覆盖（dev 默认 `http://127.0.0.1:8082` / `8083` / `8084` / `8085` / `8086`）；backend/product-service/trade-service/notify 经 `AOLO_ACCOUNT_SERVICE_BASE_URL`（dev 默认 `http://127.0.0.1:8084`）调用账户服务内部 API，trade-service 经 `AOLO_PRODUCT_SERVICE_BASE_URL`（dev 默认 `http://127.0.0.1:8085`）调用商品服务内部 API；本地上传目录 `./uploads`、访问地址默认相对路径（`AOLO_FILE_PUBLIC_BASE` 可设 `http://127.0.0.1:8081`）；Phase 4.1 起网关需连接共享 Redis 校验会话，本机首次启动前复制 `aolo-backend/aolo-gateway/src/main/resources/application-dev.yml.example` 为 `application-dev.yml` 并填本机 Redis 密码（`scripts/start-local.ps1` 缺失时会提示），`AOLO_GATEWAY_AUTH_ENABLED=false` 可应急关闭网关鉴权（默认 true，下游自校验仍生效）；Phase 4.2 起本地 dev 默认不启用 Nacos（静态上游），如需本地注册发现：先 `docker compose up -d nacos` 暴露 `127.0.0.1:8848/9848`，再以 `AOLO_REGISTRY_NACOS_ENABLED=true`（5 个服务）与 `AOLO_GATEWAY_DISCOVERY_ENABLED=true`（网关）启动（可选 `AOLO_REGISTRY_NACOS_IP`、`AOLO_REGISTRY_NACOS_SERVER_ADDR`/`AOLO_GATEWAY_DISCOVERY_SERVER_ADDR`，默认 `127.0.0.1:8848`）；Phase 4.3 起本地 dev 默认通知通道为 `redis-stream`（无需 RabbitMQ）；如需本地启用 MQ：先 `docker compose up -d rabbitmq`（暴露 `127.0.0.1:5672/15672`，账号 `aolo/aolo123456`），再以 `AOLO_NOTIFY_TRANSPORT=rabbitmq` 同时启动 trade-service 与 notify-service（两端必须一致；`RABBITMQ_HOST`/`RABBITMQ_PORT`/`RABBITMQ_USERNAME`/`RABBITMQ_PASSWORD` 可覆盖，默认 `127.0.0.1:5672`）。
- 通知域独立库（Phase 3.2）：先执行 `db/v4_notify_domain.sql`（创建 schema `aolo_notify` 并通过 `INSERT IGNORE` 迁移存量 `notification`，同时创建 `notify_outbox`）；本地 notify 的 `application-dev.yml` 需配置 `aolo.notify.datasource`（`jdbc-url` 指向 `aolo_notify`，`username`/`password`）；Phase 3.3 起 notify 不再连接业务主库（商家/RBAC 校验改调账户服务内部 API），仅保留 `aolo_notify` 单数据源；Docker 通过 `NOTIFY_MYSQL_DATABASE=aolo_notify`（默认）覆盖。通知生产走 `notify_outbox` → 投递器 `XADD aolo:notify:requested` → notify 消费组 `aolo-notify` 幂等写 `aolo_notify.notification` 并推送 `aolo:notify:push`。
- 账户域独立（Phase 3.3）：账户域 13 张表本阶段仍位于 `aolo` 库（演示种子与 BFF 看板只读聚合依赖），仅 `aolo-account-service` 打包 `aolo-account`/`aolo-auth` 并读写账户表；网关把三端 `/auth/**`、`/profile`、`/password`、`/api/member/addresses/**`、`/api/merchant/{roles,store,sub-accounts/**,penalties}`、`/api/platform/{rbac,accounts,merchant-accounts,merchants,penalties,audit-logs,audit-history}` 与 `/api/public/merchant/apply` 路由到 `account:8084`；其余服务经 `AccountInternalClient` 调 `/internal/account/**`（商家可用/审核状态/权限/角色实时校验，商家名称/买家昵称/店铺展示走 Redis 5s 短缓存 `aolo:cache:v1:account-client:*`，账户域变更按前缀失效）；核心单体保留三端 Sa-Token 登录拦截 + RBAC 规则 + 平台审计（权限与审计经内部 API），`aolo-admin`/`aolo-integration` 已移除 `aolo-account`/`aolo-auth` 依赖；`/internal/**` 不经网关暴露。
- 商品域独立（Phase 3.4）：商品域 4 张表（`category`/`product`/`product_sku`/`product_image`）本阶段仍位于 `aolo` 库，仅 `aolo-product-service` 打包 `aolo-product` 并独占读写（含库存原子 SQL）；网关把 `/api/public/{home,products,categories,stores}/**`、`/api/merchant/{products,files}/**`（例外 `/api/merchant/products/export` 仍归 backend 导出）、`/api/member/files/**`、`/api/platform/{product-audits,categories}/**`、`/uploads/**` 路由到 `product:8085`，`/demo/**` 静态演示图仍由 backend 提供；交易域经 `ProductInternalClient` 调 `/internal/product/**`：库存 `POST /inventory/{lock|release|confirm|restore}`（预占/释放/确认/回补，实时不缓存）+ 商品/规格/隐藏分类只读（Redis 5s 短缓存 `aolo:cache:v1:product-client:*`，商品/分类/店铺/商家变更按前缀失效）；product-service 内置 Sa-Token/RBAC/平台审计安全层与商品域账户端口适配；`aolo-admin`/`aolo-integration` 已移除 `aolo-product` 依赖，看板/导出的商品计数/分类/商品列表改走 `DashboardMapper`/`ExportMapper` 只读 SQL（BFF 只读聚合）；`/internal/**` 不经网关暴露。
- 交易/资金域独立（Phase 3.5）：交易域 28 张表 + `notify_outbox` 本阶段仍位于 `aolo` 库，仅 `aolo-trade-service` 打包 `aolo-trade` + `aolo-integration` 并独占读写（含账户/商品内部 API 的端口适配、`NotifyOutboxRelay` 与订单超时/自动确认收货/售后超时定时任务）；网关把 `/api/member/{cart,checkout,orders,payments,after-sales,reviews,favorites,coupons,seckill}/**`、`/api/merchant/{orders,after-sales,reviews,finance,settlements,withdrawals,commissions}/**`、`/api/platform/{orders,after-sales,coupons,banners,seckill,commission-rule,commission-records,settlements,withdrawals,finance}/**`、`/api/public/{banners,seckill,payments}/**`、`/api/public/products/{productId}/reviews`（优先于商品域 `/api/public/products/**`）路由到 `trade:8086`；**BFF 导出例外** `/api/merchant/{products,orders,after-sales,settlements}/export`、`/api/{platform,merchant}/dashboard/**`、`/api/public/health`、`/demo/**` 仍归 backend；`aolo-admin` 移除 `aolo-trade`/`aolo-integration` 依赖并移除 `@EnableScheduling`，仅保留看板与导出控制器，交易数据（订单/售后/佣金/结算单明细/趋势）全部由 `DashboardMapper`/`ExportMapper` 只读 SQL 聚合、商家身份校验经 `AccountInternalClient`；trade-service 内置三端 Sa-Token/RBAC/平台审计安全层；无 `/internal/trade/**` 接口。
- 数据层收口（Phase 3.6）：账户域 13 表 / 商品域 4 表 / 交易域 28 表（含 `notify_outbox`）分别迁入同实例独立逻辑 schema `aolo_account` / `aolo_product` / `aolo_trade`，仅各自服务打包对应域代码并独占读写（数据源默认只指向自有 schema，compose 可用 `ACCOUNT_MYSQL_DATABASE`/`PRODUCT_MYSQL_DATABASE`/`TRADE_MYSQL_DATABASE` 覆盖）；`aolo-admin`（BFF）数据源指向只读视图层 `aolo_bff`（12 个视图映射三域表，看板/导出 SQL 零改动，MySQL 视图合并执行计划与直查基表一致）；遗留 `aolo` 库旧表保留只读窗口（不再有服务写入，`aolo.notification` 同）；`aolo_trade.order_sub`/`after_sale` 增加 `store_name` 店铺名称快照（下单/售后申请时固化，历史行回退账户服务查询，店铺改名不影响历史单据展示）；交易域平台通知收件人改经 `PlatformUserQueryPort` → 账户内部 API `/internal/account/platform/users/active-ids`（不再直读 `platform_user` 表）；迁移脚本 `db/v5_domain_schemas.sql` 幂等，支持存量迁移与 fresh 初始化。
- 三端分别在 `aolo-web` / `aolo-merchant` / `aolo-platform` 执行 `npm install && npm run dev`（`/api/ws` 代理到 `ws://127.0.0.1:8083`，其余 `/api`、`/demo`、`/uploads` 代理到网关 `http://127.0.0.1:8081`）；也可用 `scripts/start-local.ps1` 一键拉起 8084/8085/8086/8082/8083/8081 + 三端。
- 模块边界（Phase 3.1 / 3.3 / 3.4 / 3.5）：`aolo-trade` / `aolo-product` 仅依赖自身与 `aolo-common`；跨域访问走 `com.aolo.trade.port.*` 端口接口；共享客户端 `aolo-clients`（仅依赖 common）提供 `AccountInternalClient` / `ProductInternalClient`；`aolo-integration` 仅保留交易域端口 HTTP 适配（随 `aolo-trade-service` 打包）；`aolo-admin` 仅允许依赖 `common` + `clients` + 自身（看板/导出只读 SQL + 账户内部 API），不得依赖 `aolo-account`/`aolo-auth`/`aolo-product`/`aolo-trade`/`aolo-integration`；`aolo-account-service`/`aolo-product-service`/`aolo-trade-service` 分别为唯一允许打包账户域/商品域/交易域的模块；在仓库根目录执行 `node scripts/check-module-boundaries.mjs` 检查模块白名单与禁止跨模块 `mapper/entity` 直引（已接入 CI backend job）。网关与各服务统一生成/透传 `X-Trace-Id`（响应头 + 日志 `[%X{traceId:-}]`）。

## Docker 部署

```powershell
copy docker\env.example .env
# 修改 .env 中的密码；需要与本地服务并存时设置 GATEWAY_PORT/BACKEND_PORT/NOTIFY_PORT/ACCOUNT_PORT/PRODUCT_PORT/TRADE_PORT/WEB_PORT/MERCHANT_PORT/PLATFORM_PORT
docker compose up -d --build
```

- 访问：买家 `http://localhost:5173`、商家 `5174`、平台 `5175`、网关 `8081`、BFF 聚合层 `8082`、通知微服务 `8083`（`/actuator/health`）、账户域服务 `8084`、商品域服务 `8085`、交易/资金域服务 `8086`（`/api/public/health` 或 `/actuator/health`）；健康检查 `/api/public/health`。
- 首次启动按顺序执行 `db/*.sql` 建表，再导入 `docker/mysql-init/02-demo-data.sql` 演示数据（36 商家/36 店铺/432 商品/906 SKU/360 订单/73 售后/189 评价），随后由 `docker/mysql-init/05-domain-schemas.sh` 执行 `db/v5_domain_schemas.sql` 生成三域独立 schema 与 `aolo_bff` 只读视图；已有数据卷升级时需手动执行一次 `db/v5_domain_schemas.sql` 与 `db/v6_ops_monitor.sql`（v6 幂等，已拆分域时会同步 `aolo_account.platform_menu`）；不需要时删除该文件并 `docker compose down -v` 重建。
- 平台超管 `admin` 自动创建，密码由 `PLATFORM_ADMIN_PASSWORD` 控制（默认 `admin123`）；演示买家 `buyer01~08/123456`、商家 `merchant01~36/123456`。
- 演示图片在 `aolo-admin/src/main/resources/static/demo`，随 jar 打包并通过 `/demo/**` 访问；MySQL/Redis 仅内网，数据在 `mysql-data`/`redis-data` 卷。
- 三端 Nginx 反代 `/api/`、`/uploads/`、`/demo/` 到独立网关 `gateway:8081`（`docker/gateway.Dockerfile`，网关再按路径把 `/api/{member|merchant|platform}/notifications/**` 转给 `notify:8083`、账户域前缀转给 `account:8084`、商品域前缀与 `/uploads/**` 转给 `product:8085`、交易/资金/营销前缀与 `/api/public/products/{id}/reviews` 转给 `trade:8086`、其余（含 `dashboard/**` 与导出例外）转给 `backend:8082`）并做 SPA fallback；`/api/ws/` 由 Nginx 直通 `notify:8083`（WS 升级不经网关，`docker/notify.Dockerfile`）；account / product / trade / backend / notify / gateway 均使用 `docker` profile；上传目录 `./uploads` 挂载到 product-service（`/app/uploads`）。`/demo/**` 静态演示图仍在 backend 的 `static/demo`。Phase 4.1 起网关在转发前对 `/api/member/**`、`/api/merchant/**`、`/api/platform/**`（除登录/注册精确白名单）统一校验三端登录态：缺/畸形/跨端/已登出 token 直接返回 401 `{code:401,msg:"未登录或 Token 失效",data:null}`（不转发下游），可疑歧义路径 400，Redis 异常 fail-closed 503；`/api/public/**`、`/uploads/**`、`/demo/**`、`/api/ws/**` 与 OPTIONS 预检放行，各服务自身 Sa-Token/RBAC/业务校验（403/404 等）继续保留；网关 env 复用 `REDIS_*` 并支持 `AOLO_GATEWAY_AUTH_ENABLED=false` 应急关闭（需重启 gateway）。Phase 4.2 起新增 `nacos` 单机容器（`nacos/nacos-server:v2.4.3`，standalone + 内嵌存储，`NACOS_AUTH_ENABLE=false`，端口 `8848`/`9848`，卷 `nacos-data`）；account/product/trade/backend/notify（含 `backend2`）经 env `AOLO_REGISTRY_NACOS_ENABLED=true` + `AOLO_REGISTRY_NACOS_SERVER_ADDR=nacos:8848` 启动后异步自注册（失败只重试不阻塞启动，服务名取 `spring.application.name`）；网关经 env `AOLO_GATEWAY_DISCOVERY_ENABLED=true` + `AOLO_GATEWAY_DISCOVERY_SERVER_ADDR=nacos:8848` 每 5s 拉取 Nacos 健康实例（`http://ip:port`）并轮询转发（`upstream` 指标标签为发现实例 `ip:port`，Gauge `aolo_gateway_discovered_instances{route}`），Nacos 不可用/无健康实例/关闭发现时自动回退 `AOLO_GATEWAY_*_URI` 静态上游；Nacos 不作为服务/网关健康检查依赖。Phase 4.3 起新增 `rabbitmq` 单机容器（`rabbitmq:3.13-management-alpine`，默认账号 `aolo/aolo123456`，端口 `5672`/`15672`，卷 `rabbitmq-data`，healthcheck `rabbitmq-diagnostics -q ping`）；trade/notify 容器 env 默认 `AOLO_NOTIFY_TRANSPORT=rabbitmq` + `RABBITMQ_HOST=rabbitmq`，trade `NotifyOutboxRelay` 仍从 `notify_outbox` 扫描 NEW（Redis 锁 + afterCommit 立即触发 + 500ms 兜底）→ 发布 `aolo.notify.exchange`/`notify.requested`（持久化 + publisher confirm）→ 成功标 SENT/失败原指数退避（10 次 FAILED）；notify `@RabbitListener` 手动 ACK：幂等落库（`uk_dedupe` 判重）→ `aolo:notify:push` 推送 WS，失败进 `aolo.notify.retry`（消息 TTL 默认 2s、最多重试 3 次）→ 耗尽进 `aolo.notify.dlq`（管理台 15672 可查/清理，应用指标 `aolo_notify_mq_consumed_total`/`aolo_notify_mq_retry_total`/`aolo_notify_mq_dlq_total`）；RabbitMQ 不作为 trade/notify 健康检查依赖；`AOLO_NOTIFY_TRANSPORT=redis-stream`（`.env` 或 compose env，同时作用于 trade/notify 后重建两端）可应急回退 Redis Stream 通道。
- 可观测性（`--profile observability`）：Prometheus 采集 `account:8084`、`product:8085`、`trade:8086`、`backend:8082`、`notify:8083`、`gateway:8081` 的 `/actuator/prometheus`（`docker/observability/prometheus.yml`，6 job）；Grafana 预置两个看板：`aolo-overview.json`「Aolo 后端总览」与 `aolo-microservices.json`「Aolo 通知域与网关（方案 B）」（18 面板：各服务 HTTP QPS/P95/状态、网关按路由/上游转发与耗时、网关鉴权拒绝按端/原因、Nacos 发现实例数按路由与 5 分钟上游故障切换次数、WS 在线/推送/离线/握手拒绝、通知 HTTP、Outbox 待发布积压/已发布/失败、MQ 消费结果与推送/重试入队/死信 DLQ、JVM/Hikari；改看板 JSON 后 `docker compose restart grafana` 重载）。2026-12-21 起 Prometheus（9090）/Grafana（3000）宿主机端口仅绑定 `127.0.0.1`（`PROMETHEUS_PORT`/`GRAFANA_PORT` 可覆盖，Grafana 后台管理仍用 `admin` / `GRAFANA_PASSWORD` 登录）；Grafana 默认简体中文 + 浅色主题 + `auth.proxy`（BFF 注入 `X-WEBAUTH-USER: aolo-ops-viewer`，自动创建 Viewer 只读用户）+ 关闭匿名访问与 Live（`GF_LIVE_MAX_CONNECTIONS=0`）；告警规则由 `docker/observability/grafana/provisioning/alerting/rules.yml` 预置 7 条中文规则（服务不可用、网关 5xx 比例过高、网关鉴权拒绝激增、网关上游故障切换、通知 Outbox 待发布积压、通知 Outbox 发布失败、通知消息进入死信队列）。平台端超管登录后从侧栏「运维 → 运维监管」进入 `/ops`：顶部 4 个状态摘要 + 两张 Grafana 看板 iframe（`/api/ops/grafana/**` 同源代理，不透传浏览器 Cookie、仅以 `auth.proxy` 头认证，避免同机 `localhost` 残留 Grafana 会话 Cookie 触发 403；代理直接应答 Grafana 前端的 `POST /api/user/auth-tokens/rotate`（返回 200 并续期 `grafana_session_expiry`），避免宿主 `localhost` 残留的过期 Grafana 管理台 Cookie 触发 401→刷新死循环；看板内嵌 `kiosk`、30s 自动刷新）+ 「告警中心」表格（展示 firing/pending 活动告警、中文状态/级别/触发时间，空态显示已配置规则总数）；接口 `GET /api/platform/ops/status`、`GET /api/platform/ops/alerts`、`POST|DELETE /api/platform/ops/embed-ticket` 需平台登录 + 权限点 `platform:ops:view` + `SUPER_ADMIN` 双重校验；内嵌票据为 HttpOnly Cookie `AOLO_OPS_TICKET`（`Path=/api/ops`、`SameSite=Lax`、默认 1h），退出登录调用 `DELETE /api/platform/ops/embed-ticket` 按超管整批吊销；`/api/ops/**` 网关放行登录校验，仅凭票据访问 BFF 代理（无票据/已吊销返回 401 JSON）；平台端口非 5175 时启动前设置 `AOLO_OPS_GRAFANA_ROOT_URL=http://localhost:<PLATFORM_PORT>/api/ops/grafana/`，已有数据卷需执行 `db/v6_ops_monitor.sql` 并重建 backend/platform/grafana。
- 单体水平扩展（可选）：`docker compose --profile scale up -d backend2` 启动第二后端实例（Phase 4.2 起自动注册为 `aolo-backend` 第二实例，网关经 Nacos 发现自动轮询；未启用发现时可在 `.env` 设 `AOLO_GATEWAY_BACKEND_URI=http://backend:8082,http://backend2:8082` 后重建 `gateway` 静态多上游回退）；4 个定时任务已用 Redis 分布式锁防重（trade-service 3 个：订单超时/自动确认收货/售后超时 + product-service `FileCleanupTask`），上传目录为 product-service 共享卷或 OSS；重建/替换 `gateway`（或 `account`/`product`/`trade`/`backend`/`notify`）容器后如三端返回 502，执行 `docker compose restart gateway web merchant platform` 刷新容器 DNS 解析。
- Phase 3.3~3.6 备注：`OrderConcurrencyTest` 已迁至 `aolo-trade-service`（`mvn -pl aolo-trade-service -am test -Dtest=OrderConcurrencyTest -Dsurefire.failIfNoSpecifiedTests=false`），运行前需先启动本地 `aolo-account-service`（8084）与 `aolo-product-service`（8085），可用 `AOLO_ACCOUNT_SERVICE_BASE_URL`/`AOLO_PRODUCT_SERVICE_BASE_URL` 指向测试实例；Phase 3.6 起账户/商品/交易表已迁独立逻辑 schema（`aolo_account`/`aolo_product`/`aolo_trade`），`OrderConcurrencyTest` 夹具以跨 schema 限定名写 `aolo_account`/`aolo_product` 夹具（root 权限），交易表走测试上下文数据源 `aolo_trade`；BFF 看板/导出的商家、商品、分类、订单、售后、佣金、结算单明细计数/列表均为 `DashboardMapper`/`ExportMapper` 只读 SQL，经 `aolo_bff` 只读视图层聚合；BFF 导出路径 `/api/merchant/{products,orders,after-sales,settlements}/export` 虽落在交易/商品域前缀下，但由 backend 导出控制器提供（网关已做例外）。
- 本地已验证：432 张商品图、首页/商品/店铺/Banner、三端登录与看板正常；Docker 镜像与种子已更新，待 Docker Desktop 引擎启动后复验。
- 常用命令：`docker compose logs -f backend`、`docker compose down`（保留数据）、`docker compose down -v`（清空数据）。

## 接口自动化与账号

```powershell
node tests/api/run.mjs          # 只读回归（38 项）
node tests/api/run.mjs --write  # 购物车→下单→Mock 支付→仅退款（45 项）
node tests/api/load.mjs         # 轻量压测（默认 200 请求 / 并发 20）
node tests/api/gateway-auth.mjs # 网关统一鉴权 e2e（13 项，默认 AOLO_BASE_URL=http://127.0.0.1:8081）
node tests/api/nacos-discovery.mjs # Nacos 注册发现 e2e（5 项，默认 AOLO_NACOS_URL=http://127.0.0.1:8848、AOLO_BASE_URL=http://127.0.0.1:8081）
node tests/api/rabbitmq-notify.mjs # RabbitMQ 通知链路 e2e（5 项，默认管理台 http://127.0.0.1:15672、AOLO_BASE_URL=http://127.0.0.1:8081；需 rabbitmq 传输模式；队列空闲采用 /get 实时探测 + 管理台统计收敛，规避统计聚合滞后）
```

- 报告写入 `.tmp/api-report.json`，可用 `AOLO_BASE_URL` / `AOLO_API_REPORT` 覆盖。
- 账号：买家 `buyer01/123456`；商家 `merchant01~36/123456`；平台 `admin/admin123`。
- 本地开发没有公网支付回调时，支付状态接口会主动查询支付宝完成补偿；生产部署仍需配置可公网访问的 `ALIPAY_NOTIFY_URL`。
- `--write` 使用 `wbqa01/123456`，会新增已退款测试订单与已完成售后。

## 功能概览

| 领域 | 能力 |
|---|---|
| 认证与权限 | 三端 Sa-Token 登录态隔离；商家子账号与角色；平台 RBAC、菜单、审计日志；会话 Redis 化 |
| 商品与店铺 | 三级分类（禁用级联隐藏商品）；SPU/SKU、审核、上下架；商品图片上传与配额；一商家一店、固定运费 + 满额包邮 |
| 交易 | 购物车、结算预览、`requestId` 幂等下单、按店铺拆单、库存原子预占、Mock/支付宝沙箱支付、超时关单、确认收货 |
| 售后与退款 | 仅退款/退货退款、商家处理、平台仲裁、超时自动同意（默认 7 天可配）、平台强关退款与失败重试 |
| 营销 | 优惠券、Banner、秒杀（限购/并发/库存预占）、评价、收藏 |
| 平台治理 | 商家入驻审核与启停、商品审核、订单监管、佣金规则与结算、违规处罚 |
| 运维监管 | 仅平台超管可见：免二次登录内嵌 Grafana 中文看板（后端服务总览 / 通知域与网关）+ Grafana Alerting 中文告警中心（7 条规则，firing/pending 状态与触发时间），BFF 同源只读代理 + 短期 HttpOnly 票据，退出登录吊销 |
| 工程化 | Redis 公开目录缓存与精准失效、traceId、健康检查、慢 SQL 日志、接口契约与压测、Docker Compose、GitHub Actions CI |

## 联调约定（核心）

1. 请求前缀：`/api/public/**` 免登录；`/api/member/**`、`/api/merchant/**`、`/api/platform/**` 需对应端 Token（网关转发前统一校验登录态，401；各服务继续做 RBAC/业务校验，403/404）。
2. Token：登录返回 `data.token`，请求头 `Authorization: Bearer <token>`，三端不通用。
3. 响应：`{ code, msg, data }`；业务错误多为 HTTP 200 + 非 200 `code`；未登录/无权限为 401/403。
4. 金额为 number，时间为 ISO-8601；分页参数 `pageNum`、`pageSize`（最大 100）。
5. 结算/下单：`GET /api/member/checkout/preview?cartItemIds=1,2`；`POST /api/member/orders` 传 `{ requestId, addressId?, remark? }`，相同 `requestId` 幂等。
6. 支付：`POST /api/member/orders/{orderNo}/pay`，查询 `GET /api/member/payments/{orderNo}`；买家按子订单确认收货。
7. 运费：店铺 `shippingFee` / `freeShippingThreshold`，结算与订单写运费快照；优惠券只抵商品金额。
8. 售后超时：商家超 `app.after-sale.auto-approve-days`（默认 7 天）未处理自动同意；仅退款自动退款，退货退款转 `WAIT_BUYER_RETURN`。
9. 平台强关：仅 `TO_SHIP` 子订单可关闭，创建 `REFUND_ONLY` 售后并退款，成功回补库存/释放预占/作废未结算佣金；失败可重试。
10. 其他：开发跨域仅放行 `localhost:5173/5174/5175`；响应头含 `X-Trace-Id`；`GET /api/public/health` 返回 DB/Redis 状态。
11. 优惠券范围：`PLATFORM` 券作用于全单；`STORE` 券只作用于 `storeId` 对应店铺商品，门槛按该店铺小计计算，折扣也只分摊到该店铺子单。

## 已知限制

- 一商家一店铺；真实微信支付未接入，退款依赖 Mock/支付宝沙箱，失败需平台在售后列表重试。
- 佣金仅对新支付订单生成，历史订单无记录。
- 公开目录缓存：详情 60 秒、列表/店铺商品 2~5 分钟，写操作主动失效；下单/支付以实时库存为准。
- 上传文件默认在运行目录 `uploads/`（由 product-service 落盘并经 `/uploads/**` 提供访问），可用 `AOLO_FILE_*` 环境变量覆盖。
- 定时任务每 60 秒扫描超时订单，关单最多延迟约 1 分钟；商品 `detailHtml` 需前端做 XSS 清洗。

## 文档与工具

- 接口定义：`docs/openapi-all.json`（权威全量）、`docs/api-v1.md`（V1 基线）；Swagger UI：`http://127.0.0.1:8082/swagger-ui/index.html`；专题：`docs/t1215-funds-design.md`、`docs/t1216-ux-design.md`、`docs/plan-b-microservices.md`（含 §20 Phase 4 收尾总结、应急开关与回滚清单、最终验收、§21 超管「运维监管」页）、`docs/phase3-domain-split-design.md`（Phase 3 按域拆分设计评审稿）、`docs/phase4-gateway-auth-design.md`（Phase 4.1 网关统一鉴权设计与验收）、`docs/phase4-nacos-discovery-design.md`（Phase 4.2 Nacos 单机注册发现设计与验收）、`docs/phase4-rabbitmq-notify-design.md`（Phase 4.3 RabbitMQ 通知通道设计与验收）、`docs/perf-report.md`
- Apifox 同步：`python .tmp/apifox_sync.py`（脚本与 Token 不提交），详见 [docs/apifox-sync.md](docs/apifox-sync.md)
