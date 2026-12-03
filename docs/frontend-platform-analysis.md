# 平台端前端（aolo-platform）V1 分析

> 依据：`db/aolo_v1_schema.sql`、`docs/api-v1.md`、live `/v3/api-docs/all`（39 paths / 48 ops，15:0x 抓取）。
> 结论先行：平台端当前**只具备 5 个业务页面 + 登录页**的接口支撑；订单监管、佣金、数据看板没有后端接口，V1 先不做或占位。

## 1. 范围与页面清单

| # | 路由 | 页面 | 支撑接口 | 状态 |
|---|---|---|---|---|
| 1 | `/login` | 平台登录 | `POST /api/platform/auth/login` | ✅ 可做 |
| 2 | `/dashboard` | 工作台/首页 | 无统计接口 | ⏸ 本期不做（已确认，后续按需求补） |
| 3 | `/merchants` | 商家入驻审核列表 | `GET /api/platform/merchants` | ✅ 可做 |
| 4 | `/merchants/:id` | 入驻申请详情 + 审核 | `GET /api/platform/merchants/{id}`、`POST .../approve`、`POST .../reject` | ✅ 可做 |
| 5 | `/product-audits` | 商品审核列表 | `GET /api/platform/product-audits` | ✅ 可做 |
| 6 | `/product-audits/:id` | 商品审核详情 + 审核 | `GET /api/platform/product-audits/{id}`、`.../approve`、`.../reject` | ✅ 可做 |
| 7 | `/categories` | 分类管理（树 + 增删改/启停） | `GET /api/platform/categories/tree`、`POST /api/platform/categories`、`PUT /api/platform/categories/{id}`、`PUT .../status`、`DELETE .../{id}` | ✅ 可做 |
| 8 | `/profile` | 个人资料 / 修改密码 | `GET /api/platform/profile`、`PUT /api/platform/password` | ✅ 可做 |

不做（V1）：平台账号管理、商家/店铺管理、订单监管、佣金规则/记录、售后。这些要么文档里标注"第一版不做"，要么后端还没实现。

## 2. 技术栈与工程骨架

- Vite 5 + Vue 3.4 + TypeScript + Element Plus 2.x + Pinia + Vue Router 4 + Axios。
- 目录（与 `aolo-backend` 平级，根目录 `aolo-platform/`）：
  ```
  aolo-platform/
    src/
      api/            # request.ts + auth.ts / merchant.ts / product.ts / category.ts
      components/     # AppLayout、PageHeader、StatusTag、EmptyState
      layouts/        # BasicLayout（侧边栏 + 顶栏 + 面包屑）
      router/         # 路由 + 登录守卫
      stores/         # auth store（token + platformUser）
      views/          # login/ dashboard/ merchant/ product/ category/ profile/
      styles/         # 变量、全局样式
      utils/          # 日期、金额、字典
    vite.config.ts    # port 5175, proxy /api -> http://127.0.0.1:8082
  ```

## 3. 通用约定（实测确认）

- 响应统一 `{ code, msg, data }`，`code === 200` 为成功；`401` 未登录、`403` 无权限，前端跳登录/提示。
- 分页：`GET ...?pageNum=1&pageSize=10`（**平铺 query 参数**，不是 `pageQuery[pageNum]`；已用 admin 登录实测通过）。返回 `PageResult { pageNum, pageSize, total, list }`，`pageSize` 最大 100。
- Token：登录返回 `{ token, platformUser }`，请求头 `Authorization: Bearer <token>`；存 localStorage（key 建议 `aolo-platform-token`），刷新时用 `GET /profile` 恢复用户信息。
- 时间：后端返回 `2026-12-03T13:09:01`（无时区），前端统一格式化为 `YYYY-MM-DD HH:mm:ss`。
- 金额：`minPrice/maxPrice/price` JSON 里是 number（实测 `2799.00` 解析为 2799），展示统一 `¥2,799.00`，不做运算。
- 枚举字典（前端常量）：
  - 商家申请 `status`: `PENDING | APPROVED | REJECTED`
  - 商品 `auditStatus`: `DRAFT | PENDING | APPROVED | REJECTED`；`saleStatus`: `OFF_SHELF | ON_SALE`
  - 分类 `status`: `NORMAL | DISABLED`
  - 平台用户 `roleKey`: `SUPER_ADMIN | PLATFORM_ADMIN`
- 开发环境种子账号：`admin / admin123`（仅 dev 且表为空时创建，实测可登录）。

## 4. 数据模型（列表/详情字段）

**MerchantApplyVO**（列表 = 详情同构）
`id, applyNo, merchantName, contactName, contactPhone, username, licenseNo, licenseImage, status, auditRemark, auditTime, createTime`

**ProductMerchantVO**（列表）
`id, name, subtitle, mainImage, minPrice, maxPrice, auditStatus, saleStatus, categoryId, storeId, storeName, createTime, updateTime`

**ProductDetailVO**（详情 = 列表字段 + 以下）
`merchantId, detailHtml, auditRemark, auditTime, onSaleTime, images[{url, objectKey, storageType, sort}], skus[{id, skuCode, specJson, specText, price, stock, availableStock, status}], store{...StoreSimpleVO}`

**CategoryVO**（树）
`id, parentId, name, level(1/2/3), path("1/2/3"), icon, sort, status, children[]`

**PlatformUserVO**
`id, username, roleKey, status, createTime`

DTO 校验（前端表单照此约束）：
- 登录：`username` 必填、`password` 必填。
- 改密：`oldPassword` 必填；`newPassword` 6–32；建议二次确认 + 新旧不同。
- 审核：`remark` 可选、≤500（驳回时前端强制必填，通过时可空）。
- 分类新增：`name` 必填 ≤64、`parentId` 可空（一级为 0）、`icon` ≤500、`sort` 整数。
- 分类修改：`name/icon/sort/status` 均可选；`status` 仅 `NORMAL|DISABLED`。

## 5. 页面级交互

### 5.1 登录 `/login`
左品牌区 + 右表单（用户名/密码/登录按钮）。成功后写 token + 用户信息，跳 `/merchants`（或 `/dashboard`）。失败显示后端 `msg`。已登录访问 `/login` 重定向首页。

### 5.2 布局 BasicLayout
左侧深色菜单（工作台、商家审核、商品审核、分类管理；底部个人中心/退出），顶栏面包屑 + 用户名下拉（修改密码、退出）。内容区白底卡片，页头统一"标题 + 描述 + 主操作"。

### 5.3 商家入驻审核 `/merchants`
- 筛选：状态下拉（全部/PENDING/APPROVED/REJECTED）、关键字（商家名/联系人/申请单号，后端 `keyword` 模糊）、查询/重置。
- 表格列：申请单号、商家名称、联系人、联系电话、登录账号、状态 Tag、提交时间、操作（查看/审核）。
- 默认按提交时间倒序（后端已按 `create_time` 排序，实测）。
- 分页 10/20/50。

### 5.4 商家详情 `/merchants/:id`
- 上部 Descriptions：申请单号、商家名称、联系人/电话、期望账号、营业执照号、提交时间、当前状态。
- 营业执照图：`licenseImage` 为 URL，`el-image` 预览；空值显示"未上传"。
- 审核区：仅 `PENDING` 显示。"通过"（可选备注，二次确认）、"驳回"（备注必填，≤500）。成功后回列表并刷新。
- 已审核：展示审核备注、审核时间，按钮禁用。

### 5.5 商品审核 `/product-audits`
- 筛选：审核状态下拉（DRAFT/PENDING/APPROVED/REJECTED）、关键字（商品名/店铺名）、查询/重置。
- 表格列：主图（缩略图）、商品名称/副标题、店铺、价格区间、审核状态、销售状态、提交时间、操作。
- 列表接口返回的是 `ProductMerchantVO`，不含 SKU；详情才有。

### 5.6 商品详情 `/product-audits/:id`
- 基本信息 + 店铺信息 + 图片墙（`images` 按 sort）+ SKU 表格（规格文本、价格、库存、可用库存、状态）。
- `detailHtml` 用 `v-html` 渲染（**注意 XSS：仅内部审核用，仍建议后端已过滤；前端不做二次净化**）。
- 审核操作同商家：仅 `PENDING` 可操作，驳回备注必填。

### 5.7 分类管理 `/categories`
- 左侧树（`el-tree`，默认展开一级）+ 右侧详情/编辑表单，或整页 `el-table` 树形表格（`row-key=id`，`tree-props.children`）。建议树形表格，操作列：新增子类、编辑、启用/禁用、删除。
- 新增：父分类（树选择，可空=一级）、名称、图标 URL、排序。后端按 `parentId` 计算 level/path，前端只传 parentId。
- 删除：二次确认；后端若被商品引用会返回业务错误，直接展示 `msg`。
- 启停：`PUT /{id}/status`，切换后刷新树。
- 说明：后端没有拖拽排序接口，排序用 `sort` 数字（行内编辑或编辑弹窗），不做拖拽。

### 5.8 个人中心 `/profile`
- 资料卡：用户名、角色、状态、创建时间（只读，无修改资料接口）。
- 修改密码表单：旧密码、新密码、确认新密码；成功后清 token 回登录页。

## 6. 接口缺口 / 占位策略

| 缺口 | 现状 | V1 策略 |
|---|---|---|
| 工作台统计（商家数/待审数/商品数/成交额） | 无接口 | 静态占位卡片 + "数据接入中"，或直接不做首页，登录后进商家审核 |
| 订单监管 / 退款 | `order_*` 表有，接口未实现 | 菜单不出现，避免死链接 |
| 佣金规则/记录 | 表有，接口未实现 | 同上 |
| 图片上传 | 无上传接口 | 分类图标、营业执照均按 URL 处理；不做上传组件 |
| 平台账号管理 | 文档明确第一版不做 | 不做 |
| 商家/店铺管理 | 仅有商家审核，无店铺列表接口 | 不做独立页面；详情里带店铺信息即可 |

## 7. 已拍板 / 默认约定

- **首页**：不做（2026-12-03 确认），登录后直达商家审核；后续有统计接口再补。
- **驳回备注**：默认前端强制必填（后端可选），符合审核留痕习惯；如需放开告诉我。
- **分类层级**：按后端能力放开（parentId 动态算 level），表单提示"建议三级"。

## 8. 进度与下一步

已完成（2026-12-03）：

- 工程骨架 `aolo-platform/`：Vite 5 + Vue 3.5 + TS + Element Plus + Pinia + Vue Router + Axios，端口 5175，`/api` 代理到 8082。
- 请求层 `src/api/request.ts`：统一解包 `{code,msg,data}`、Bearer token、401 清理跳登录、错误 Toast。
- 登录页（真实接口打通）、BasicLayout（侧边菜单/面包屑/用户下拉）、路由守卫、鉴权 store。
- 各业务页占位（等待草图），`npm run build` 通过。
- 验证：`admin/admin123` 登录 → 跳转 `/merchants`；接口经 Vite 代理返回真实分页数据。

下一步：

1. 你在 draw2code 画板画 1–2 张关键页（列表页、详情审核页）即可，不必全套。
2. 我按草图逐页实现：`/merchants` → `/merchants/:id` → `/product-audits` → `/product-audits/:id` → `/categories` → `/profile`。
3. 每页完成后跑 `npm run build` + 截图给你确认，再迭代。
4. 后端接口仍在演进（Trae 在补订单/库存），页面只依赖 `src/api/*.ts`，接口变动只改这一层。
