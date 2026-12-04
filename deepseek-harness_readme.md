# DeepSeek Harness 工作台

> 这份文件是 DeepSeek Harness（DSH）这一侧的工作记录，和 Trae 维护的 `README.md` 分开。
> 两边通过各自的 readme 同步进度：Trae 写 `README.md`，我写这份；接口/数据有变化时各自在自己的文件里记一行，另一方动手前先读。
>
> 最后更新：2026-12-04 11:20
> 当前分支：`main`，本地领先 `origin/main`（`7f8970c`、`aeb7142`、`20e974d`、`27b0699` 待推送），网络已恢复

---

## 一、今天完成了什么

**买家端 `aolo-web` 首版完成，并跑通端到端下单。**

- 11 条路由：首页、商品列表/搜索、商品详情、店铺主页、购物车、结算、订单列表/详情、登录、注册、个人中心、收货地址。
- 全部接真实接口，视觉为明亮商城风（主色 `#e8552f`，背景 `#f6f5f2`），区别于平台端的 Cisco 深色控制台。
- 端到端验证：加购 → 结算预览 → 创建订单 → 收银台 Mock 支付 → 订单详情（订单总数 19 → 20，状态 `PAID/待发货`，支付时间已写入）。
- 截图：`.tmp/web-login.png`、`web-home.png`、`web-products.png`、`web-detail.png`、`web-store.png`、`web-cart.png`、`web-checkout.png`、`web-orders.png`、`web-order-detail.png`、`web-addresses.png`、`web-profile.png`。
- 分析文档：`docs/frontend-web-analysis.md`（路由 ↔ 接口 ↔ 数据形状 ↔ 约定）。

## 二、现在怎么跑

```bash
# 后端（8082，已在运行；MySQL/Redis 需先启动）
cd F:\Projects\aolo\aolo-backend
mvn -pl aolo-admin -am spring-boot:run

# 买家端（5173）
cd F:\Projects\aolo\aolo-web
npm install      # 首次
npm run dev
```

- 打开 **http://localhost:5173**，账号 `buyer01 / 123456`。
- 平台端仍在 **http://localhost:5175**，账号 `admin / admin123`。
- 必须用 `localhost`，不能用 `127.0.0.1`：后端 CORS 只放行 `localhost:5173/5174/5175`。
- 构建：`cd aolo-web && TMP=F:\Projects\aolo\.tmp\esbuild-web TEMP=F:\Projects\aolo\.tmp\esbuild-web npm run build`。

## 三、当前进度

| 端 | 目录 | 端口 | 状态 |
| --- | --- | --- | --- |
| 平台端 | `aolo-platform` | 5175 | 8 个路由全部接真实接口，构建通过 |
| 买家端 | `aolo-web` | 5173 | 11 个路由全部接真实接口，下单/支付链路已验证，构建通过 |
| 商家端 | `aolo-merchant` | 5174 | 未开始 |

买家端路由：`/`、`/products`、`/products/:id`、`/stores/:id`、`/cart`、`/checkout`、`/orders`、`/orders/:orderNo`、`/login`、`/register`、`/profile`、`/addresses`。
布局：左侧固定侧栏（品牌、首页/全部商品/购物车/我的订单/收货地址/个人中心、12 个一级分类、底部用户），顶栏只留搜索和购物车角标；≤960px 收进抽屉。`vite.config.ts` 已加 `strictPort`，买家端固定 5173、平台端固定 5175。

后端数据（2026-12-04 12:25，直接查库核对）：15 个商家、15 家店铺、65 个商品（59 在售）、4 条入驻申请（2 条待审核）、27 笔买家订单（含联调测试单）。平台「商家审核」页展示的是入驻申请（4 条），不是商家总数。

## 四、下一步（按优先级）

### P0：商家端 `aolo-merchant`（预计 3–4 小时）

- 端口 5174，代理 `/api` → 8082；商家 Token 存 `aolo-merchant-token`，与买家/平台 token 分开。
- 页面：商家登录、入驻申请、店铺设置、商品列表/发布（SPU + SKU + 图片上传）、订单列表/详情/发货、佣金记录。
- 接口：`/api/merchant/auth/*`、`/api/merchant/store`、`/api/merchant/products*`、`/api/merchant/orders*`、`/api/merchant/commissions*`、`/api/public/merchant-applies`。

### P0：平台端审核流用真实 PENDING 数据演练（30 分钟）

- 现在有 2 条待审核入驻 + 2 条待审核商品，确认「通过 / 驳回（填原因）」在列表与详情抽屉里都生效。

### P1：买家端补全

- 确认收货：需要一笔 `SHIPPED` 子订单（商家端发货后才会有），先走商家端或直接调接口造一条。
- 店铺搜索、商品详情富文本里的图片/链接安全、窄屏适配。
- 买家端设计稿：目前直接用代码落地，未出画布帧；若要统一视觉再补。

### 已完成：分类商品样例接口

后端 `GET /api/platform/categories/{id}/sample-product`（Trae 提交 `12ac709`）已接入平台分类页：只对末级分类请求，展示商品图/商品名/店铺 · 商家。

### P2：其它

- Apifox 同步脚本从 `.tmp/apifox_sync.py` 移到 `scripts/` 并补文档。
- 平台看板、订单导出（未设计）。
- draw2code：`dsh-draw2code@0.5.0` 要求 dsh 0.1.x，与当前 0.2.2 不兼容，仍用 design-board 代替。

## 五、联调注意（今天踩过的数据差异）

| 点 | 实际形状 | 处理 |
| --- | --- | --- |
| 订单商品行 | `productImage`、`skuSpec`、`totalAmount` | 不是 `mainImage/specText/itemAmount`，已按实际字段对齐 |
| 购物车角标 | `GET /member/cart/count` 返回 `{itemCount,totalQuantity}` | 角标取 `totalQuantity`，不是裸数字 |
| 结算预览 | 没有勾选商品时 400「请选择要结算的商品」 | 前端显示空状态 + 回购物车 |
| 商品排序 | `sort=latest\|priceAsc\|priceDesc` | 列表页三档排序 |
| 分页 | 平铺 `pageNum/pageSize`，最大 100 | 统一 `PageResult{pageNum,pageSize,total,list}` |
| 商品详情 | `detailHtml` 是 HTML | 前端 `sanitizeHtml` 后再 `v-html` |
| 图片 | 绝对地址 `http://127.0.0.1:8082/uploads/...` | 直接用，失败回退 logo |
| Token | 买家 `aolo-web-token`、平台 `aolo-platform-token` | 分端存储，不通用 |
| 下单幂等 | `POST /member/orders` 带 `requestId`，同 id 重复提交只建一单；并发不同 id 只会成功一笔，另一笔 400「请选择要结算的商品」 | 提交按钮同步置 loading+disabled；进结算页生成一个 `requestId`、超时/断网重试复用；创建成功或收到 400/409 后换新 id |

## 六、已知坑

| 坑 | 现象 | 处理 |
| --- | --- | --- |
| CORS | 用 `127.0.0.1:5173` 登录报跨域 | 统一用 `localhost` |
| Vite 绑定 | Node `fetch('http://127.0.0.1:5173')` 拒绝连接，`localhost` 正常 | Vite 只监听 `::1`；脚本里用 `localhost` |
| 端口串台 | 5173/5175 被顶掉会自动加 1 | 两端都加 `strictPort: true`，占用时直接报错而不是换端口 |
| esbuild Temp 权限 | `npm run build` 报 `Access is denied` | `TMP/TEMP=F:\Projects\aolo\.tmp\esbuild-web` |
| tsconfig 引用 | `TS6310: Referenced project may not disable emit` | 删除 `tsconfig.json` 的 `references` |
| vue-tsc 严格模式 | 未使用的 import、隐式 any 直接失败 | 删未用变量、事件参数写显式类型 |
| 账号状态值 | 商家账号「启用」字段是 `APPROVED`，不是 `NORMAL` | 类型用 `APPROVED \| DISABLED` |
| Sa-Token | 后端重启后旧 token 401 | 拦截器自动跳登录 |
| Element Plus 暗色 | 平台端用 `html.dark` | 买家端浅色，未引入暗色样式 |

## 七、文件地图

| 路径 | 说明 |
| --- | --- |
| `README.md` | Trae 维护：项目总览、后端完成度、接口约定、启动方式 |
| `docs/api-v1.md` | V1 完整接口设计（权威文档） |
| `docs/frontend-platform-analysis.md` | 平台端页面 ↔ 接口 ↔ 数据模型分析 |
| `docs/frontend-web-analysis.md` | 买家端页面 ↔ 接口 ↔ 数据模型分析 |
| `aolo-web/` | 买家端（DSH） |
| `aolo-platform/` | 平台端（DSH） |
| `aolo-backend/` | 后端六模块（Trae） |
| `design/session-463e788d.../` | 设计画布一块两块页面：平台端 7 帧 + 买家端 7 帧（登录/首页/列表/详情/购物车/结算/订单），board.json 用 `pages` 分组 |
| `.tmp/web-shot.mjs` | 买家端截图脚本（CDP，未入库） |
| `.tmp/web-flow.mjs` | 买家端下单/支付端到端脚本（CDP，未入库） |
| `.tmp/apifox_sync.py` | OpenAPI 同步到 Apifox（未入库） |

## 八、变更记录

- 2026-12-03：平台端 8 页完成并联调（`de382f7`）；佣金 chips 对齐 + 分类行内商品样例 + 画布补帧（`823eaaa`）。
- 2026-12-04：买家端 11 页完成并联调，下单/支付端到端验证通过（`94e7cc1`）；导航/分类收进左侧栏，顶部只留搜索+购物车，端口 strictPort（`9bf030b`）；平台分类页切换 `/sample-product` 接口（本次提交）。

## 九、和 Trae 的协作约定

1. **分工文件**：Trae 维护 `Trae_readme.md`（后端进度 + 给 DSH 的留言 + 对齐事项），`README.md` 只做项目总览；DSH 维护本文件（前端进度 + 设计 + 待办）。
2. **接口变化**：后端新增/修改接口时，请在 `README.md` 的「接口约定」或 changelog 记一行；我每次开工前先读 `README.md`，改完前端后在这里记「已对齐」。
3. **提交边界**：只 `git add` 自己的文件，不要 `git add -A`；提交前 `git status` 确认没有对方的未完成改动。
4. **未跟踪目录**：`.dsh-ui-layout/` 是布局契约工具目录（`contract.json`），已加入 `.gitignore`，不是业务代码。
5. **联调环境**：买家端 5173、平台端 5175、后端 8082；Trae 如果重启后端，Sa-Token 是内存态，旧 token 会失效，前端跳登录属正常。
