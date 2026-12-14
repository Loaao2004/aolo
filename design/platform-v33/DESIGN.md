# Aolo 平台管理 V3.3 · 设计样板与落地说明

> 样板目录：`design/platform-v33/`，双击任意 `.html` 即可离线查看（无构建、无服务器、无外网请求）。
> 目标：把平台端（运营 / 治理中枢）从「Element Plus 默认后台」升级为一套**权威、结构化、高密度**的治理控制台，并与买家端 / 商家端共用同一品牌基因。

## 1. 设计方向

- 风格：**governance console**（墨色侧栏 + 暖米内容区的治理控制台）
- 关键词：权威、结构化、可审计、高信息密度、克制
- 与商家端的关系：同源 token（暖米底 / 柿子橙 / 衬线标题），但气质不同——
  - 商家端是「暖色轻盈经营台」，侧栏暖白、圆角 18px、字号 13.5px；
  - 平台端是「治理中枢」，侧栏**墨色 `#221f1b`**、卡片圆角收到 **14px**、正文 **13px**、行高 44px 的紧凑表格。
- 视觉落点：
  - 橙色只出现在**主按钮 / 选中态 / 关键数字 / 警示**，绝不整屏铺色；
  - 侧栏选中项 = 浅橙底 + 橙色左边条 3px + 浅橙描边（三者同时出现，保证墨底上的可辨识度）；
  - 页面标题、KPI 数字、品牌字用衬线 `--font-display`，其余全部无衬线，形成「公文式标题 + 后台正文」的层次；
  - 所有数字 `font-variant-numeric: tabular-nums`，金额、笔数、时间在列内右对齐或等宽。
- 明确不做：蓝紫渐变、默认 Element Plus 蓝、金色奢华风、24px+ 圆角卡片堆叠、装饰性插画、动效堆砌。

## 2. Design Tokens

与 `buyer-v32` / `merchant-v33` 同源，新增「墨色侧栏」与平台骨架尺寸。落地建议放到 `aolo-platform/src/styles/tokens.css` 并全局引入。

| Token | 值 | 用途 |
|---|---|---|
| `--primary` | `#e35d2f` | 柿子橙：主按钮、选中态、关键数字、图表柱 |
| `--primary-hover` | `#c94e24` | 主按钮 hover |
| `--primary-soft` | `#fbeae1` | 选中菜单底、轻提示、进行中状态 |
| `--primary-deep` | `#a93e1b` | 橙底上的深色文字 |
| `--ink` / `--ink-soft` | `#221f1b` / `#3a352f` | 标题 / 正文 |
| `--sub` / `--muted` | `#6f6a62` / `#9c968c` | 次要文字 / 表头与时间 |
| `--bg` | `#f6f2eb` | 页面背景（暖米色） |
| `--surface` / `--surface-warm` | `#ffffff` / `#fbf7f1` | 内容卡 / 表头与卡片底栏 |
| `--border` / `--border-strong` | `#e7dfd3` / `#d8cdbd` | 分隔线 / 描边按钮 |
| `--success` / `--warning` / `--danger` | `#3e7c59` / `#b7791f` / `#c0392b` | 已通过 / 待审与超时 / 驳回与仲裁 |
| `--gold` | `#c8a24a` | 7 日移动平均线、退货退款标记、提示图标 |
| **`--side-bg`** | `#221f1b` | **平台侧栏底色（墨色，平台端专属）** |
| **`--side-fg` / `--side-fg-soft`** | `#efe8dd` / `#c9c0b3` | 侧栏文字 / 未选中菜单文字 |
| **`--side-muted`** | `rgba(239,232,221,.38)` | 侧栏分组标题、版本号 |
| **`--side-line`** | `rgba(255,255,255,.085)` | 侧栏内分隔线 |
| **`--side-active`** | `rgba(227,93,47,.14)` | 选中项底色 |
| `--radius-sm` / `--radius` / `--radius-card` | `8px` / `10px` / `14px` | 输入框 / 小元素 / 内容卡（比商家端更紧） |
| `--shadow-sm` / `--shadow-md` / `--shadow-lg` | 见 `styles.css` | 卡片 / hover 抬升 / 浮层 |
| `--font-display` | 思源宋体 / Noto Serif SC / Georgia | 品牌字、页面标题、KPI 数字 |
| `--font-sans` | PingFang SC / 微软雅黑 / Noto Sans SC | 正文、表单、表格 |
| `--side-w` / `--top-h` / `--content-max` | `240px` / `60px` / `1440px` | 骨架尺寸 |

**字号阶梯**：9.5 / 10 / 10.5 / 11 / 11.5 / 12 / 12.5 / 13 / 13.5 / 14 / 15 / 16 / 19 / 21 / 23 / 27。
正文 12.5–13px，页面主标题 21px（衬线），KPI 数字 27px，表格 12.5px、表头 11px，tag 10.5px，侧栏 12.5px。

**间距**：4px 基准（4/6/8/10/12/14/16/18/20/24）。卡片间距 14px，内容区内边距 20px。

**图标**：Lucide 线性图标，14/16/18px，stroke 1.7，`currentColor`；由 `shell.js` 注入 sprite（`#i-xxx`），页面不引入图标库、不引入任何 CDN。

## 3. 页面与现有文件映射

| 原型 | 现有文件 | 改造要点 |
|---|---|---|
| `index.html` 数据看板 | `aolo-platform/src/views/dashboard/DashboardView.vue` | 4 张 KPI（本月 GMV / 今日订单 / 在营商家 / 会员）+ 14 天交易趋势（内联 SVG 柱 + 7 日均线）+ 商家 GMV Top5 + 待办中心（4 项）+ 类目销售占比（纯 CSS 条）+ 治理动态 |
| `merchants.html` 商家审核 | `views/merchant/MerchantListView.vue` | 状态 tabs（待审核 / 已通过 / 已驳回 / 已冻结）+ 表格（店铺、主体、主营类目、提交时间、状态、操作）+ 右侧审核抽屉（资质图占位、主体信息、通过 / 驳回 + 驳回原因）+ 审核口径卡 |
| `product-audits.html` 商品审核 | `views/product/ProductAuditListView.vue` | 待审商品卡列表（图 / 标题 / 店铺 / 类目 / 价格 / 提交时间 / 风险说明）+ 批量通过（全选联动）+ 单条通过 / 驳回（必须选原因） |
| `orders.html` 订单监管 | `views/order/PlatformOrdersView.vue` | 筛选行（商家 / 状态 / 日期区间 / 订单号）+ 汇总条（笔数 / 金额 / 退款额）+ 紧凑订单表 + 分页 |
| `categories.html` 分类管理 | `views/category/CategoryView.vue` | 左侧三级分类树（12 / 50 / 105）+ 分类统计 + 右侧编辑面板（名称 / 父级 / 排序 / 图标 / 状态）+ 顶部新增分类 |
| `roles.html` 角色权限 | `views/rbac/RolesView.vue` | 左侧角色卡（超级管理员 / 运营 / 审核员 / 财务）+ 右侧权限矩阵（15 模块 × 查看/新增/编辑/删除/审核，真实 checkbox）+ 已勾选计数 |
| `after-sales.html` 售后监管 | `views/after-sales/AfterSaleListView.vue` | 仲裁队列卡（争议原因 / 买卖双方诉求 / 金额 / 时效倒计时）+ 详情侧栏（证据图占位、调解记录、裁决按钮 / 重试退款） |
| 侧栏 + 顶栏 | `src/layouts/BasicLayout.vue` | 唯一 shell：墨色侧栏 240px（治理 / 交易 / 运营 / 权限 4 分组）+ 顶栏 60px（面包屑、全局搜索、通知、管理员头像）；≤1023px 折叠为抽屉 |

> 侧栏中「违规处罚 / 审核历史 / 佣金管理 / 优惠券 / 首页 Banner / 限时秒杀 / 平台账号 / 审计日志」本样板未出页，链接为 `#`，样式与角标状态已给全，可直接对齐 `views/governance/PenaltyListView.vue`、`views/governance/AuditHistoryView.vue`、`views/commission/CommissionView.vue`、`views/coupons/CouponListView.vue`、`views/banners/BannerListView.vue`、`views/seckill/SeckillListView.vue`、`views/rbac/PlatformAccountsView.vue`、`views/rbac/AuditLogsView.vue`。

## 4. 骨架与布局

```
┌──────────── 240px ────────────┬──────────────────────────────────────────────┐
│ 品牌区 Aolo / 平台治理中枢      │ 顶栏 60px：面包屑+页面名 │ 环境 搜索 通知 头像 │
│ 分组：治理 / 交易 / 运营 / 权限 ├──────────────────────────────────────────────┤
│ 菜单项 38px（图标 18 + 文字 12.5）│ 内容区：max 1440px，padding 20px              │
│ 角标：3 / 7 / 1 / 2            │ 卡片 14px 圆角 + 1px 边框 + shadow-sm          │
│ 底部：治理队列提示 + PROD·v3.3  │                                              │
└───────────────────────────────┴──────────────────────────────────────────────┘
```

- 侧栏：`position: fixed`，墨色底 + 右侧 1px 深色描边；`side-nav` 内边距 12px，菜单项 38px / 圆角 8px。
  - 未选中：文字 `--side-fg-soft`，图标 `rgba(239,232,221,.48)`；
  - hover：`rgba(255,255,255,.055)` 底 + 白字 + 橙图标；
  - 选中：`rgba(227,93,47,.14)` 底 + `rgba(227,93,47,.45)` 1px 描边 + `::before` 左侧 3px 橙条（`left:-13px`，贴侧栏内边缘）。
- 顶栏：`position: sticky; top: 0`，白底 94% + `backdrop-filter: blur(12px)`；顺序固定为 **环境标识 → 全局搜索 → 通知（红点）→ 头像 + 角色**。
- 内容卡：白底、14px 圆角、1px 边框、`--shadow-sm`；卡头 48px；卡底 `--surface-warm` 承载分页与批量操作。
- 表格：表头 `--surface-warm` + 11px 字；单元格 `12px 14px`（行高 44px）；斑马纹 `#fdfbf8`；hover `#fdf2ea`；风险行 `#fdf7f2`；选中行 `#fdf4ee` + 首列 3px 内阴影橙条。
- 图表：仅内联 SVG（`viewBox="0 0 780 214"`），柱用 `--primary`、今日用 `--primary-deep`、7 日均线用 `--gold`、网格 `--border` 虚线；无图表库、无 Canvas。

## 5. 组件规范

| 组件 | 规范 |
|---|---|
| 主按钮 `.btn-primary` | 橙底白字，h34 / px13 / radius 8，`0 3px 8px rgba(227,93,47,.2)`；hover 变 `--primary-hover` |
| 次按钮 `.btn-outline` | 白底 + `--border-strong` 描边；`.danger` 变体用于驳回、删除 |
| 小按钮 `.btn-sm` | h28 / px9 / radius 7 / 11.5px，用于表格行内与卡片操作 |
| 链接按钮 `.link-btn` | 橙色文字，行内用 `·`（`.sep::after`）分隔 |
| 禁用态 | `.is-disabled` + `aria-disabled="true"`（**不要用原生 `disabled`**，否则 `data-tip` tooltip 不触发），透明度 .45 + `cursor: not-allowed` |
| 状态 pill `.pill` | h21 / 11px / 圆角 5 / 前置 5px 圆点；`warn` 待审、`primary` 进行中、`success` 已通过、`danger` 驳回/仲裁、`gray` 冻结/取消 |
| 标签 `.tag` | 10.5px / padding 1px 5px / 圆角 4 / 1px 同色系描边；用于类目、风险提示、SLA |
| 状态 tabs `.tab` | h28 / radius 6 / 选中 `--primary-soft` + 橙字加粗；`em` 显示数量（10px `--muted`） |
| 表格复选框 | 15px，`accent-color: var(--primary)`；**禁用但已勾选**（内置角色）用 `accent-color:#8f887c` 且 `opacity:1`，保证灰底白勾可读 |
| 输入框 | h34 / radius 8 / 12px；focus 橙描边 + `0 0 0 3px rgba(227,93,47,.1)` 光晕 |
| 下拉 | 原生 `select` + `.select-wrap::after` 绘制的 5px 箭头（避免额外图标节点）；卡片内下拉 `width:100%` |
| 开关 | 36×20 轨道，选中 `--primary`，滑块 14px 白点 `translateX(16px)` |
| 审核抽屉 `.review-drawer` | 372px，`position: sticky; top: calc(var(--top-h) + 14px)`；≤1180px 变为列表下方整宽 |
| 资质 / 证据占位 | `.doc-thumb`（3:4 虚线条纹底 + 图标 + 名称）、`.doc-thumb.is-missing`（红条纹 + 右上「缺页」角标）、`.evidence`（1:1 虚线） |
| 分类树 `.tree` | 行高 36px；缩进 0 / 28 / 48px；`chevron-right` 展开时 `rotate(90deg)`；一级显示「二级数 / 三级数」，二级显示三级数，三级不显示角标 |
| 权限矩阵 `.perm-table` | 分组行 28px 大写小字；数据行 40px；模块名 + 权限点 `code`；5 个操作列居中 |
| 仲裁卡 `.as-card` | 争议原因 12.5px 加粗；`.claim.buyer` 橙色左边框、`.claim.merchant` 金色左边框；倒计时等宽字体 |
| Tooltip | 纯 CSS：`data-tip="文案"`，hover/focus 出现，默认向上，`data-tip-pos="bottom"` 向下 |
| 空态 `.empty` | 图标 32px + 主文案 13px + 辅助文案 11.5px，居中 44px 内边距 |

## 6. 数据与状态口径

`mock.js` 字段形状对齐 `aolo-platform/src/api/*.ts`，落地时直接换接口返回：

- `kpis` / `trend` → `PlatformDashboard`（`merchantTotal`、`merchantApproved`、`orderToday`、`salesToday`、`trend[]`）。
- `merchants` → `MerchantApply`（`applyNo`、`licenseNo`、`licenseImage`、`status`、`auditRemark`、`auditTime`）。
- `productAudits` → `ProductMerchant`（`auditStatus`、`saleStatus`、`storeName`、`categoryId`）。
- `orders` → `PlatformOrder`（`orderNo`、`payAmount`、`refundAmount` 为样板补充字段）。
- `categories` → `Category`（`level`、`path`、`sort`、`status`、`children`）。
- `roles` / `rolePermissions` → `PlatformRole` + `menuIds`（权限矩阵是 `menus` 的可视化形态）。
- `afterSales` → `AfterSaleDetail`（`status`、`platformRemark`、`logs`、`refund`）。

**自洽约定（验收会逐条对）**

1. 看板 4 个 KPI 与 `mock.js` 一致：`¥1,286,400` / `428` / `36` / `9`。
2. 14 天 `trend` 合计 **= 1,286,400**（本月 GMV），末位 `12-14 = 128,640` 且 `orderCount = 428`（= 今日订单）；客单价约 ¥300。
3. 待审商家 3 / 待审商品 7 / 待处理仲裁 1 / 违规待处理 2，与侧栏角标、待办中心完全一致；侧栏底部「治理队列 13 项」= 3+7+1+2。
4. `status = PENDING` 的商家 `auditTime = null`、`auditRemark` 为空；`APPROVED / REJECTED / FROZEN` 才有审核时间与备注。
5. 驳回文案具体到材料，不写「资质不全」这类空话（示例：「食品经营许可证缺失第 2 页」）。
6. 仲裁倒计时只在 `PLATFORM_PENDING` 出现（`平台裁决剩余 12:48:33`）；`REFUND_FAILED` 显示「无需倒计时 · 等待重试」；`COMPLETED` 显示「已于 12-12 裁决完成」，三者互斥。
7. 订单页汇总条注明「全平台当日口径，与分页无关」，列表为第 1 页 12 条（共 428 条），不制造假合计。
8. 分类计数 12 / 50 / 105 与树节点角标一致；停用类目（生鲜果蔬、其他类目）以删除线 + 灰色呈现。

## 7. 响应式断点

| 断点 | 行为 |
|---|---|
| ≥1280 | 侧栏 240 常驻；KPI 4 列；看板双栏（趋势 1.55fr / 右栏 1fr）；审核「列表 + 372px 抽屉」；仲裁「列表 + 384px 面板」 |
| 1024–1279 | 内容内边距 18px；KPI 仍 4 列但字号降到 24px；审核 / 仲裁 / 分类 / 角色右栏收窄；`.col-hide-md` 隐藏「主营类目」「下单时间」等次要列；汇总条隐藏说明列 |
| ≤1023 | **侧栏折叠为抽屉**（`translateX(-100%)` + `.is-open`），主区 `margin-left: 0`，顶栏出现汉堡按钮，遮罩 `.mask`；滚动锁定 `body.no-scroll` |
| ≤900 | 隐藏顶栏搜索与环境标识；KPI 2 列；卡片头 `flex-wrap`（tabs 独占一行）；`.col-hide-sm` 隐藏次要列；表格内部横向滚动；角色卡单列；审核卡右侧操作区转为整宽一行 |
| ≤680 | KPI 单列；汇总条改单列；待办单列；分类图标选择器 6 列 |

自检尺寸：1440 / 1280 / 1024 / 900 / 768 / 390，均无整页横向溢出（表格内部滚动除外）。

## 8. 验收口径

1. 7 个页面共用同一个 shell，侧栏高亮由 `body[data-page]`（缺失时按文件名兜底）决定，页面内不得出现第二套导航。
2. 侧栏 4 个分组齐全（治理 / 交易 / 运营 / 权限），选中项同时具备浅橙底 + 浅橙描边 + 左侧 3px 橙条。
3. 看板 4 个 KPI 数值、趋势末位、待办数量与 `mock.js` 一致；趋势图无第三方库。
4. 商家审核：4 个状态 tab 可切换并过滤；表格 6 列不折行；抽屉展示资质（含缺页标记）、主体信息、驳回原因输入与两个结论按钮；待审记录无审核时间。
5. 商品审核：7 张待审卡；全选联动已选计数与「批量通过」可用态；单条驳回必须先选原因（下拉）。
6. 订单监管：筛选行 4 类条件齐全；汇总条展示笔数 / 金额 / 退款额；订单表 44px 行高、金额等宽右对齐。
7. 分类管理：三级树可展开 / 收起、选中联动右侧面板；面板含名称、父级、排序、图标、状态与保存 / 删除；顶部有「新增分类」。
8. 角色权限：切换 4 个角色卡即时刷新矩阵；超级管理员全选且禁用（灰）；其他角色为可交互真实 checkbox，底部「已勾选 N / 75」实时更新。
9. 售后监管：3 张仲裁卡状态与倒计时互不矛盾；详情侧栏含证据占位、调解记录、裁决（支持买家 / 驳回买家）+ 备注。
10. 所有 `<link>` / `<script src>` 均为相对路径，离线打开无 404、无 `http(s)://` 外链。
11. 断点 1440 / 1024 / 900 下无整页横向溢出；侧栏在 ≤1023 可由汉堡按钮唤出。

## 9. 给前端的关键实现点

1. token 抽到 `src/styles/tokens.css` 并全局引入；用 `.p-*` / `.ui-*` 前缀覆盖 Element Plus 的 `--el-color-primary`、`--el-border-radius-base`、`--el-font-size-base`，避免默认蓝与 4px 圆角。
2. `BasicLayout.vue` 按 `shell.js` 结构重写：`aside.side` 固定 240px 墨底，`main` 用 `margin-left: var(--side-w)`，顶栏 `sticky; top:0`；面包屑读 `route.meta.title` + 一级分组映射。
3. 侧栏用「分组数组」配置 `{ group, items[] }`；角标数量来自 `getDashboardOverview()`（`merchantPending`、`productPendingAudit`、`afterSalePending`、处罚待处理），不要写死。
4. `.nav-item.is-active::before` 的 `left: -13px` 与 `.side-nav` 的 `padding: 12px` 是绑定关系，改内边距必须同步，否则左侧橙条会离开侧栏边缘。
5. 表格统一 `table.data`，数字列加 `class="num"`，金额用 `¥` 小字号 + 600 权重；行高依赖 `td { height:44px; padding:12px 14px }`，不要再用 `line-height` 撑高。
6. 状态映射集中成字典（商家 / 商品 / 订单 / 售后各一份 `statusTone` + `statusLabel`），模板里只查表，禁止 `v-if` 分支配色。
7. 商家审核抽屉：`approveMerchant(id, remark)` / `rejectMerchant(id, remark)`；驳回 `remark` 前端必填（≥10 字），提交前用 `ElMessageBox` 二次确认，成功后刷新列表并保留 tab。
8. 商品审核：批量通过可先 `Promise.allSettled` 串单条接口或等后端批量接口；每条驳回原因必选，未选时按钮 `aria-disabled` + tooltip「需先选择驳回原因」。
9. 订单监管：筛选参数（`storeId`、`status`、`startDate`、`endDate`、`orderNo`）走 `listOrders`；汇总条独立取数，不要用当前页 `reduce` 伪装全量。
10. 分类管理：用自绘树（或 `el-tree` 配 `node-key`）替换；排序改动提交 `sort` 字段，停用类目要二次确认并提示「历史商品仍可访问」。
11. 角色权限：矩阵由 `listMenus()` 的模块 + 操作位动态生成；内置角色（`builtIn`）整表 `disabled` 并常显说明；保存走 `updateRoleMenus(id, menuIds)`。
12. 售后仲裁：`arbitrateAfterSale(no, { action, remark })`，`REFUND_FAILED` 走 `retryRefund(no)`；倒计时用 `expireTime` 计算，不要在模板里写死文案。
13. 禁用按钮统一 `.is-disabled` + `aria-disabled` 并保留 `data-tip`，原生 `disabled` 会屏蔽 hover 导致 tooltip 失效。
14. 列表内容（店铺名、驳回原因、买卖双方陈述）来自用户输入，渲染时统一转义（`Aolo.esc` 或 `v-text`），禁止 `v-html` 直出。
15. 侧栏折叠三处状态必须一起复位：`.side.is-open`、`.mask.is-open`、`body.no-scroll`；路由切换时自动关闭抽屉。
