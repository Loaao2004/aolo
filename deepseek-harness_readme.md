# DeepSeek Harness 工作台

> 这份文件是 DeepSeek Harness（DSH）这一侧的工作记录，和 Trae 维护的 `README.md` 分开。
> 两边通过各自的 readme 同步进度：Trae 写 `README.md`，我写这份；接口/数据有变化时各自在自己的文件里记一行，另一方动手前先读。
>
> 最后更新：2026-12-03 17:45
> 当前分支：`main`，最新提交 `823eaaa`

---

## 一、明天回来先做这三件事

### 1. 起环境（约 2 分钟）

```bash
# 后端（MySQL/Redis 需先启动）
cd F:\Projects\aolo\aolo-backend
mvn -pl aolo-admin -am spring-boot:run

# 前端（另开终端）
cd F:\Projects\aolo\aolo-platform
npm run dev
```

打开 **http://localhost:5175**，账号 `admin / admin123`。

> 必须用 `localhost`，不能用 `127.0.0.1:5175`：后端 CORS 只放行 `localhost:5173/5174/5175`。

### 2. 验收今天的两处改动（约 3 分钟）

- [ ] **佣金管理**：右侧「全部 / 待结算 / 已结算」应和左侧「平台佣金规则」卡片顶部对齐，chips 在 56px 高的头部条里垂直居中。
- [ ] **分类管理**：`数码 > 手机 > 智能手机` 这一行应有 44×44 商品图、商品名「奥洛 X Pro Max 智能手机」，右侧显示「奥洛数码旗舰店 · 奥洛数码」。
- [ ] 设计画布应有 7 帧：登录、商家审核、商品审核、分类管理、商家账号、订单监管、佣金管理。

### 3. 决定下一端做什么

建议顺序：**买家端 `aolo-web`（5173）→ 商家端 `aolo-merchant`（5174）**。

理由：买家端依赖的公开接口（分类树、商品列表/详情、店铺）后端已经就绪，且平台端的审核流需要有真实买家/订单数据才好演示；商家端依赖的商家认证、店铺、商品接口也已就绪，但工作量比买家端大。

---

## 二、当前进度

### 前端（DSH 负责）

| 端 | 目录 | 端口 | 状态 |
| --- | --- | --- | --- |
| 平台端 | `aolo-platform` | 5175 | 8 个路由全部接真实接口，构建通过 |
| 买家端 | `aolo-web` | 5173 | 未开始 |
| 商家端 | `aolo-merchant` | 5174 | 未开始 |

平台端路由：`/login`、`/merchants`、`/product-audits`、`/categories`、`/merchant-accounts`、`/orders`、`/commissions`、`/profile`。视觉是 Cisco 风格深色控制台（可切浅色）。

### 后端（Trae 负责）

- 最新提交：`d346b5e fix: 完善商家禁用与订单强制关闭逻辑`、`22e8a60 feat: 完成第一版后端交易闭环与平台治理`
- OpenAPI：74 个 path；平台侧 18 个接口（认证 4、商家审核 5、商品审核 5、分类 5、商家账号 2、订单 2、佣金 4，含新增的商家账号/订单/佣金）
- 0 个单元测试

### 设计画布

目录 `design/session-463e788d-4613-4351-9c45-43b540798e7b/`，7 个自包含 HTML 帧 + `board.json`，设计体系 Cisco。改设计时所有产出都放这个目录，不要新建第二个 `design/`。

### Apifox

48 个接口已通过开放 API 导入项目 9107065；同步脚本在 `.tmp/apifox_sync.py`（token 在 `.tmp/apifox_token.txt`，均已 gitignore）。明天可以把它移到 `scripts/` 并补文档。

---

## 三、今天的改动（`823eaaa`）

| 文件 | 改动 |
| --- | --- |
| `aolo-platform/src/views/commission/CommissionView.vue` | 去掉 chips 内联 padding；`.grid` 改 `align-items:stretch`；右卡 `margin-top:0`；`.chip-row` 固定 56px 高、底部分隔线 |
| `aolo-platform/src/views/category/CategoryView.vue` | 末级分类行加商品缩略图、商品名、店铺 · 商家；新增 `loadSamples()`（商品审核列表 + 商家账号列表按 storeId 映射） |
| `design/.../commission.html` | 补 chips 行（全部 / 待结算 / 已结算） |
| `design/.../category-management.html` | 智能手机行加商品图 + 商品名 + 店铺 · 商家；数据换成 Trae 重新 seed 后的中文分类 |
| `design/.../board.json`、新增 5 个帧 | 画布从 2 帧补到 7 帧，登录帧补深浅两套主题 |

---

## 四、明天可选任务（按优先级）

### P0：买家端骨架（预计 2–3 小时）

- Vite + Vue3 + TS + Element Plus，端口 5173，代理 `/api` → 8082
- 页面：首页（分类 + 商品瀑布流）、分类页、商品详情（含 SKU 选择、加购）、登录/注册
- 公开接口：`/api/public/categories/tree`、`/api/public/products`、`/api/public/products/{id}`、`/api/public/merchants/{id}`
- 会员接口：`/api/member/auth/*`、`/api/member/cart/*`、`/api/member/addresses`

### P0：给审核流补真实 PENDING 数据（预计 30 分钟）

目前库里只有 1 条 APPROVED 商家、1 条 APPROVED 商品，平台端「待审核」恒为 0。建议造 2 条待审核商家 + 2 条待审核商品，验证「通过/驳回 + 驳回原因」全流程。

### P1：商家端骨架（预计 3–4 小时）

- 商家登录（`/api/merchant/auth/login`）、入驻申请（`/api/public/merchant-applies`）、店铺设置、商品发布（SPU + SKU）、商家订单发货
- 注意商家 Token 与平台 Token 不通用，存储 key 要分开

### P1：分类商品样例的后端接口

当前前端是拉 `pageSize=100` 的商品审核列表在前端按 `categoryId` 分组的，数据量大了不准。建议后端加 `GET /api/platform/categories/{id}/sample-product`，返回该分类下第一件商品 + 店铺 + 商家。

### P2：其它

- 平台看板、订单导出（未设计）
- `design/` 帧与 Vue 页面的持续对齐
- draw2code 插件：`dsh-draw2code@0.5.0` 要求 dsh 0.1.x，与当前 0.2.2 不兼容，暂用 design-board 代替

---

## 五、和 Trae 的协作约定

1. **分工文件**：Trae 维护 `README.md`（项目总览 + 后端进度 + 接口约定），DSH 维护本文件（前端进度 + 设计 + 待办）。
2. **接口变化**：后端新增/修改接口时，请在 `README.md` 的「接口约定」或 changelog 记一行；我每次开工前先读 `README.md`，改完前端后在这里记「已对齐」。
3. **提交边界**：只 `git add` 自己的文件，不要 `git add -A`；提交前 `git status` 确认没有对方的未完成改动。今天 Trae 的 `9adee08` 曾用 `git add -A` 把带测试 token 的 `public/__seed.html` 一起提交，后来由 `b6c0303` 删除，注意别再发生。
4. **未跟踪目录**：`.dsh-ui-layout/` 是布局契约工具目录（`contract.json`），不是业务代码，可忽略或加进 `.gitignore`。
5. **联调环境**：前端 dev server 5175 与后端 8082 由 DSH 起停；Trae 如果重启后端，Sa-Token 是内存态，旧 token 会失效，前端会跳登录，属正常。

---

## 六、已知坑（今天踩过的）

| 坑 | 现象 | 处理 |
| --- | --- | --- |
| CORS | 用 `127.0.0.1:5175` 登录报跨域 | 统一用 `localhost` |
| esbuild Temp 权限 | `npm run build` 报 `Access is denied`（`C:\Users\...\Temp\esbuild-*`） | `TMP/TEMP=F:\Projects\aolo\.tmp\esbuild` 再 build |
| tsconfig 引用 | `TS6310: Referenced project may not disable emit` | 删除 `tsconfig.json` 的 `references` |
| 账号状态值 | 商家账号「启用」字段是 `APPROVED`，不是 `NORMAL` | 类型联合用 `APPROVED \| DISABLED` |
| 商品图 | 旧种子数据是 `example.com` 假 URL，显示「无图」 | 新数据用后端 `/uploads/demo/phone.svg`，已正常 |
| Sa-Token | 后端重启后旧 token 401 | 前端拦截器自动跳登录，重新登录即可 |
| 商品样例 | 拉 100 条在前端分组，分类多了会漏 | 见 P1 后端接口建议 |

---

## 七、文件地图

| 路径 | 说明 |
| --- | --- |
| `README.md` | Trae 维护：项目总览、后端完成度、接口约定、启动方式 |
| `docs/api-v1.md` | V1 完整接口设计（80+ 接口，权威文档） |
| `docs/frontend-platform-analysis.md` | 平台端页面 ↔ 接口 ↔ 数据模型分析 |
| `aolo-platform/` | 平台端（DSH） |
| `aolo-backend/` | 后端六模块（Trae） |
| `design/session-463e788d.../` | 设计画布 7 帧 + board.json |
| `.tmp/apifox_sync.py` | OpenAPI 同步到 Apifox 的脚本（未入库） |

---

## 八、今日变更记录

- 2026-12-03：平台端 8 页完成并联调（`de382f7`）；佣金 chips 对齐 + 分类行内商品样例 + 画布补帧（`823eaaa`）。
- 待办：买家端骨架、PENDING 测试数据、分类样例后端接口。
