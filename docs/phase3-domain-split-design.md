# Phase 3 设计：按业务域拆分（账户 / 商品 / 交易）

> 2026-12-17｜作者：Trae｜状态：**Phase 3 全部完成：3.1 边界收口（12-16）、3.2 通知域归属 notify（12-17）、3.3 账户域独立 account-service（12-17）、3.4 商品域独立 product-service + 库存边界（12-17）、3.5 交易/资金域独立 trade-service + admin-bff 收敛（12-17）、3.6 数据层收口：三域独立 schema + BFF 只读视图层 + 订单/售后店铺名称快照（12-17）**｜上游：`docs/plan-b-microservices.md`（方案 B 通知域独立 + 方案 C 单体多实例化，§10）
> 关联：`docs/openapi-all.json`（对外接口契约已固定，拆分过程中路径与响应不变）、`docs/perf-report.md`（基线）、`README.md`（部署与模块总览）。

## 1. 背景、目标与范围

**已完成的基础（方案 B / C）**
- 通知域已独立为 `aolo-notify-service`（8083：WebSocket 推送 + 三端通知 REST），通过 Redis Pub/Sub 解耦，可多实例。
- 独立网关 `aolo-gateway`（8081）：REST 统一入口、按路径路由、支持多上游轮询与连接失败切换。
- 单体 `aolo-admin`（8082）已完成多实例化验证：4 个 `@Scheduled` 任务 Redis 分布式锁防重、SLA 阈值跨实例一致、会话/限流/缓存共享 Redis、上传走共享卷/OSS。
- 可观测：Prometheus 采集三服务 + Grafana 看板（后端总览 + 通知域与网关）。

**Phase 3 目标**
- 把模块化单体沿业务域拆为可独立部署、独立演进的服务与数据所有权：**账户域（含认证/RBAC）、商品域、交易域（含资金/营销）**，通知域已完成拆分。
- 明确**服务边界、数据表归属、跨域调用与事件、分阶段迁移路线、风险与回滚**；评估最小试点（推荐：通知域独立库）。
- **不在本期**：不改业务代码、不迁数据、不新增中间件。

## 2. 现状盘点（基于当前代码实测）

### 2.1 Maven 模块与职责

| 模块 | 职责 | 编译依赖（com.aolo） | 现状定位 |
|---|---|---|---|
| `aolo-common` | 统一响应/异常、分页、Redis 缓存、限流、审计/慢 SQL 拦截、TraceId、Micrometer 指标 | 无 | 基础设施（被所有模块依赖） |
| `aolo-account` | `member`（买家）、`merchant`（商家/子账号/店铺/入驻/处罚）、`platform`（账号/RBAC/审计历史） | common | 账户域候选 |
| `aolo-auth` | 三端登录/注册/改密、Sa-Token 配置、接口权限拦截（`ApiPermissionService`）、平台审计、超管初始化 | common, account | 账户域认证能力（不建议单独成服务） |
| `aolo-product` | 类目、SPU/SKU/图片、文件存储（本地/OSS）、商城首页聚合、商家商品管理 | common, account | 商品域候选 |
| `aolo-trade` | 购物车、订单、支付、库存预占、售后/退款、资金（佣金/结算/提现/钱包）、营销（券/秒杀/Banner）、评价/收藏、通知落库 | common, account, product | 交易域候选（体量最大） |
| `aolo-admin` | 启动入口 + `dashboard` / `export` / `file` 聚合控制器 | account, auth, product, trade | 聚合层（BFF） |
| `aolo-notify-service` / `aolo-gateway` | 通知域（WS + REST）、API 网关 | 独立部署（不依赖上述业务模块） | 已完成拆分 |

```
编译依赖（箭头 = 依赖方向，现状）：
aolo-admin ──▶ aolo-auth ──▶ aolo-account
     │              │              ▲
     ├──▶ aolo-product ────────────┘
     └──▶ aolo-trade ──▶ aolo-product / aolo-account
（所有模块 ──▶ aolo-common）
```

### 2.2 跨模块代码耦合量化（import 计数）

| 来源 → 目标 | 次数 | 主要引用（Top） |
|---|---:|---|
| `aolo-trade → aolo-account` | 39 | `MerchantAccessService`×10、`Store/StoreMapper`×13、`MerchantPermissionService`×3、`Merchant/MerchantMapper`×4、`Member/MemberAddress/AddressVO/MemberMapper/MemberAddressService`×6 |
| `aolo-trade → aolo-product` | 23 | `ProductMapper`×5、`ProductSkuMapper`×5、`Product/ProductSku` 实体×9、`CategoryService`×4 |
| `aolo-product → aolo-account` | 28 | `Store/StoreMapper`×12、`Merchant/MerchantMapper`×7、`MerchantPermissionService`×2、`MerchantAccessService`×2、`MerchantUser`×2、`StoreVO`×2、`AuditHistoryService`×1 |
| `aolo-auth → aolo-account` | 32 | 三端 `VO/Mapper/Entity`、`MerchantPermissionService`、`PlatformRbacService`、`PlatformAuditService` |
| `aolo-admin → aolo-trade / product / account` | 23 / 10 / 10 | 看板与导出聚合（订单、售后、结算、商品、类目、商家入驻/账号） |

**跨域 SQL JOIN 很少**：全库仅 `aolo-admin` 的 `DashboardMapper`（`order_item/order_sub JOIN product` ×2）与 `ExportMapper`（`product_sku JOIN product` ×1）。业务模块内部基本不跨域 JOIN，拆域的主要阻力是 **Java 层直接引用 Mapper/Entity/Service** 与 **库存强一致写**，不是 SQL 联表。

### 2.3 数据表归属（45 张表）

| 域 | 表（数量） | 关键强一致/跨域点 |
|---|---|---|
| 账户域（account + auth） | `member`、`member_address`、`merchant`、`merchant_apply`、`merchant_user`、`merchant_penalty`、`store`、`platform_user`、`platform_role`、`platform_menu`、`platform_role_menu`、`platform_audit_log`、`audit_history`（13，含无实体映射的 `platform_role_menu`） | 三端身份、商家/店铺状态是商品与交易域的高频校验源 |
| 商品域（product） | `category`、`product`、`product_sku`、`product_image`（4） | **`product_sku.stock` / `locked_stock` 在商品域，但下单/取消/退款/秒杀由交易域原子增减**（当前 `trade→product` 最核心耦合）；订单/售后没有店铺名称快照，仅存 `store_id/merchant_id`，列表需查 `store` |
| 交易域（trade） | `order_main`、`order_sub`、`order_item`、`payment`、`payment_notify_log`、`stock_reservation`、`refund_record`、`after_sale`、`after_sale_item`、`after_sale_log`、`after_sale_sla_config`、`cart_item`、`coupon`、`member_coupon`、`banner`、`seckill_activity`、`seckill_item`、`seckill_record`、`product_favorite`、`product_review`、`commission_rule`、`commission_record`、`merchant_account`、`merchant_wallet_log`、`settlement_bill`、`settlement_item`、`withdrawal_apply`、`notification`（28） | 交易/资金/售后强事务；`seckill_item.seckill_stock` 与 SKU 库存联动；`notification` 表目标归属通知域 |
| 通知域（notify） | `notification`（已在独立服务读写，当前共享同一库） | 目标独立 schema；落库路径改为事件驱动 |

> 数据规模参考（当前种子+留痕）：36 商家 / 1290 商品 / 2691 SKU / 361 订单 / 74 售后，迁移窗口与对账成本低。

### 2.4 异步与定时任务现状

- 唯一跨服务事件：通知落库后的 `NotificationPushPublisher` → Redis Pub/Sub `aolo:notify:push` → notify 下发（无持久化队列，前端 60s 轮询兜底）。
- 定时任务 4 个（均已有 Redis 锁）：`OrderTimeoutTask`、`AutoConfirmReceiptTask`、`AfterSaleTimeoutTask`（trade）、`FileCleanupTask`（product）。
- 无消息队列、无分布式事务框架、无服务注册中心（网关静态路由）。

## 3. 目标架构

```
                       三端前端 Nginx（5173/5174/5175）
                       ├─ /api/ws/ ───────────────▶ notify-service :8083（WS + 通知 REST + 通知落库）
                       └─ 其余 /api/、/uploads/、/demo/ ─▶ gateway :8081（多上游轮询 / 失败切换）
                              │
                              ├─ /api/{端}/notifications/** ─────────────▶ notify-service
                              ├─ /api/*/auth/**、/profile、/password、/rbac/**、
                              │   /merchant 商户/店铺/子账号/入驻/处罚、/platform/accounts ─▶ account-service
                              ├─ /api/public/**（类目/商品/店铺首页/首页聚合）、
                              │   /api/merchant/products/**、/platform/product-audits/**、
                              │   /api/*/files/**、/categories/**（平台类目管理） ─────────▶ product-service
                              ├─ /api/member/{cart,orders,after-sales}、/merchant/{orders,after-sales,finance,withdrawals}、
                              │   /api/platform/{orders,after-sales,withdrawals,settlements,commissions,coupons,seckill,banners}、
                              │   payments、reviews ─────────────────────────────────────▶ trade-service
                              └─ /api/platform/{dashboard,finance 报表/导出,audit-logs,audit-history,merchants 治理视图} ─▶ admin-bff（聚合层）

  共享基础设施：MySQL（→ 按域分 schema/库）、Redis（会话/限流/缓存/PubSub）、对象存储（OSS 或共享卷）、Prometheus + Grafana
```

### 3.1 服务边界与所有权

| 服务 | 负责能力 | 拥有的数据表 | 同步依赖（目标） | 发布/订阅事件（目标） |
|---|---|---|---|---|
| **notify-service**（已有，Phase 3.2 补齐所有权） | 通知落库、三端通知 REST、WS 推送、多实例广播 | `notification`（独立 schema `aolo_notify`） | 只读校验改调 account/product? 现状只读 6 张账户/RBAC 表 → 阶段 3.3 起改为 account-service 内部 API + Redis 短缓存 | 订阅 `aolo:notify:requested`（新建通知）；发布 `aolo:notify:push`（保持现状） |
| **account-service**（account + auth 合并） | 三端账号/登录/注册/改密、会员地址、商家/子账号/店铺/入驻/处罚、平台 RBAC/菜单/审计、超管初始化 | 账户域 13 张表 | 无（最上游） | 发布 `merchant.status.changed`、`store.updated` 等（供 product/trade 缓存失效与冗余更新） |
| **product-service** | 类目、SPU/SKU/图片、文件上传（本地/OSS）、商城首页聚合、商家商品管理、商品审核记录 | 商品域 4 张表 + 库存字段（`product_sku.stock/locked_stock`） | account-service（商家/店铺状态、商家权限校验走内部 API + 本地缓存） | 发布 `product.audited`、`product.off_shelved`（供 trade 校验/缓存失效）；库存以内部原子 API 为主 |
| **trade-service** | 购物车、订单/支付/预占、售后/退款、资金（佣金/结算/提现/钱包）、券/秒杀/Banner、评价/收藏、SLA 配置、订单/售后定时任务 | 交易域 28 张表（除 `notification`） | account-service（商家访问校验、收货地址、店铺展示信息）、product-service（商品/规格/类目查询、**库存预占/确认/释放**） | 发布 `order.created/paid/closed`、`after_sale.*`、`settlement.*`、`withdrawal.*`、`notify.requested`；订阅 `merchant.status.changed`（商家停用拦截）等 |
| **admin-bff**（`aolo-admin` 保留） | 平台看板、财务报表/导出、审计日志查询等跨域聚合 | 无自有业务表（或只读模型表） | 聚合调用各服务 API / 读模型（Phase 3.4 前可临时只读多库） | 消费领域事件构建读模型（可选） |

> 评价/收藏（`product_review`、`product_favorite`）当前在 `trade.review`，依赖“订单完成才可评价”的校验；初版随 trade-service，后续可评估迁 product-service（列为决策点）。

### 3.2 依赖与边界原则

1. **依赖单向无环**：`trade → product → account`；`account` 不依赖业务域；`notify` 只依赖事件与内部 API；禁止反向依赖与跨服务 Mapper/Entity 直引。
2. **数据私有**：每个服务只读写自己的库/schema；跨域读走内部 API（批量接口 + Redis 短缓存）或本地副本/读模型；跨域写走命令 API 或可靠事件（Outbox + 幂等消费）。
3. **接口不变**：对外 REST 路径/契约以 `docs/openapi-all.json` 为准，拆分只在网关层按路径改路由，前端零改动（延续方案 B 的做法）。
4. **公共模块收敛**：`aolo-common` 只保留零业务语义的基础设施；跨服务共享 DTO 不放进 common，走各自 OpenAPI/内部契约。
5. **事务边界**：域内强事务（本地 DB）；跨域最终一致 + 幂等 + 补偿（Saga/重试/对账脚本）；定时任务锁继续复用 Redis。
6. **鉴权**：短期继续共享 Sa-Token Redis 会话（三端 `StpLogic` + `token-prefix: Bearer`，各服务自校验/读只读权限）；网关只做路由与透传 `X-Trace-Id`。是否演进为网关统一鉴权/JWT 留作决策点。

### 3.3 关键耦合点与处理策略

| 耦合点 | 现状（代码） | Phase 3 策略 |
|---|---|---|
| 商家访问校验（`NORMAL + APPROVED + deleted=0`） | `trade`/`product` 直接调 `MerchantAccessService`；notify 已用只读 SQL 复刻 | account-service 内部 API（批量校验/解析 `merchantId`）+ Redis 短缓存（5~30s）+ `merchant.status.changed` 失效 |
| 店铺/商家展示字段 | 订单/售后只存 `store_id/merchant_id`，列表经 `StoreMapper` 取名称 | 订单/售后落快照列（`store_name` 等，变更前下单记录不受改名影响）或批量查询 API；短期两者并行 |
| 会员收货地址 | `trade` 直接读 `MemberAddressMapper`/`AddressVO` | account-service 内部 API 查询地址；下单成功后订单地址快照（已有地址快照字段则保持） |
| 商品/规格/类目查询 | `trade` 直接读 `ProductMapper`、`ProductSkuMapper`、`CategoryService` | product-service 内部批量 API（按 skuId/productId 批量）+ Redis 缓存；`CategoryService` 改走内部 API/本地缓存 |
| **SKU 库存扣减/预占** | `product_sku.stock/locked_stock` 由 `trade` 的 `ProductSkuMapper` 原子 SQL 直接改；`stock_reservation` 在 trade；秒杀另有 `seckill_item.seckill_stock` | **库存能力归 product-service（或独立 inventory-service）**：对外提供原子接口 `reserve/confirm/release/rollback`（内部基于 `product_sku` + 预占记录）；trade 通过 `InventoryPort` 调用；秒杀库存同样走库存服务；并发一致性以现有 54 并发零超卖为门禁 |
| 商品审核历史 | `product` 调 `account.platform.audit.AuditHistoryService` | 归 account-service 通用审计：product-service 调内部 API 写入或发事件异步落审计 |
| 平台 RBAC 与接口权限 | `auth.ApiPermissionService` 读 `PlatformRbacService`；notify 用只读 SQL 复刻 | account-service 提供权限查询内部 API + 缓存；网关若做粗粒度拦截仅按路由前缀，细粒度仍在服务侧 |
| 通知落库 | trade `NotificationService` 写 `notification` 表 + 发事件 → Redis | trade 只发 `NotificationRequested` 事件（Outbox 持久化，含 `dedupe_key`）→ notify 消费落库（幂等）并推送；`notification` 表归 notify 独立 schema |
| 看板/导出跨域聚合 | `admin.DashboardMapper` 直接 JOIN `order_item/order_sub/product`；`ExportMapper` JOIN `product_sku/product`；导出服务直读会计/订单表 | 短期 admin-bff 保留多库只读账号；目标改为调用各服务 API 或消费事件建读模型（Phase 3.4/3.5） |
| 文件上传/访问 | product 提供 `FileStorageService`，admin-file 控制器复用；`/uploads/**` 走静态映射 | 文件能力保留 product-service（对象存储 OSS 公共 URL），网关路由 `/uploads/` 指向静态存储/OSS，或 product 提供读取；不阻塞首期拆分 |
| 定时任务 | trade 3 个 + product 1 个，均 Redis 锁 | 跟随各自服务；锁 key 不变；后续可加任务指标与锁续租（见 plan-b §10.4） |

### 3.4 数据拆分策略

1. **逻辑隔离先行**（推荐第一步）：同一 MySQL 实例下按域建 schema（`aolo_account` / `aolo_product` / `aolo_trade` / `aolo_notify`），每服务独立 DB 账号仅授权自有 schema；禁用跨 schema SQL；跨域读改内部 API。成本低、可快速暴露遗漏的跨域访问。
2. **物理分库**：按域拆实例/只读副本；迁移按表导出 + 校验（行数/金额/库存总量对账）；切换用“双写 → 影子读校验 → 切读 → 停旧写”四步，保留旧表只读窗口。
3. **跨域一致性**：域内本地事务；跨域事件用 **Outbox 表**（同库事务写业务表 + 事件表，后台轮询投递到 Redis Stream 或后续 MQ）+ 消费幂等键；失败重试与死信补偿；补偿型流程（取消/退款/回滚佣金）用编排式 Saga 明确定义各步幂等。
4. **缓存与会话**：Redis key 统一 `aolo:{domain}:` 前缀（现有 `aolo:rl:`、`aolo:notify:push`、`aolo:task:` 可保持兼容），必要时按域拆 Redis DB index；Sa-Token 会话短期共享，后续可集中到 account/auth。
5. **组织与仓库**：短期保留 Mono-repo 多模块（一个新模块 = 一个可部署服务，沿用 notify/gateway 的 Dockerfile 模式）；服务稳定后再评估独立仓库。

### 3.5 网关与部署

- 网关路由表按域扩展（静态路由即可，沿用 `GatewayRouter` 正则/前缀规则 + `UpstreamPool` 多实例）。
- 每域服务独立镜像 + compose 服务（可参考 `backend2` 的 `profile` 或统一编排）；Nginx 前端仍只代理到 `gateway` 与 `notify`。
- 可观测：Prometheus 每服务一个 job（`application` 标签分线），沿用 `aolo-microservices` 看板模式；新增跨服务 **TraceId 透传**（网关生成/透传 `X-Trace-Id`，各服务接入 MDC）。
- 建议后续用 Nginx `resolver`（Docker 内置 DNS）或服务发现替代静态 upstream，消除“重建网关容器需重启前端 Nginx”（见 plan-b §10.1 注意事项）。

## 4. 分阶段迁移路线（每阶段独立可回滚）

| 阶段 | 内容 | 关键验收 | 回滚 |
|---|---|---|---|
| **3.0 设计评审（本期）** | 本文档 + 决策点确认 | 评审通过，试点选定 | — |
| **3.1 边界收口（模块内防腐蚀）✅ 已完成（2026-12-16）** | 单体内引入端口接口（`InventoryPort`、`MerchantAccessPort`、`MemberAddressPort`、`StoreQueryPort`、`PlatformAuthorityPort`），把 `trade→product/account`、`product→account` 的 Mapper/Entity 直引改为端口接口调用（本地实现）；新增依赖检查（禁止跨模块 import `*.mapper`/`*.entity`）；网关/各服务统一 `X-Trace-Id` 透传 | `run` 38/38、`funds` 14/14、`sla-ws` 10/10、`security` 9/9 全绿；依赖检查通过；无行为变化 | `git revert` |
| **3.2 通知域完全归属 notify（推荐试点）✅ 已完成（2026-12-17）** | `notification` 表迁入独立 schema `aolo_notify`；trade 停止直写表，改为 Outbox 写 `NotificationRequested` 事件（含 dedupeKey）→ notify 消费落库 + 推送；`notification` 数据迁移脚本 + 对账 | 通知 REST/WS/推送回归（`sla-ws` 10/10、`funds` 通知断言、UI 烟测 5/5）；通知不丢不重；双写切换演练 | 保留旧表写入开关，切回单体直写 |
| **3.3 账户域独立（account-service）✅ 已完成（2026-12-17）** | account + auth 合并为独立服务；网关路由 `/auth/**`、`/profile`、`/password`、`/rbac/**`、商家/店铺/平台账号相关前缀；其余服务经 `AccountPort` → 内部 API + Redis 短缓存；notify 的 `MerchantAccessGuard`/`PlatformPermissionChecker` 改调内部 API | 三端登录、RBAC 403/401 口径、商家禁用/未审核拦截、越权测试全绿；`sla-ws`/`security`/`funds` 全绿 | 网关路由切回单体路径；服务保留旧实现（实现为 `git revert` 3.3 提交恢复单体聚合，见实施记录） |
| **3.4 商品域独立（product-service + 库存边界）✅ 已完成（2026-12-17）** | 商品/类目/文件/首页/商家商品接口迁出；库存原子接口（预占/确认/释放/回滚）落地，trade 经 `InventoryPort` 调 product（或独立 inventory）；订单/售后补店铺名称快照；admin 看板/导出先走多库只读或服务 API | `run`、`funds`、`sla-ws`、`security`、秒杀 54 并发零超卖、压测对比（`perf-report` 0 错误、P95 不劣化超阈值） | 库存接口保留本地实现开关；网关路由切回（实现为 `git revert` 3.4 提交恢复单体聚合，见实施记录） |
| **3.5 交易/资金域独立 + admin-bff 收敛 ✅ 已完成（2026-12-17）** | `trade-service` 独立（订单/支付/售后/资金/营销/评价）；admin 聚合层改为 BFF（只读 SQL 聚合）；物理分库与只读副本按需推进 | 全量回归 + 真栈验收 + 压测 + 公网复验 | 按阶段回滚；旧表只读窗口内可切回 |
| **3.6 数据层收口 ✅ 已完成（2026-12-17）** | 三域独立逻辑 schema（`aolo_account`/`aolo_product`/`aolo_trade`）+ admin-bff 只读视图层 `aolo_bff` + 订单/售后店铺名称快照 + 遗留 `aolo` 只读窗口；隐藏跨域读（`platform_user`）端口化 | 45 表迁移对账、遗留基线只读不变、写入只落分域 schema、快照改名隔离、BFF 视图对账/导出、全量回归 + 真栈 + 秒杀/压测、fresh 初始化校验 | `git revert` + 数据源切回 `aolo`（旧表只读窗口完整） |

**3.1 实施记录（2026-12-16 已完成，只重构不改行为）**

- **端口与适配**：`aolo-trade` 新增 `com.aolo.trade.port`：`InventoryPort`（lock/release/confirm/restore 库存原子接口）、`MerchantAccessPort`（商家账号可用校验/商家名称）、`MemberAddressPort`（地址列表/下单地址解析）、`StoreQueryPort`（店铺单个/批量）、`ProductCatalogPort`（商品/SKU 查询/隐藏分类）、`MemberQueryPort`（买家昵称）+ 端口 DTO（`StoreInfo/MerchantUserInfo/AddressInfo/MemberInfo/ProductInfo/SkuInfo`）与 `MerchantPermissions` 常量；`aolo-product` 新增 `com.aolo.product.port`：`StoreQueryPort`（店铺详情/商家首店/营业中且商家审核通过列表与搜索）、`MerchantAccessPort`（商家账号校验/商家信息）、`PlatformAuthorityPort`（审核历史写入）+ 端口 DTO（`StoreInfo` 字段与旧 `StoreVO` 一致，`/api/public/stores` 响应不变）与 `MerchantPermissions` 常量。
- **适配层**：新增 Maven 模块 `aolo-backend/aolo-integration`（包 `com.aolo.integration`，含 `integration.trade.*` 6 个适配器与 `integration.product.*` 3 个适配器），委托 account/product 域 Service/Mapper 实现端口；`aolo-admin` 依赖 `aolo-integration`，由 `@SpringBootApplication(com.aolo)` 自动扫描装配；后续 3.3/3.4 拆服务时仅需替换适配器为内部 HTTP 调用。
- **依赖收口**：`aolo-trade/pom.xml` 移除 `aolo-account`、`aolo-product` 依赖；`aolo-product/pom.xml` 移除 `aolo-account` 依赖（两者显式声明实际使用的 `sa-token-spring-boot3-starter`）；`aolo-backend/pom.xml` 新增模块与 dependencyManagement；`aolo-admin/pom.xml` 增加 `aolo-integration`。trade 17 个文件 / product 9 个文件跨模块引用全部迁至端口，`trade→account`、`trade→product`、`product→account` import 归零（由编译器强制）。
- **边界检查**：新增 `scripts/check-module-boundaries.mjs`（Node 22 零依赖）：按模块 import 白名单扫描 `aolo-backend/aolo-*/src/main/java`，并禁止跨模块直引 `*.mapper.*` / `*.entity.*`（`aolo-admin` BFF 聚合、`aolo-integration` 适配器、`aolo-auth→aolo-account` 同域合并例外）；违规打印文件行并 exit 1；已接入 `.github/workflows/ci.yml` backend job（Node 22 + 检查步骤在 `mvn package` 前）。
- **TraceId 统一**：网关 `GatewayProxyController` 入站校验/沿用合法 `X-Trace-Id`（`[A-Za-z0-9_-]{8,64}`），缺失/非法生成 32 位 UUID，写入 MDC 与响应头（含 `writeError` 错误响应）并转发下游；`notify` 新增本地 `TraceIdFilter`（不依赖 common）；gateway/notify 日志格式增加 `[%X{traceId:-}]`（与后端 `aolo-admin` 一致）。
- **验收结果**：本地（gateway 18080 → backend 18082 / notify 18083，备份 `.tmp/backup-local-pre-p31.sql` 已还原）`run` 38/38（`--write` 46/46）、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、`OrderConcurrencyTest` 4/4；Docker 真栈（重建 backend/notify/gateway 后经 5173 Nginx，备份 `.tmp/backup-docker-pre-p31.sql` 已还原）`run` 38/38、`funds` 14/14、`sla-ws` 10/10、`security` 9/9、UI 烟测 5/5；边界脚本 0 违规（负向探针可拦截）；traceId 无头生成/合法透传/非法重置/notify 直连透传及 gateway→backend/notify 日志同一 traceId 实测通过；Prometheus 三 job up、`aolo_gateway_requests_total` 有数据、Grafana 正常；对外 REST JSON 字段/状态码/错误文案不变。

**3.2 实施记录（2026-12-17 已完成，通知域完全归属 notify，Outbox + Redis Stream）**

- **数据层**：新增 `db/v4_notify_domain.sql`（幂等）：创建独立 schema `aolo_notify` 与 `aolo_notify.notification`（同结构含 `uk_dedupe`）；存量 `aolo.notification` 按主键 `INSERT IGNORE` 迁移并保留旧表只读窗口；`aolo` 库新增 `notify_outbox`（`event_id`/`event_type`/`dedupe_key` 唯一/`payload`/`status` NEW|SENT|FAILED/`retry_count`/`next_retry_at`/`last_error`/时间戳），并把存量通知的 `dedupe_key` 预登记为 `MIGRATED/SENT` 行避免迁移后重复补发。已接入 `docker/mysql-init/01-schema.sh`、CI api job、`scripts/sync-local-db.ps1`；Docker compose/env 增加 `NOTIFY_MYSQL_DATABASE=aolo_notify`。
- **trade 生产端**：`NotificationService` 不再写 `notification`、不再直发 Pub/Sub，改为与业务同事务写 `notify_outbox`（`NOTIFICATION_REQUESTED` 载荷含 receiver/type/title/content/bizNo/dedupeKey/createTime；Outbox `dedupe_key` 唯一键保持原去重口径）；新增 `NotifyOutboxRelay`：事务提交后异步立即触发 + 500ms 定时兜底，Redis 锁 `aolo:task:notify-outbox-relay` 防多实例并发，`XADD aolo:notify:requested` 成功标记 SENT，失败指数退避重试（最多 10 次后 FAILED 留待重放）；删除 trade 内旧 `Notification`/`NotificationMapper`/`NotificationCreatedEvent`/`NotificationPushPublisher`。
- **notify 消费端**：新增 `NotifyDataSourceConfig` 双数据源（默认 `spring.datasource` 仍只读业务库供账户/RBAC 守卫，`aolo.notify.datasource` 指向 `aolo_notify` 供通知 REST 与消费者）；`NotificationQueryService` 改用 `notifyJdbcTemplate`；新增 `NotificationEventConsumer`（`@Scheduled` 200ms 轮询 Redis Stream consumer group `aolo-notify`，`XGROUP CREATE MKSTREAM` 启动/丢失自愈 `NOGROUP`、`INSERT IGNORE` 按 `dedupe_key` 幂等落库、仅新增时计算未读数并发布 `aolo:notify:push`、失败不 ACK 留 pending、30s 空闲 pending 用 `XCLAIM` 回收到当前实例重试）；指标 `aolo_notify_outbox_pending/published/failed`（trade）与 `aolo_notify_stream_consumed{result}/push/claimed`（notify）。
- **契约与时序**：对外 REST/WS JSON 字段、路径、响应不变；通知由同步写表变为最终一致（本地实测 Outbox→Stream→notify 落库约 100~200ms，前端 WS 推送/60s 轮询兜底不变）；`tests/api/funds.mjs` 通知断言改为短轮询等待收敛（最多 4s），其余断言不变。
- **验收结果**：本机（gateway 18080 → backend 18082 / notify 18083，备份 `.tmp/backup-local-pre-p32-aolo.sql` / `-notify.sql` 已还原）：`run` 38/38、`funds` 14/14、`sla-ws` 10/10、`security` 9/9；旧表 `aolo.notification` 保持 10 行不变，新表 `aolo_notify.notification` 增量落库，`notify_outbox` 全部 SENT；专项：停 notify 后触发提现申请 → Outbox 立即 SENT 且事件在 Stream 排队（通知未落库），重启 notify 后自动追赶落库；手工注入重复事件（同 dedupeKey）→ 通知行数不变、`consumed{result=duplicate}` +1、pending=0。Docker 真栈（重建 backend/notify 镜像，全栈 healthy，经 5173 Nginx，备份 `.tmp/backup-docker-pre-p32-aolo.sql` / `-notify.sql` 已还原为 43/43/43 迁移基线）：`run` 38/38、`funds` 14/14、`sla-ws` 10/10（WS 推送未读 9→10、14→15）、`security` 9/9、UI 烟测 5/5（WS 推送 110ms）；旧表保持 43 行、新表 43→62、Outbox 62/62 SENT、Stream pending 0/lag 0；Docker 停 notify 期间提现申请事件 Outbox SENT + Stream 排 1 条，重启 notify 后追赶落库（62→63）且 pending/lag 归零；重复事件注入幂等（行数不变、duplicate +1）；Prometheus 三 job up、`aolo_notify_outbox_published_total` / `aolo_notify_stream_consumed_total` 有数据、Grafana 健康。
- **回滚**：旧表 `aolo.notification` 保留只读窗口（Docker 43 行/本机 10 行未删除）；如需回退 3.1 形态，`git revert` 3.2 提交并把测试/运行期 `aolo_notify.notification` 增量按主键回灌 `aolo.notification` 后重启旧版 notify（本次未保留双写开关，遵循「完全归属 notify、trade 停写旧表」目标）。

**3.3 实施记录（2026-12-17 已完成，账户域独立 account-service + 内部 API + 网关账户路由）**

- **独立服务**：新增 Maven 模块 `aolo-backend/aolo-account-service`（端口 `8084`，`AccountServiceApplication` 扫描 `com.aolo.account` + `com.aolo.auth` + `com.aolo.common`，`@MapperScan("com.aolo.account")`），打包 `aolo-account` + `aolo-auth`（三端登录/注册/改密、个人信息、买家地址、商家/子账号/店铺/入驻/处罚、平台 RBAC/账号/审计/审核历史）；新增 `docker/account.Dockerfile` 与 compose `account` 服务（`ACCOUNT_PORT=8084`，健康检查 `/api/public/health`）；`aolo-admin`、`aolo-integration` 移除 `aolo-account` / `aolo-auth` 依赖，`aolo-account-service` 成为唯一允许打包账户域实现的模块（`scripts/check-module-boundaries.mjs` 白名单同步收紧）。
- **网关路由**：`GatewayRouter` 新增 `ACCOUNT` 路由（`account` 上游池，`GatewayProperties.accountUri` / `AOLO_GATEWAY_ACCOUNT_URI`，dev `127.0.0.1:8084`、docker `account:8084`，指标 `route="account"`），规则：`/api/{member|merchant|platform}/auth/**`、`/profile`、`/password`；`/api/member/addresses/**`；`/api/merchant/{roles,store,sub-accounts/**,penalties}`；`/api/platform/{rbac/**,accounts/**,merchant-accounts/**,merchants/**,penalties/**,audit-logs,audit-history}`；`/api/public/merchant/apply`；其余 `/api/**`、`/uploads/**`、`/demo/**` 仍走 backend，`/api/*/notifications/**` 与 `/api/ws/**` 仍走 notify。`/internal/**` 不经网关暴露（网关 404）。
- **账户内部 API**：`aolo-account` 新增 `com.aolo.account.internal`（`/internal/account/**`，`AccountInternalService` 复用原 service/mapper，口径与拆分前完全一致）：商家账号可用校验（账号不存在 401、账号/商家禁用 403，文案原样）、商家主体/审核状态/名称/批量名称、店铺单个/批量/按商家/营业中且商家审核通过列表/关键词搜索、买家展示信息批量、收货地址列表与解析（404 收货地址不存在 / 400 请先选择收货地址）、平台/商家权限点与角色、审核历史写入、平台写操作审计落库（按 `userId` 回填 `username/role_key`，请求体密码脱敏沿用拦截器）。
- **端口适配与短缓存**：`aolo-integration` 新增 `com.aolo.integration.account.AccountInternalClient`（JDK `HttpClient` + `ObjectMapper` + `R.code` → 同码 `BizException` 映射 + `X-Trace-Id` 透传；配置 `aolo.account-service.base-url` / `AOLO_ACCOUNT_SERVICE_BASE_URL`），trade 4 个 + product 3 个账户域端口适配器全部改为内部 API 调用；商家可用/审核状态/权限/角色**不缓存**（禁用/改权即时生效），商家名称、买家昵称、店铺信息使用 Redis 短缓存 5s（`aolo:cache:v1:account-client:*`，账户域店铺/商家变更经 `CatalogCacheService.evictStoreChanged/evictMerchantChanged` 按前缀失效）。`aolo-admin` 看板/导出的商家访问校验改用 trade `MerchantAccessPort`；平台看板/导出的商家与入驻申请计数改用 `DashboardMapper` 只读 SQL（BFF 只读聚合，符合 §3.3 策略）。
- **核心单体安全层**：`aolo-admin` 新增 `com.aolo.admin.security`：`SaTokenConfig`（三套 `StpLogic` 共享 Redis 会话 + 三端登录拦截，白名单与拆分前一致）、`AoloStpInterface`、`ApiPermissionService`（平台/商家规则表与拆分前逐条一致，权限点经账户内部 API 实时查询）、`SaTokenExceptionHandler`（HTTP 401/403）、`PlatformAuditInterceptor` + `PlatformAuditFilter` + `PlatformAuditWebConfig`（平台写操作审计经账户内部 API 落库）；product/trade/admin-bff 的控制器与 `checkPermission` 口径不变。
- **notify 收敛**：`MerchantAccessGuard`、`PlatformPermissionChecker`、`NotificationWebSocketHandler.activeMerchantId` 全部改调账户内部 API（新增 notify 侧 `com.aolo.notify.account.AccountInternalClient`，失败 fail-closed / WS 握手拒绝 4401）；notify 移除业务库数据源，`NotifyDataSourceConfig` 仅保留 `aolo_notify` 单数据源，compose 注入 `AOLO_ACCOUNT_SERVICE_BASE_URL=http://account:8084`。
- **工程化**：`docker-compose.yml` 新增 `account` 服务并接入 `backend`/`backend2`/`notify`/`gateway`/`prometheus` 的 `depends_on`；`.github/workflows/ci.yml` 增加启动 account-service 与各服务 `AOLO_ACCOUNT_SERVICE_BASE_URL`/`AOLO_GATEWAY_ACCOUNT_URI`；`docker/observability/prometheus.yml` 新增 `aolo-account` job（4 job）；`aolo-microservices.json` 三服务看板过滤加入 `aolo-account-service`；`docker/env.example` 增加 `ACCOUNT_PORT=8084` 等；`scripts/start-local.ps1` 增加 8084 启动与等待；`OrderConcurrencyTest` 夹具改用 `JdbcTemplate` 写账户表（测试运行时依赖本地 account-service）。
- **数据所有权说明**：账户域 13 张表本阶段仍位于 `aolo` 库（演示种子与 BFF 看板只读聚合依赖），所有权由「仅 account-service 包含账户域代码/写入 + 其余服务一律经内部 API + notify 不再连接业务库」强制；按 §3.4 的独立 schema `aolo_account` / 独立 DB 账号与物理分库留待后续数据迁移阶段。
- **验收结果**：本机（account 18084 / backend 18082 / notify 18083 / gateway 18080；备份 `.tmp/backup-local-pre-p33-aolo.sql` / `-notify.sql` 已还原为 36 商家/9 买家/1 平台账号/10/10 基线）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项：账户路由与内部 API 22/22（三端 profile/店铺/角色/子账号/RBAC/审计/地址/公开入驻申请→审核通过→登录、`/internal/**` 网关 404 直连 200、traceId 透传响应头与 account 日志命中、店铺搜索命中 `aolo:cache:v1:account-client:*`、网关 `route="account"` 指标）；商家禁用/未审核/子账号禁用拦截 10/10（后端商品/订单接口、notify 通知 REST、WS 握手均按 403/4401 口径拦截，恢复后 200）；`OrderConcurrencyTest` **4/4**（真实跨服务调用账户内部 API）；`platform_audit_log` 同时记录账户域（`/api/platform/merchants/{id}/approve`、`/api/platform/accounts/**`）与后端经内部 API 落库（`/api/platform/after-sales/sla-config` 等）且操作人 `admin/SUPER_ADMIN` 正确。
- **Docker 真栈**：重建 `account`（新增）+ `backend` + `notify` + `gateway` 镜像，`docker compose --profile observability up -d` 全栈 healthy，重启前端与 Prometheus 刷新 DNS；经 5173 Nginx：`run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**（WS 推送未读 9→10、14→15）、`security` **9/9**、UI 烟测 `.tmp/pw/t1216-realtstack-smoke.mjs` **5/5**（WS 推送 227ms、三端 console 0）；专项：经 5173/网关内部 API 不外露（5173 落 SPA HTML、网关 404），traceId 在 account 容器日志命中，商家主体 DISABLED / 子账号 DISABLED 经网关后端接口、通知接口与 Nginx WS 均拦截 403/4401 并恢复 200（13/13）；Prometheus 4 job（account/backend/notify/gateway）全 up，`aolo_gateway_requests_total{route="account"}` 有数据，Grafana 健康；Docker 两库已还原为 36/9/1/43/43/361 基线，Docker Redis 已清空保存，observability 保持运行。
- **回滚**：`git revert` 3.3 提交即可恢复单体聚合形态（`aolo-admin` 重新依赖 `aolo-account`/`aolo-auth`、网关无 account 路由、notify 恢复只读校验）；对外 REST/WS 路径与响应未变、账户表结构未变，无数据迁移成本；旧 `aolo.notification` 只读窗口不受影响。

**3.4 实施记录（2026-12-17 已完成，商品域独立 product-service + 库存边界 + 商品域内部 API）**

- **独立服务**：新增 Maven 模块 `aolo-backend/aolo-product-service`（端口 `8085`，`ProductServiceApplication` 扫描 `com.aolo.productservice` + `com.aolo.product` + `com.aolo.common` + `com.aolo.client`，`@MapperScan("com.aolo.product")`，`@EnableScheduling` 承载 `FileCleanupTask`）：类目、SPU/SKU/图片、公开目录/店铺/首页、商家商品管理、平台商品审核与分类管理、文件上传（本地/OSS）与清理任务；新增 `docker/product.Dockerfile`（拷贝 `docker/demo-uploads` 与 `entrypoint.sh` 到共享上传卷）与 compose `product` 服务（`PRODUCT_PORT=8085`，健康检查 `/api/public/health`，共享卷 `./uploads:/app/uploads`）。
- **共享客户端模块**：新增 `aolo-backend/aolo-clients`（仅依赖 `aolo-common`）：`com.aolo.client.account.*`（从 `aolo-integration` 迁出账户内部 API 客户端与 DTO）+ `com.aolo.client.product.ProductInternalClient`（商品/规格/隐藏分类只读查询 + 库存原子操作）；原 `aolo-integration.account.*` / `integration.product.*` 删除，backend/product-service 统一复用。
- **商品内部 API（库存边界）**：`aolo-product` 新增 `com.aolo.product.internal`（`/internal/product/**`）：`POST /inventory/{lock|release|confirm|restore}`（复用 `ProductSkuMapper` 原子 SQL，返回影响行数；数量必须 >0）、`GET /products/{id}`、`POST /products/batch`、`GET /skus/{id}`、`POST /skus/batch`、`GET /categories/hidden`。库存归商品域所有，交易域 `InventoryPort`/`ProductCatalogPort` 适配器（`TradeInventoryAdapter`/`TradeProductCatalogAdapter`）改为经 `ProductInternalClient` HTTP 调用；只读商品/规格/隐藏分类使用 Redis 5s 短缓存（`aolo:cache:v1:product-client:*`，`CatalogCacheService.evictProductChanged/evictCategoryChanged/evictStoreChanged/evictMerchantChanged` 同时按前缀失效），库存原子操作与商家可用/权限校验不缓存。
- **网关路由**：`GatewayRouter` 新增 `PRODUCT` 路由与 `product` 上游池（`GatewayProperties.productUri` / `AOLO_GATEWAY_PRODUCT_URI`，dev `127.0.0.1:8085`、docker `product:8085`，指标 `route="product"`）：`/api/public/{home,products,categories,stores}/**`、`/api/merchant/{products,files}/**`（**例外：`/api/merchant/products/export` 仍归 backend BFF 导出**）、`/api/member/files/**`、`/api/platform/{product-audits,categories}/**`、`/uploads/**` → product-service；`/demo/**` 静态演示图仍由 backend 提供；`/internal/**` 不经网关暴露。
- **商品域安全层**：`aolo-product-service` 内置 `com.aolo.productservice.security`（与 core 单体同口径的 `SaTokenConfig` 三端会话校验、`AoloStpInterface`、`ApiPermissionService` 规则表、`SaTokenExceptionHandler`、平台审计拦截器/过滤器，权限与审计经账户服务内部 API）；`com.aolo.productservice.adapter` 提供商品域 `MerchantAccessPort`/`StoreQueryPort`/`PlatformAuthorityPort` 实现（经 `AccountInternalClient`，不再依赖 `aolo-account`）。`MemberFileController`（`/api/member/files/upload`）从 `aolo-admin` 迁入 `aolo-product`，文件上传与 `/uploads/**` 静态访问全部归 product-service；后台单体移除 `app.file` 配置与上传卷/OSS 环境变量。
- **核心单体收敛**：`aolo-admin` 移除 `aolo-product` 依赖（仅保留 `aolo-trade` + `aolo-clients` + `aolo-integration`）；`DashboardService`/`PlatformExportService`/`MerchantExportService` 的商家访问改用 trade `MerchantAccessPort`，商品计数/商品导出/分类读取改为 `DashboardMapper`/`ExportMapper` 只读 SQL（`CategoryNode`/`ProductExportRow`，BFF 只读聚合）；`aolo-admin` 安全层改用 `com.aolo.client.account.AccountInternalClient`；`OrderConcurrencyTest` 夹具改用 `JdbcTemplate` 写账户/商品表并校验 `product_sku` 库存，运行时依赖本地 account-service（8084）与 product-service（8085）。
- **工程化**：compose 新增 `product` 服务并接入 `backend`/`backend2`/`gateway`/`prometheus` `depends_on`（backend 注入 `AOLO_PRODUCT_SERVICE_BASE_URL=http://product:8085`，gateway 注入 `AOLO_GATEWAY_PRODUCT_URI=http://product:8085`，product 注入 `AOLO_ACCOUNT_SERVICE_BASE_URL=http://account:8084` 与文件/OSS 环境）；CI 增加启动 product-service 与各服务环境变量；Prometheus 新增 `aolo-product` job（5 job）；Grafana 微服务看板过滤加入 `aolo-product-service`；`docker/env.example` 增加 `PRODUCT_PORT=8085`/`AOLO_GATEWAY_PRODUCT_URI`/`AOLO_PRODUCT_SERVICE_BASE_URL`；`scripts/start-local.ps1` 增加 8085；`scripts/check-module-boundaries.mjs` 白名单收紧：`aolo-product-service` 为唯一允许打包 product 的模块，`aolo-admin`/`aolo-integration` 禁止 import `product`/`account`/`auth`，`aolo-clients` 仅允许 `common`。
- **数据所有权说明**：商品域 4 张表（`category`/`product`/`product_sku`/`product_image`）本阶段仍位于 `aolo` 库（演示种子与 BFF 看板/导出只读聚合依赖），所有权由「仅 product-service 打包商品域代码 + 库存原子 SQL 仅在其内部 + 交易域只经内部 API（含库存 lock/confirm/release/restore）」强制；`aolo_product` 独立 schema/物理分库与订单/售后店铺名称快照列留待后续数据迁移阶段（当前订单/售后仍按 `store_id` 经账户服务内部 API 取店铺名）。
- **验收结果**：本机（account 18084 / product 18085 / backend 18082 / notify 18083 / gateway 18080；备份 `.tmp/backup-local-pre-p34-*.sql` 已还原 36/1290/2691/167/360/10）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项 **32/32**（公开/商家/平台商品与分类路由、BFF 看板与商品导出只读 SQL、`/internal/product/**` 网关 404/直连 200、库存 lock/release 原子生效并回落、未登录 401/员工 403/经理 404 权限口径、traceId 在 product 日志命中、商家 DISABLED 403 拦截与恢复、真实图片上传与 `/uploads/**` 访问、会员头像上传、平台分类启停与无权限角色 403、分类写操作经内部 API 落审计、网关 `route="product"` 指标）；`OrderConcurrencyTest` **4/4**（库存原子操作跨服务调用）；秒杀 54 并发（9 买家×6 请求、库存 5、限购 1）**成功 5=库存、零超卖**、49 失败均 409（限购 25+售罄 24，RPS 47.04/P95 1130.84ms）；压测 0 错误（public 313.88 RPS/P95 74.47ms、dashboard 56.38/P95 453.58ms、checkout 预热后 avg 121.57ms/P95 156.63ms）。
- **Docker 真栈**：重建 `product`（新增）+ `backend` + `gateway` 镜像，`docker compose --profile observability up -d` 全栈 healthy，重启前端/Prometheus 刷新 DNS；经 5173 Nginx：`run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**（WS 推送 9→10 / 14→15）、`security` **9/9**、UI 烟测 **5/5**（WS 推送 212ms、三端 console 0）；专项 **32/32**（经 5173/网关内部 API 不外露、traceId 在 product 容器日志命中 `[p34trace-product-0001]`、库存原子接口、禁用拦截、真实上传与 `/uploads/**`、分类启停与 403、审计落库）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409（RPS 163.25/P95 310.14ms）；压测 0 错误（public 369.32 RPS/P95 58.14ms、dashboard 122.26 RPS/P95 137.54ms、checkout 预热后 8.44 RPS/avg 105.39ms/P95 122.56ms；较 §7/§9 基线 checkout 68~100ms 增加约 10~40ms，对应商品/账户内部 HTTP 调用跳数，仍在单机单轮波动区间，0 错误）；`aolo:cache:v1:product-client:*` 缓存键实测命中；Prometheus 5 job（account/product/backend/notify/gateway）全 up、`aolo_gateway_requests_total{route="product",upstream="product:8085"}` 有数据、Grafana 健康；Docker 两库已还原为 36/1290/2691/167/361/43 基线、Redis 清空保存，observability 保持运行。
- **回滚**：`git revert` 3.4 提交即可恢复单体聚合形态（`aolo-admin` 重新依赖 `aolo-product`、trade 适配器恢复本地 `ProductSkuMapper`/`ProductMapper`/`CategoryService`、移除 product 网关路由与 product 镜像）；对外 REST/WS 路径与响应未变、商品表结构未变，无数据迁移成本。

**3.5 实施记录（2026-12-17 已完成，交易/资金域独立 trade-service + admin-bff 收敛）**

- **独立服务**：新增 Maven 模块 `aolo-backend/aolo-trade-service`（端口 `8086`，`TradeServiceApplication` 扫描 `com.aolo.tradeservice` + `com.aolo.trade` + `com.aolo.integration` + `com.aolo.client` + `com.aolo.common`，`@MapperScan("com.aolo.trade")`，`@EnableScheduling` 承载订单超时/自动确认收货/售后超时 3 个定时任务与 `NotifyOutboxRelay`）：购物车、结算预览、订单/支付/预占、售后/退款、资金（佣金/结算/提现/钱包）、营销（优惠券/秒杀/Banner）、评价/收藏、通知 Outbox 生产端；`aolo-trade-service` 成为唯一允许打包 `aolo-trade` + `aolo-integration` 的模块；新增 `docker/trade.Dockerfile` 与 compose `trade` 服务（`TRADE_PORT=8086`，健康检查 `/api/public/health`，注入 `AOLO_ACCOUNT_SERVICE_BASE_URL`/`AOLO_PRODUCT_SERVICE_BASE_URL` 与支付宝环境变量）。
- **交易域安全层**：`aolo-trade-service` 内置 `com.aolo.tradeservice.security`（与 product-service/core 同口径的三套 `StpLogic` 登录拦截、`AoloStpInterface`、`ApiPermissionService` 规则表、`SaTokenExceptionHandler`、平台审计拦截器/过滤器）；平台/商家权限点与平台写操作审计均经 `AccountInternalClient` 调账户内部 API（实时不缓存），401/403 与审计口径与拆分前一致。
- **admin 收敛为 BFF 聚合层**：`aolo-admin` 移除 `aolo-trade`、`aolo-integration` 依赖（仅保留 `aolo-clients` + `mysql-connector-j` + `sa-token-spring-boot3-starter` 等），不再 `@EnableScheduling`、不再有交易控制器与定时任务，保留平台/商家看板与导出控制器（`/api/platform/dashboard/**`、`/api/merchant/dashboard/**`、`/api/merchant/{orders,after-sales,settlements,products,dashboard}/export`、`/api/platform/dashboard/export.xlsx`）；`DashboardService`/`MerchantExportService`/`PlatformExportService`/`SettlementExportService` 的交易数据（订单/售后/佣金/结算单明细/趋势）全部改为 `DashboardMapper`/`ExportMapper` 只读 SQL 聚合（新增 `OrderSubExportRow`/`OrderItemBriefRow`/`AfterSaleBriefRow`/`AfterSaleExportRow`/`SettlementExportRow` 与若干计数 SQL），商家身份校验改调 `AccountInternalClient.requireActiveMerchantUser`，看板/导出字段与统计口径与拆分前逐项对账一致；`OrderConcurrencyTest` 迁入 `aolo-trade-service/src/test/java/com/aolo/tradeservice/`（`@SpringBootTest` 使用 `TradeServiceApplication` 上下文）。
- **网关路由**：`GatewayRouter` 新增 `TRADE` 路由与 `trade` 上游池（`GatewayProperties.tradeUri` / `AOLO_GATEWAY_TRADE_URI`，dev `127.0.0.1:8086`、docker `trade:8086`，指标 `route="trade"`）：`/api/member/{cart,checkout,orders,payments,after-sales,reviews,favorites,coupons,seckill}/**`、`/api/merchant/{orders,after-sales,reviews,finance,settlements,withdrawals,commissions}/**`、`/api/platform/{orders,after-sales,coupons,banners,seckill,commission-rule,commission-records,settlements,withdrawals,finance}/**`、`/api/public/{banners,seckill,payments}/**`、`/api/public/products/{productId}/reviews`（**例外优先于商品域 `/api/public/products/**`**）→ trade-service；**BFF 导出例外** `/api/merchant/{products,orders,after-sales,settlements}/export` 与 `/api/{platform,merchant}/dashboard/**`、`/api/public/health`、`/demo/**` 仍归 backend；`/internal/**` 不经网关暴露。
- **数据所有权说明**：交易域 28 张表 + `notify_outbox` 本阶段仍位于 `aolo` 库（演示种子与 BFF 看板/导出只读聚合依赖），所有权由「仅 trade-service 打包 `aolo-trade`/`aolo-integration` 并独占读写 + 账户/商品域只经 `aolo-clients` HTTP 内部 API + BFF 只读 SQL 聚合」强制；订单/售后店铺名称快照列、交易域独立 schema `aolo_trade`/物理分库与 `/internal/trade/**` 读模型留待后续数据迁移阶段（当前 BFF 采用只读 SQL，无 `/internal/trade/**` 接口）。
- **工程化**：compose 新增 `trade` 服务并接入 `gateway`/`prometheus` `depends_on`（backend 去除 product 依赖与商品/支付环境变量）；CI 增加启动 trade-service 与各服务环境变量；Prometheus 新增 `aolo-trade` job（6 job）；Grafana 微服务看板过滤加入 `aolo-trade-service`；`docker/env.example` 增加 `TRADE_PORT=8086` 与 `AOLO_GATEWAY_TRADE_URI`；`scripts/start-local.ps1` 增加 8086 启动与等待；`scripts/check-module-boundaries.mjs` 白名单收紧：`aolo-trade-service` 唯一允许打包 `trade`+`integration`，`aolo-admin` 仅允许 `common`+`client`+`admin` 且不再享有 `mapper/entity` 例外。
- **验收结果**：本机（account 18084 / product 18085 / trade 18086 / backend 18082 / notify 18083 / gateway 18080；备份 `.tmp/backup-local-pre-p35-*.sql` 已还原为 36/1290/2691/167/360/10）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项 **28/28**（三端交易/资金/营销共 26 条路由 + 公开营销/商品评价例外路由、`/internal/**` 网关 404 且 trade 无 `/internal/trade/**`、未登录 401/员工售后 403/发货权限通过/员工提现 403、无权限平台账号交易 403 + BFF 看板 403、商家 DISABLED 403 拦截与恢复、traceId 响应头与 trade 日志命中、trade 指标 `application=aolo-trade-service` + OutboxRelay `published>0`/无 NEW/FAILED 积压、BFF 看板订单/售后/销售额/佣金/待处理售后与库内逐项对账一致、6 个导出 xlsx 全部 200、网关 `route="trade",upstream="127.0.0.1:18086"` 与 `route="backend"` 指标、admin jar 不含 trade/integration/product/account 而含 clients、trade-service jar 唯一含 trade+integration+clients）；`OrderConcurrencyTest` **4/4**（迁至 trade-service 模块，跨服务调 account/product 内部 API）；秒杀 54 并发（9 买家×6 请求、库存 5、限购 1）**成功 5=库存、零超卖**、49 个 409（限购 25+售罄 24，RPS 105.58/P95 498.69ms）；压测 0 错误（public 285.82 RPS/P95 85.66ms、dashboard 72.65/P95 459.06ms、checkout 预热后 avg 101.68ms/P95 120.59ms）。
- **Docker 真栈**：重建 `trade`（新增）+ `backend` + `gateway` 镜像，`docker compose --profile observability up -d` 全栈 healthy，重启前端/Prometheus/Grafana 刷新 DNS；经 5173 Nginx：`run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**、UI 烟测 **5/5**（WS 推送 214ms、三端 console 0）；专项 **31/31**（三端交易/资金/营销路由 26 条经 5173、公开营销与商品评价例外路由、5173 内部 API 落 SPA/网关 404/直连 404、401/403 权限口径、平台交易写操作审计落库 `platform_audit_log` 27 行、商家 DISABLED 403 拦截与恢复、traceId 命中 trade 容器日志 `[p35trace-trade-docker-0001]`、Outbox 指标 published=19 且 NEW/FAILED=0、通知落库 `aolo_notify` 62 行、BFF 看板与导出 6/6 对账一致、网关 `route="trade",upstream="trade:8086"`、Prometheus 6 job 全 up 与 Outbox 指标查询、Grafana 健康）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409（RPS 193.28/P95 269.57ms）；压测 0 错误（public 414.37 RPS/P95 58.26ms、dashboard 145.92 RPS/P95 105.10ms、checkout 预热后 8.99 RPS/avg 98.30ms/P95 109.67ms）；Docker 两库已还原为 36/1290/2691/167/361/43 基线（`notify_outbox` 无 NEW 积压）、Redis FLUSHALL+SAVE，observability 保持运行。
- **回滚**：`git revert` 3.5 提交即可恢复单体聚合形态（`aolo-admin` 重新依赖 `aolo-trade`/`aolo-integration`、看板/导出恢复 trade Mapper、定时任务与 OutboxRelay 回归 admin、移除 trade 网关路由与 trade 镜像）；对外 REST/WS 路径与响应未变、交易表结构未变，无数据迁移成本。

**3.6 实施记录（2026-12-17 已完成，数据层收口：三域独立逻辑 schema + BFF 只读视图层 + 订单/售后店铺名称快照）**

- **数据层迁移**：新增 `db/v5_domain_schemas.sql`（幂等）：创建 `aolo_account`（13 表）、`aolo_product`（4 表）、`aolo_trade`（28 表，含 `notify_outbox`）、`aolo_bff`（12 个只读视图）；从遗留 `aolo` 库 `CREATE TABLE IF NOT EXISTS ... LIKE` + `INSERT IGNORE` 全量迁移（`order_sub`/`after_sale` 用显式列清单兼容快照列），遗留 `aolo` 表保留只读窗口、不再有服务写入；接入 `docker/mysql-init/05-domain-schemas.sh`（fresh 初始化在 02~04 种子后执行）、`.github/workflows/ci.yml`（种子后导入 v5）、`scripts/sync-local-db.ps1`（补齐 `v3_sla_config.sql`，重建时清理 5 个 schema 并在种子后执行 v5，校验改从分域 schema 统计）。
- **数据源与所有权**：account-service → `aolo_account`、product-service → `aolo_product`、trade-service → `aolo_trade`、admin-bff → `aolo_bff`（只读视图层：`merchant`/`merchant_apply`/`product`/`product_sku`/`category`/`order_main`/`order_sub`/`order_item`/`after_sale`/`commission_record`/`settlement_bill`/`settlement_item`；BFF 看板/导出 SQL 零改动经视图读取源表，`EXPLAIN` 与直查基表执行计划一致）；notify 仍为 `aolo_notify`。compose 各服务 `MYSQL_DATABASE` 默认切换（`ACCOUNT_MYSQL_DATABASE`/`PRODUCT_MYSQL_DATABASE`/`TRADE_MYSQL_DATABASE`/`BFF_MYSQL_DATABASE` 可覆盖），各服务 `application-docker.yml` 默认值、`application-dev.yml.example` 与本地 dev 配置同步。逻辑隔离由「各服务数据源仅指向自有 schema + 边界脚本 + 域内 SQL 不跨 schema」强制；独立 DB 账号与物理分库留待后续。
- **隐藏跨域读收口**：交易域 `NotificationService.notifyPlatform` 原先经 `FundQueryMapper` 直读账户域 `platform_user` 表；3.6 新增 `com.aolo.trade.port.PlatformUserQueryPort` + `aolo-integration` 的 `TradePlatformUserAdapter`，经 `AccountInternalClient.activePlatformUserIds()` 调账户内部 API 新增的 `GET /internal/account/platform/users/active-ids`；`FundQueryMapper` 删除该跨域 SQL。
- **店铺名称快照**：`aolo_trade.order_sub`/`aolo_trade.after_sale` 新增 `store_name` 列（v5 幂等 ALTER + 从 `aolo_account.store` 回填存量；回填显式 `update_time = update_time` 抑制 `ON UPDATE CURRENT_TIMESTAMP` 自动刷新，保持历史时间语义）；`OrderSub`/`AfterSale` 实体与 `OrderService`/`SeckillOrderService`（下单）、`AfterSaleService`（买家申请/平台强关）写快照；会员/商家订单与售后列表、详情优先展示快照，仅历史无快照数据回退 `StoreQueryPort` 查询。
- **测试与工程化**：`OrderConcurrencyTest` 夹具改为跨 schema 限定名（账户写 `aolo_account.*`、商品写 `aolo_product.*`，交易表走 `aolo_trade` 数据源）；`docker/env.example` 增加 4 个 schema 覆盖变量注释；对外 `/api` 契约与三端前端零改动。
- **验收结果**：本机（account 18084 / product 18085 / trade 18086 / backend 18082 / notify 18083 / gateway 18080；迁移前备份 `.tmp/backup-local-pre-p36-*.sql`、分域基线 `.tmp/backup-local-post-p36-domains.sql`，最终 `sync-local-db.ps1` fresh 重建校验 36/1290/2691/167/360/73/9/167）：`run` **38/38**（1 skipped）、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**；专项 **16/16**（13/4/28 表 + 12 视图；45 表全量迁移且新 schema 行数 ≥ 遗留；遗留 `aolo` 基线不变 order_main=360/after_sale=73/notify_outbox=10/platform_role=3；写入只落分域（order_main=361、Outbox=27、notify=27）；账户写操作只落 aolo_account（role 3→4、审计 21→42，legacy 不变）；快照回填 433/433、74/74；店铺改名后订单/售后详情仍显示下单/申请时名称；新单/售后快照非空；平台通知 active-ids 直连 200/网关 404 且 Outbox 有 4 条 PLATFORM SENT、NEW/FAILED=0；BFF 看板经 `aolo_bff` 视图与三域源表逐项一致、导出 6/6；六服务健康 200；`/internal/**` 网关 404）；`OrderConcurrencyTest` **4/4**（跨 schema 夹具）；秒杀 54 并发 **成功 5=库存、零超卖**（RPS 66.23/P95 779.39ms）；压测 0 错误（public 246.44 RPS/P95 99.86ms、dashboard 66.49/P95 422.35ms、checkout 预热后 avg 118.26ms/P95 143.31ms）；`sync-local-db.ps1` fresh 重建全部计数 OK。
- **Docker 真栈**：备份 `.tmp/backup-docker-pre-p36-*.sql` 并在现有库执行 v5（13/4/28 表、快照 433/433 + 74/74、12 视图、update_time 保持），重建 `account`/`product`/`trade`/`backend` 镜像并 `docker compose --profile observability up -d` + 重启 gateway/前端/Prometheus/Grafana；经 5173：`run` **38/38**、`funds` **14/14**、`sla-ws` **10/10**、`security` **9/9**、UI 烟测 **5/5**（WS 推送 105ms、三端 console 0）；专项 **19/19**（遗留 Docker 基线 361/74/43 不变、写入落分域（order=362/Outbox=62/notify=62）、账户写只落 aolo_account（role 3→4、审计 17→39）、快照 434/434 + 75/75 与改名隔离、平台通知 active-ids、BFF 视图对账与导出 6/6、六服务健康、内部 API 不外露、Prometheus 6 job 全 up、Grafana 健康）；秒杀 54 并发 **成功 5=库存、零超卖**、49 个 409；压测 0 错误（public 379.07 RPS/P95 57.99ms、dashboard 119.72 RPS/P95 154.16ms、checkout 复跑 7.50 RPS/avg 115.89ms/P95 149.80ms；BFF 视图与基表 EXPLAIN 执行计划一致，同栈多次复跑 dashboard 87~120 RPS 属单机单轮抖动）；Docker 分域基线已还原（36/1290/2691/167/361/433/74/43、notify_outbox NEW=0）、Redis FLUSHALL+SAVE，observability 保持运行。
- **回滚**：`git revert` 3.6 提交并将各服务数据源切回 `aolo` 库即可恢复 3.5 形态（遗留 `aolo` 旧表只读窗口保留完整数据；回退时需把 3.6 期间写入分域 schema 的增量按主键回灌 `aolo` 对应表）；无破坏性 DDL。

> 每阶段都是“绞杀者”模式：先加新路由/新端口 → 双写或影子读校验 → 切流 → 下掉旧路径；网关路由表是总开关。

## 5. 最小试点评估（供选择）

| 候选试点 | 改动面 | 风险 | 收益 | 结论 |
|---|---|---|---|---|
| **通知域独立库（3.2）** | 中：notification 迁移 + Outbox/事件改造 + notify 落库（现由 trade 写）+ 数据迁移脚本 | **低**：边界最清晰、已有事件与推送链路、失败可降级（前端轮询兜底）、表最少（1 张） | 验证“事件 Outbox + 独立 schema + 幂等消费 + 数据迁移对账”整套机制，为后续域拆分打样 | **推荐首试点** |
| 单独拆 `aolo-auth` 服务 | 中高：所有接口鉴权/RBAC 前置，跨服务权限查询 | 中高：auth 与 account 数据/逻辑强耦合（32 处引用），单独拆收益有限 | 认证集中 | 不单独拆，与 account 合并（3.3） |
| 商品域先拆代码不拆库（3.1 + 3.4 前半） | 中：`trade→product` 23 处 + `product→account` 28 处改端口；库存接口化 | 中：库存强一致需严谨设计 | 解锁 trade 独立、为库存服务边界铺路 | 先做 3.1 端口化，再评估 |

**建议下一步执行顺序**：3.1（边界收口 + 端口化，改动小、纯重构可回归）→ 3.2（通知域独立库试点）→ 3.3 账户域 → 3.4 商品域/库存 → 3.5 交易域。

## 6. 关键决策点（需确认）

1. **库存归属**：`product_sku.stock/locked_stock` 与预占逻辑放 `product-service` 还是独立 `inventory-service`？（直接影响 trade→product 耦合强度与后续秒杀扩容方案）
2. **营销域归属**：`coupon`/`seckill`/`banner` 初版留 `trade-service` 还是单独 `marketing-service`？
3. **评价/收藏归属**：留 `trade-service`（依赖订单完成校验，现状）还是迁 `product-service`？
4. **管理端聚合**：`aolo-admin` 作为独立 BFF 保留（API 组合/读模型），还是最终并入 `trade-service`？
5. **数据拆分节奏**：先逻辑 schema 隔离（同 MySQL 实例、独立账号）再物理分库（推荐），还是一次性物理分库？
6. **服务间通信与中间件**：HTTP + 重试 + Outbox（Redis Stream）轻量路线，还是引入 MQ（RocketMQ/RabbitMQ）与 Spring Cloud/注册中心？是否保持“零新中间件”的现有风格？
7. **鉴权形态**：继续共享 Sa-Token Redis 会话（现状，各服务自校验），还是统一网关鉴权/JWT？
8. **通知事件语义**：`NotificationRequested` 采用 Outbox+Redis Stream（至少一次 + 幂等）还是保留 Pub/Sub（可丢 + 轮询兜底）？（试点 3.2 需确定）

## 7. 风险与回滚

| 风险 | 影响 | 缓解 |
|---|---|---|
| 跨域最终一致数据漂移（订单/佣金/库存/通知） | 业务口径不一致 | Outbox + 消费幂等 + 定时对账脚本（行数/金额/库存总量）；灰度双写校验 |
| 库存超卖/少卖 | 交易正确性 | 库存原子接口 + 预占/确认模型；保留 54 并发零超卖作为每阶段硬门禁 |
| 跨服务调用延迟/故障放大 | P95 上升、级联失败 | 批量内部 API + Redis 短缓存 + 超时/重试/熔断；网关已有多上游切换；压测对比门禁 |
| 单体内端口化遗漏/回归 | 功能回归 | 端口接口保持本地实现（默认开关）；每阶段全量回归 + 真栈验收 |
| 数据迁移窗口 | 数据丢失/不一致 | 备份 + 双写 + 切读校验 + 保留旧表只读窗口；可回滚脚本 |
| Nginx/网关 DNS 与路由变更 | 502/流量错误 | 路由表变更走配置评审；Nginx resolver 动态解析；灰度前缀可秒级回退 |
| 可观测性割裂 | 排障困难 | 每服务标准 actuator/prometheus + `X-Trace-Id` 透传 + Grafana 按 application 分线 |

**回滚原则**：每个阶段独立提交/部署单元；网关路由表与开关控制切流；数据迁移先双写后切读、旧表保留；任阶段 `git revert` 可回到上一形态。

## 8. 附录：现状量化清单

- 模块依赖（3.6 收口后）：`account→common`；`auth→common,account`；`account-service→account,auth,common`（唯一打包账户域）；`product→common`；`product-service→product,clients,common`（唯一打包商品域）；`trade→common`；`trade-service→trade,integration,clients,common`（唯一打包交易域，含 `NotifyOutboxRelay` 与 3 个定时任务）；`clients→common`；`integration→common,trade,clients`（含 `TradePlatformUserAdapter`）；`notify/gateway` 独立；`admin→clients,common`（BFF 聚合层：看板/导出只读 SQL + 账户内部 API；对 account/auth/product/trade/integration 依赖均已移除）。
- 表归属（3.6 起独立逻辑 schema，同 MySQL 实例；遗留 `aolo` 库旧表保留只读窗口）：账户域 13（含 `platform_role_menu`）→ `aolo_account`（仅 account-service 读写）；商品域 4 → `aolo_product`（仅 product-service 读写，含库存原子 SQL）；交易域 28（含 `notify_outbox`）→ `aolo_trade`（仅 trade-service 读写）；通知域 1 → `aolo_notify`（仅 notify 读写，旧 `aolo.notification` 保持只读窗口）；`aolo_bff` 为 12 个只读视图（admin-bff 看板/导出只读聚合，不直连域 schema）。独立 DB 账号与物理分库留待后续。
- 跨模块 import（3.1 前基线）：trade→account 39、trade→product 23、product→account 28、auth→account 32、admin→trade 23 / product 10 / account 10；**3.1 收口后 trade→account / trade→product / product→account 均为 0**，**3.3 收口后 admin→account / admin→auth / integration→account 均为 0**，**3.4 收口后 admin→product / integration→product 均为 0**，**3.5 收口后 admin→trade / admin→integration 均为 0**（交易域统一经 trade-service 独立部署，admin 看板/导出只读 SQL 聚合）；auth→account 32 为账户域同域打包的边界脚本显式例外，integration→trade 为交易域端口适配器（随 trade-service 打包部署）；3.6 补齐交易域隐藏跨域读（`platform_user` → `PlatformUserQueryPort` + 账户内部 API），各域服务 SQL 仅访问自有 schema。
- 跨域 SQL JOIN：仅 admin-bff 的只读聚合查询（看板 `order_item/order_sub JOIN product` ×2、商品导出 `product_sku JOIN product` ×1、订单/售后/对账导出 JOIN `order_sub/order_main`、`settlement_bill/settlement_item` 及 `after_sale` 子查询），3.6 起统一经 `aolo_bff` 只读视图执行（MySQL 视图合并，执行计划与直查基表一致），无跨 schema 写入。
- 接口契约：`docs/openapi-all.json`（180 路径，拆分过程中保持不变）；`docs/t1216-ux-design.md` §2（通知 WS 协议）。
- 既有基础设施：`aolo-notify-service`、`aolo-gateway`（多上游/失败切换）、4 个 Redis 锁定时任务、Prometheus/Grafana 看板、Docker Compose + CI。
