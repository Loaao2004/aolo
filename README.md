# Aolo 多商户电商平台

第一版开发中的多商户电商系统：买家端、商家端、平台端三端分离，后端为 Spring Boot 模块化单体，前端为独立 Vue 3 工程。

- 远程仓库：<https://github.com/Loaao2004/aolo>
- 接口文档：[docs/api-v1.md](docs/api-v1.md)
- OpenAPI：`docs/openapi-all.json` / Swagger UI `http://127.0.0.1:8082/swagger-ui/index.html`
- 数据库脚本：[db/aolo_v1_schema.sql](db/aolo_v1_schema.sql)
- 当前版本（2026-12-08）：V1、V2.0、V2.1、V2.2 已完成并通过验收；V2.1-E 工程化进行中；OpenAPI 141 路径。

## 项目结构

```
aolo/
├── aolo-backend/        # 后端 Maven 多模块
│   ├── aolo-common/     # 统一响应、异常、分页、Redis、MyBatis-Plus 配置
│   ├── aolo-account/    # 买家、商家、店铺、平台账号
│   ├── aolo-auth/       # 三端登录认证（Sa-Token）
│   ├── aolo-product/    # 分类、商品 SPU/SKU、审核
│   ├── aolo-trade/      # 购物车、订单、库存预占、支付、超时任务
│   └── aolo-admin/      # 启动模块与全局配置
├── aolo-web/            # 买家端前端（V1）
├── aolo-platform/       # 平台端前端（V1）
├── aolo-merchant/       # 商家端前端（V1，进行中）
├── tests/api/           # Node 原生 fetch 接口自动化套件
├── db/                  # 数据库 DDL
└── docs/                # 接口文档、架构图、前端分析
```

## 技术栈

- 后端：Spring Boot 3.5、MyBatis-Plus 3.5、MySQL 8、Redis、Sa-Token 1.45、SpringDoc。
- 前端：Vue 3 + Vite + TypeScript + Element Plus + Pinia + Vue Router + Axios。
- 端口：后端 `8082`，买家端 `5173`，商家端 `5174`，平台端 `5175`。

## 本地启动

```powershell
cd aolo-backend
mvn -q -DskipTests package
java -jar aolo-admin/target/aolo-admin-0.0.1-SNAPSHOT.jar
```

数据库和 Redis 连接配置在 `aolo-admin/src/main/resources/application-dev.yml`（本地文件，不提交）。

## Docker 部署

```powershell
copy docker\env.example .env
# 修改 .env 中的 MySQL/Redis 密码与端口
docker compose up -d --build
```

- 访问：买家 `http://localhost:5173`、商家 `http://localhost:5174`、平台 `http://localhost:5175`、后端 `http://localhost:8082`、健康检查 `/api/public/health`。
- MySQL/Redis 仅在 Compose 内网使用，不映射宿主机端口；数据保存在 `mysql-data`/`redis-data` 卷，上传文件挂载到 `./uploads`。
- 首次启动自动执行 `db/*.sql` 建表（按依赖顺序），随后执行 `docker/mysql-init/02-demo-data.sql` 导入演示数据（15 个商家/店铺、75 个商品、90 笔订单、Banner/优惠券/秒杀/售后等）；不需要演示数据时，删除该文件后 `docker compose down -v` 重新初始化即可。
- 平台超管 `admin` 会自动创建，密码由 `PLATFORM_ADMIN_PASSWORD` 控制（默认 `admin123`，部署时请修改）；演示买家 `buyer01/123456`、商家 `merchant01/123456`。
- 演示图片放在 `docker/demo-uploads`，后端容器启动时自动复制到 `/app/uploads`（已存在文件不覆盖），无需手工准备。
- 三端 Nginx 将 `/api/` 与 `/uploads/` 反代到 `backend:8082`，无跨域问题；后端使用 `docker` profile（`application-docker.yml`，已提交）。
- 常用命令：`docker compose logs -f backend`、`docker compose down`（保留数据）、`docker compose down -v`（清空数据）。
- CI：`.github/workflows/ci.yml` 在 push/PR 时构建后端与三端前端，并校验 `docker compose config`。
- 已在 Windows Docker Desktop 验证：`health UP`、三端首页 200、平台 `admin` 登录 200、首页 Banner/商品/店铺与演示图片（`/uploads/demo/*.svg`）正常返回、Nginx 反代与 SPA fallback 正常。

## 接口自动化

```powershell
cd F:\Projects\aolo
node tests/api/run.mjs          # 只读回归（38 项）
node tests/api/run.mjs --write  # 额外跑 购物车→下单→Mock 支付→仅退款（45 项）
node tests/api/load.mjs         # 轻量压测（默认 200 请求 / 并发 20，可配环境变量）
```

- 报告默认写入 `.tmp/api-report.json`，可用 `AOLO_BASE_URL`、`AOLO_API_REPORT` 覆盖。
- `--write` 使用买家 `wbqa01`，会新增一条已退款测试订单与已完成售后，用于验证完整链路。

## 开发账号（dev 种子）

| 端 | 账号 | 密码 | 说明 |
|---|---|---|---|
| 买家 | `buyer01` | `123456` | 测试注册账号 |
| 商家 | `merchant01` | `123456` | 已审核通过、已创建店铺 |
| 平台 | `admin` | `admin123` | 仅 dev、platform_user 为空时自动创建 |

---

## 第一版进度

> 最后更新：2026-12-09。本文件只做项目总览；后端进度以 `Trae_readme.md` 为准，前端进度以 `deepseek-harness_readme.md` 为准（三份 agent 工作记录仅本地维护，不入库）。

### 后端已完成

| 模块 | 状态 | 说明 |
|---|---|---|
| 三端认证 | ✅ | 买家/商家/平台三套 Sa-Token 登录态互不通用；注册、登录、退出、资料、改密 |
| 分类管理 | ✅ | 最多三级；启停、重名校验、有子分类或商品时禁止删除；禁用分类（含父分类）级联隐藏商品并禁止加购/下单，恢复后自动还原 |
| 商家入驻 | ✅ | 公开申请、平台分页/详情/通过/驳回；通过后创建商家与管理员账号，不自动建店 |
| 店铺 | ✅ | 一商家一店；查询/创建/修改；仅商家管理员可创建修改；支持固定运费与满额包邮门槛 |
| 商品 SPU/SKU | ✅ | 商品创建、增量更新 SKU、逻辑删除、提交审核、上架/下架；价格库存免审，标题/分类/主图/详情/规格变更重新审核并强制下架 |
| 公开商品 | ✅ | 列表/搜索/排序/价格筛选/分类聚合/最新上架/详情；仅返回审核通过、在售、店铺正常的商品 |
| 收货地址 | ✅ | 增删改查、默认地址切换、最多 20 条 |
| 购物车 | ✅ | 按店铺分组、失效项标记、全选、数量校验、可售库存提示、加购合并 |
| 订单 | ✅ | 购物车勾选结算、`requestId` 幂等、按店铺拆子订单、库存原子预占、按店铺计运费并写订单快照、Mock 支付、取消、30 分钟未支付自动关闭 |
| 商家订单 | ✅ | 商家子订单列表/详情、按状态筛选、子订单号搜索、发货（物流公司/单号） |
| 确认收货 | ✅ | 买家按子订单确认收货；子订单 `SHIPPED → COMPLETED`，全部子订单完成后主订单 `PAID → COMPLETED` |
| 佣金 | ✅ | 平台佣金规则读写（默认 5%）、支付成功按子订单生成佣金记录、商家查看、平台查看与结算 |
| 平台订单监管 | ✅ | 平台只读订单列表/详情，支持状态、订单号、店铺筛选；强制关闭已支付未发货子订单时创建售后退款单并调用渠道退款（回补库存、释放预占、作废未结算佣金），失败可重试 |
| 平台商家管理 | ✅ | 商家账号分页、启用/禁用；禁用后商品实时隐藏、禁止加购下单支付，并强制下线该商家全部账号 |
| 商家子账号 | ✅ | 预设角色、子账号分页/新增/启停/重置密码，仅 `MERCHANT_ADMIN` 可管理 |
| 文件上传 | ✅ | 商家上传 jpg/png/webp 图片（5MB、每日 100 次配额），本地存储并可通过 `/uploads/**` 访问；每天 03:30 清理 30 天前未被商品引用的商品图 |
| 买家体验补全 | ✅ | 结算预览、支付信息查询、首页聚合（有效分类树 + 最新商品） |
| 缓存 | ✅ | 买家端分类树、商品列表/详情、店铺商品、首页 Redis 缓存；分类/商品/店铺/商家写操作精准失效，Redis 异常自动降级查库 |
| 公开店铺 | ✅ | 店铺搜索、店铺详情、店铺商品列表 |
| 基础设施 | ✅ | 统一响应 `R<T>`、分页、全局异常、参数校验、三端权限隔离、OpenAPI 142 个路径、Apifox 同步脚本 |
| 可观测性 | ✅ | 请求 traceId（`X-Trace-Id` + MDC 日志）、`GET /api/public/health`（数据库/Redis 连通性）、慢 SQL 日志（默认 500ms，`app.slow-sql.threshold-ms` 可配） |

### 第一版后端状态

第一版后端功能已全部完成，当前 OpenAPI 共 142 个路径，3 条并发集成测试已通过。

#### 后续增强（非第一版）

- [x] 多商家拆单链路实测与并发自动化测试（3 条集成用例）。
- [x] Sa-Token 会话 Redis 化，支持多实例部署与重启保持登录。
- [ ] 商品/商家审核历史、后台操作日志（DDL 已注明一期不建）。
- [ ] 真实支付渠道、OSS 存储、消息通知。

#### 第一版明确不做（不在本期范围）

平台账号/角色/菜单管理、平台与商家数据看板、商家管理员提升申请、Banner 后台、优惠券、秒杀、评价、收藏、退款售后、真实支付回调、搜索引擎、H5/小程序。详见 `docs/api-v1.md` 第 10 节。

### 前端进度（DeepSeek Harness 维护）

> 后端已具备以下页面能力，请按实际完成情况勾选。

- [x] 买家端 `aolo-web`：注册/登录、首页聚合、分类与店铺、商品列表/搜索、商品详情（SKU 选择）、购物车、收货地址、结算预览（含运费/满额包邮）、下单、Mock 支付与支付信息、订单列表/详情/取消/确认收货、优惠券、售后、评价/收藏、Banner/秒杀。明亮商城风，全部走真实接口。启动：`cd aolo-web && npm install && npm run dev`（http://localhost:5173）。详见 `docs/frontend-web-analysis.md`。
- [x] 商家端 `aolo-merchant`：登录、入驻申请、店铺设置（含固定运费/满额包邮）、概览、商品管理（含图片上传、审核状态/上下架）、订单列表/详情/发货、佣金、子账号与角色、售后处理。启动：`cd aolo-merchant && npm install && npm run dev`（http://localhost:5174）。
- [x] 平台端 `aolo-platform`：平台登录、商家入驻审核、商家账号启停、商品审核、分类管理、订单监管（强制关闭走退款关单）、佣金规则与记录、Banner/秒杀、RBAC/审计日志；浅色商城风控制台，全部走真实接口。启动：`cd aolo-platform && npm install && npm run dev`（http://localhost:5175）。详见 `docs/frontend-platform-analysis.md`。

---

## 联调约定（实测）

1. **请求前缀**：`/api/public/**` 无需登录；`/api/member/**`、`/api/merchant/**`、`/api/platform/**` 需要对应端 Token。
2. **Token**：登录返回 `data.token`，请求头 `Authorization: Bearer <token>`；三端 Token 不能混用。
3. **响应**：统一 `{ code, msg, data }`；业务错误通常 HTTP 200 + `code`（400/409 等）；未登录/无权限为 HTTP 401/403。
4. **金额**：JSON 中是 number（如 `2799.00`），不是字符串。
5. **时间**：ISO-8601 格式（如 `2026-12-03T15:52:04`），前端自行格式化。
6. **分页**：平铺参数 `pageNum`、`pageSize`，`pageSize` 最大 100。
7. **结算预览**：`GET /api/member/checkout/preview?cartItemIds=1,2`，不传 `cartItemIds` 时使用购物车 `checked=true` 的商品；返回按店铺分组金额、默认地址和地址列表。
8. **下单**：`POST /api/member/orders`，请求体 `{ requestId, addressId?, remark? }`；服务端结算当前购物车 `checked=true` 的商品；相同 `requestId` 重复提交返回同一订单。**未实现** `X-Submit-Token` 和 `cartItemIds` 下单方案。
9. **Mock 支付**：`POST /api/member/orders/{orderNo}/pay` 发起支付；`GET /api/member/payments/{orderNo}` 查询支付信息与可用渠道；未实现 `payments/mock-success` 系列接口。
10. **确认收货**：`POST /api/member/orders/{orderNo}/subs/{subOrderNo}/confirm`，按子订单确认；全部子订单完成后主订单变为 `COMPLETED`。
11. **商家订单搜索**：`GET /api/merchant/orders?status=&keyword=`，`keyword` 匹配子订单号（文档里的 `orderNo` 参数未实现）。
12. **商品图片**：可以传外部 URL，也可以调用 `POST /api/merchant/files/upload`（multipart `file`、`bizType=product`）上传后使用返回的 `url`；每商家每天默认 100 次，超出返回 400「今日上传次数已达上限」。
13. **佣金**：平台规则 `GET/PUT /api/platform/commission-rule`；商家记录 `GET /api/merchant/commissions`；平台记录与结算 `GET /api/platform/commission-records`、`POST /api/platform/commission-records/{id}/settle`。
14. **平台监管**：订单 `GET /api/platform/orders`、`GET /api/platform/orders/{orderNo}`、`POST /api/platform/orders/{orderNo}/subs/{subOrderNo}/close`；商家账号 `GET /api/platform/merchant-accounts`、`PUT /api/platform/merchant-accounts/{id}/status`。
15. **商家禁用**：禁用后该商家商品从公开列表/详情/店铺中隐藏，购物车标记失效，禁止加购、下单和支付；重新启用后自动恢复售卖。平台可对禁用前已支付未发货的子订单执行强制关闭。
16. **强制关闭**：仅 `TO_SHIP` 子订单可关闭；平台会创建 `REFUND_ONLY` 售后单并调用渠道退款，成功后子订单变 `REFUNDED`、回补 SKU 库存、释放预占、作废未结算佣金，全部子订单退款后主订单变 `REFUNDED`；退款失败返回 409「退款失败，可重试」，重复调用同一接口即重试。
17. **跨域**：后端仅放行 `http://localhost:5173/5174/5175`，前端开发请使用 `localhost` 而不是 `127.0.0.1`。
18. **Sa-Token 会话**：已保存到 Redis，后端重启后旧 Token 仍有效，多实例共享；禁用商家/子账号、重置子账号密码会立即踢出对应账号，需重新登录。
19. **运费**：商家通过 `PUT /api/merchant/store` 设置 `shippingFee`（固定运费）和 `freeShippingThreshold`（满额包邮门槛，0/null 表示不包邮）；结算预览按店铺返回 `shippingFee/payAmount`，下单写入 `order_main/order_sub.shipping_fee` 快照；优惠券只抵商品金额，不抵运费。
20. **售后超时**：商家超过 `app.after-sale.auto-approve-days`（默认 7 天，可用同名启动参数/环境变量覆盖）未处理，系统自动同意；仅退款自动退款，退货退款转 `WAIT_BUYER_RETURN`，操作人记录为 `SYSTEM`。
21. **可观测性**：所有请求响应头带 `X-Trace-Id`（可透传），日志格式含 traceId；`GET /api/public/health` 返回数据库/Redis 状态（UP 200 / DOWN 503）；SQL 超过 `app.slow-sql.threshold-ms`（默认 500ms）输出慢 SQL 日志。

## 文档与工具

- 接口定义：`docs/api-v1.md`（按端整理）
- OpenAPI JSON：`docs/openapi-all.json`
- Swagger UI：`http://127.0.0.1:8082/swagger-ui/index.html`
- Apifox 同步：新增接口并自测后运行 `python .tmp/apifox_sync.py`（脚本与 Token 不提交）；详细说明见 [docs/apifox-sync.md](docs/apifox-sync.md)

## 已知限制

- 一商家一店铺。
- 多商家拆单已实现，并已用双店订单完成全链路实测（WorkBuddy T-1204-08）。
- 佣金记录仅对功能上线后的新支付订单生成，历史已支付订单没有佣金记录。
- 退款依赖 Mock/支付宝沙箱渠道；真实微信支付未接入，退款失败需平台在售后列表手动重试。
- 公开商品详情缓存 60 秒，SKU 库存展示可能短暂滞后；下单与支付以实时库存校验为准。商品列表/店铺商品/首页缓存 2~5 分钟，写操作会主动失效。
- 上传文件默认保存在后端运行目录的 `uploads/`；可用 `AOLO_FILE_UPLOAD_DIR`、`AOLO_FILE_PUBLIC_BASE`、`AOLO_FILE_DAILY_UPLOAD_LIMIT`、`AOLO_FILE_CLEANUP_ENABLED`、`AOLO_FILE_CLEANUP_DAYS` 覆盖。
- 定时任务每 60 秒扫描一次超时订单，关闭时间可能有约 1 分钟延迟；超时订单在支付接口处已被拒绝支付。
- 商品详情 `detailHtml` 为商家富文本，前端渲染时必须做 XSS 清洗。
- 自动化测试：`tests/api`（Node 22 原生 fetch，只读 38 项 / 写入 45 项，含健康检查/traceId/运费契约）；`tests/api/load.mjs` 轻量压测（500 请求、并发 50 实测 0 错误、RPS 992、P95 73ms）；订单并发场景另有 3 条集成用例。
