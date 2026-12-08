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

## 接口自动化

```powershell
cd F:\Projects\aolo
node tests/api/run.mjs          # 只读回归（33 项）
node tests/api/run.mjs --write  # 额外跑 购物车→下单→Mock 支付→仅退款（40 项）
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

> 最后更新：2026-12-04。本文件只做项目总览；后端进度以 `Trae_readme.md` 为准，前端进度以 `deepseek-harness_readme.md` 为准（三份 agent 工作记录仅本地维护，不入库）。

### 后端已完成

| 模块 | 状态 | 说明 |
|---|---|---|
| 三端认证 | ✅ | 买家/商家/平台三套 Sa-Token 登录态互不通用；注册、登录、退出、资料、改密 |
| 分类管理 | ✅ | 最多三级；启停、重名校验、有子分类或商品时禁止删除 |
| 商家入驻 | ✅ | 公开申请、平台分页/详情/通过/驳回；通过后创建商家与管理员账号，不自动建店 |
| 店铺 | ✅ | 一商家一店；查询/创建/修改；仅商家管理员可创建修改 |
| 商品 SPU/SKU | ✅ | 商品创建、增量更新 SKU、逻辑删除、提交审核、上架/下架；价格库存免审，标题/分类/主图/详情/规格变更重新审核并强制下架 |
| 公开商品 | ✅ | 列表/搜索/排序/价格筛选/分类聚合/最新上架/详情；仅返回审核通过、在售、店铺正常的商品 |
| 收货地址 | ✅ | 增删改查、默认地址切换、最多 20 条 |
| 购物车 | ✅ | 按店铺分组、失效项标记、全选、数量校验、可售库存提示、加购合并 |
| 订单 | ✅ | 购物车勾选结算、`requestId` 幂等、按店铺拆子订单、库存原子预占、Mock 支付、取消、30 分钟未支付自动关闭 |
| 商家订单 | ✅ | 商家子订单列表/详情、按状态筛选、子订单号搜索、发货（物流公司/单号） |
| 确认收货 | ✅ | 买家按子订单确认收货；子订单 `SHIPPED → COMPLETED`，全部子订单完成后主订单 `PAID → COMPLETED` |
| 佣金 | ✅ | 平台佣金规则读写（默认 5%）、支付成功按子订单生成佣金记录、商家查看、平台查看与结算 |
| 平台订单监管 | ✅ | 平台只读订单列表/详情，支持状态、订单号、店铺筛选；支持强制关闭已支付未发货子订单（回补库存、作废未结算佣金） |
| 平台商家管理 | ✅ | 商家账号分页、启用/禁用；禁用后商品实时隐藏、禁止加购下单支付，并强制下线该商家全部账号 |
| 商家子账号 | ✅ | 预设角色、子账号分页/新增/启停/重置密码，仅 `MERCHANT_ADMIN` 可管理 |
| 文件上传 | ✅ | 商家上传 jpg/png/webp 图片（5MB、每日 100 次配额），本地存储并可通过 `/uploads/**` 访问；每天 03:30 清理 30 天前未被商品引用的商品图 |
| 买家体验补全 | ✅ | 结算预览、支付信息查询、首页聚合（有效分类树 + 最新商品） |
| 公开店铺 | ✅ | 店铺搜索、店铺详情、店铺商品列表 |
| 基础设施 | ✅ | 统一响应 `R<T>`、分页、全局异常、参数校验、三端权限隔离、OpenAPI 75 个路径、Apifox 同步脚本 |

### 第一版后端状态

第一版后端功能已全部完成，当前 OpenAPI 共 75 个路径，3 条并发集成测试已通过。

#### 后续增强（非第一版）

- [x] 多商家拆单链路实测与并发自动化测试（3 条集成用例）。
- [x] Sa-Token 会话 Redis 化，支持多实例部署与重启保持登录。
- [ ] 商品/商家审核历史、后台操作日志（DDL 已注明一期不建）。
- [ ] 真实支付渠道、OSS 存储、消息通知。

#### 第一版明确不做（不在本期范围）

平台账号/角色/菜单管理、平台与商家数据看板、商家管理员提升申请、Banner 后台、优惠券、秒杀、评价、收藏、退款售后、真实支付回调、搜索引擎、H5/小程序。详见 `docs/api-v1.md` 第 10 节。

### 前端进度（DeepSeek Harness 维护）

> 后端已具备以下页面能力，请按实际完成情况勾选。

- [x] 买家端 `aolo-web`：注册/登录、首页聚合、分类与店铺、商品列表/搜索、商品详情（SKU 选择）、购物车、收货地址、结算预览、下单、Mock 支付与支付信息、订单列表/详情/取消；确认收货按钮已实现（需商家发货后出现）。明亮商城风，全部走真实接口。启动：`cd aolo-web && npm install && npm run dev`（http://localhost:5173）。详见 `docs/frontend-web-analysis.md`。
- [ ] 商家端 `aolo-merchant`（进行中）：登录、入驻申请、店铺设置、概览已完成（T-1204-01）；商品管理（含图片上传、审核状态/上下架）、订单列表/详情/发货、佣金查看、子账号与角色管理待完成（T-1204-02/03）。
- [x] 平台端 `aolo-platform`：平台登录、商家入驻审核、商家账号启用/禁用、商品审核、分类管理、订单监管（含强制关闭未发货订单）、佣金规则与记录；Cisco 风格深色控制台（可切浅色），全部走真实接口。启动：`cd aolo-platform && npm install && npm run dev`（http://localhost:5175）。详见 `docs/frontend-platform-analysis.md`。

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
16. **强制关闭**：仅 `TO_SHIP` 子订单可关闭；子订单改 `CANCELLED`、回补 SKU 库存、删除未结算佣金记录；支付记录保持 `PAID`，退款由平台线下处理；全部子订单关闭后主订单改 `CLOSED`。
17. **跨域**：后端仅放行 `http://localhost:5173/5174/5175`，前端开发请使用 `localhost` 而不是 `127.0.0.1`。
18. **Sa-Token 会话**：已保存到 Redis，后端重启后旧 Token 仍有效，多实例共享；禁用商家/子账号、重置子账号密码会立即踢出对应账号，需重新登录。

## 文档与工具

- 接口定义：`docs/api-v1.md`（按端整理）
- OpenAPI JSON：`docs/openapi-all.json`
- Swagger UI：`http://127.0.0.1:8082/swagger-ui/index.html`
- Apifox 同步：新增接口并自测后运行 `python .tmp/apifox_sync.py`（脚本与 Token 不提交）；详细说明见 [docs/apifox-sync.md](docs/apifox-sync.md)

## 已知限制

- 运费固定为 0；一商家一店铺。
- 多商家拆单已实现，并已用双店订单完成全链路实测（WorkBuddy T-1204-08）。
- 佣金记录仅对功能上线后的新支付订单生成，历史已支付订单没有佣金记录。
- 平台强制关闭已支付订单不产生退款流水，支付记录仍为 `PAID`，退款由平台线下处理。
- 上传文件默认保存在后端运行目录的 `uploads/`；可用 `AOLO_FILE_UPLOAD_DIR`、`AOLO_FILE_PUBLIC_BASE`、`AOLO_FILE_DAILY_UPLOAD_LIMIT`、`AOLO_FILE_CLEANUP_ENABLED`、`AOLO_FILE_CLEANUP_DAYS` 覆盖。
- 定时任务每 60 秒扫描一次超时订单，关闭时间可能有约 1 分钟延迟；超时订单在支付接口处已被拒绝支付。
- 商品详情 `detailHtml` 为商家富文本，前端渲染时必须做 XSS 清洗。
- 自动化测试：`tests/api`（Node 22 原生 fetch，只读 33 项 / 写入 40 项）；订单并发场景另有 3 条集成用例。
