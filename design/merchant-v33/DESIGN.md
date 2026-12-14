# Aolo 商家中心 V3.3 · 设计样板与落地说明

> 样板目录：`design/merchant-v33/`，直接双击任意 `.html` 即可离线查看（无构建、无服务器、无外网请求）。
> 目标：把商家端从「Element Plus 默认后台感」升级到与买家端同一品牌体系（暖米色 + 柿子橙），同时保住后台的信息密度与操作效率。

## 1. 设计方向

- 风格：**warm editorial backoffice**（暖色、克制、专业的经营后台）
- 关键词：温暖、克制、专业、密度、可扫读
- 与买家端的关系：共用一套 token（背景 / 主色 / 字体 / 圆角 / 阴影），但把「大图大标题」换成「小字号高密度 + 明确状态色」。
- 明确不做：渐变蓝紫、24px+ 圆角卡片堆叠、金色奢华风、Element Plus 默认蓝、装饰性插画、动效堆砌。
- 视觉落点：
  - 暖米色页面底 + 暖白侧栏，橙色只出现在**主操作 / 选中态 / 关键数字**，不做大面积铺色；
  - 页面标题、KPI 数字、品牌字用衬线 `--font-display`，其余全部无衬线，形成「画册感标题 + 后台正文」的层次；
  - 表格斑马纹极浅（`#fdfbf8`），hover 浅橙（`#fdf2ea`），所有数字 `font-variant-numeric: tabular-nums`。

## 2. Design Tokens

与 `buyer-v32/styles.css` 同源，新增后台骨架尺寸。落地建议放到 `aolo-merchant/src/styles/tokens.css` 并全局引入。

| Token | 值 | 用途 |
|---|---|---|
| `--primary` | `#e35d2f` | 柿子橙：主按钮、选中态、关键数字、图表柱 |
| `--primary-hover` | `#c94e24` | 主按钮 hover |
| `--primary-soft` | `#fbeae1` | 选中菜单底、进行中售后、轻提示 |
| `--primary-deep` | `#a93e1b` | 橙底上的深色文字 |
| `--ink` / `--ink-soft` | `#221f1b` / `#3a352f` | 标题 / 正文 |
| `--sub` / `--muted` | `#6f6a62` / `#9c968c` | 次要文字 / 表头与时间 |
| `--bg` | `#f6f2eb` | 页面背景（暖米色） |
| `--surface` / `--surface-warm` | `#ffffff` / `#fbf7f1` | 内容卡 / 侧栏与表头 |
| `--border` / `--border-strong` | `#e7dfd3` / `#d8cdbd` | 分隔线 / 描边按钮 |
| `--success` / `--warning` / `--danger` | `#3e7c59` / `#b7791f` / `#c0392b` | 已完成 / 待发货与超时 / 拒绝与失败 |
| `--gold` | `#c8a24a` | 图表均线、评分星、精选标记 |
| `--radius-sm` / `--radius` / `--radius-card` | `10px` / `14px` / `18px` | 输入框 / 小卡 / 内容卡 |
| `--shadow-sm` / `--shadow-md` / `--shadow-lg` | 见 `styles.css` | 卡片 / hover 抬升 / 浮层 |
| `--font-display` | 思源宋体 / Noto Serif SC / Georgia | 品牌字、页面标题、KPI 数字 |
| `--font-sans` | PingFang SC / 微软雅黑 / Noto Sans SC | 正文、表单、表格 |
| `--side-w` / `--top-h` / `--content-max` | `232px` / `64px` / `1360px` | 骨架尺寸 |

**字号阶梯**：11 / 11.5 / 12 / 12.5 / 13 / 13.5 / 14 / 16 / 20 / 22 / 24 / 26 / 30。
正文 13–14px，页面主标题 22px，KPI 数字 30px，表格 13px、表头 11.5px，tag 11px。

**间距**：4px 基准（4/6/8/10/12/14/16/18/20/24）。

**图标**：Lucide 线性图标，16/18px，stroke 1.7，`currentColor`；由 `shell.js` 注入 sprite（`#i-xxx`），页面不引入图标库。

## 3. 页面与现有文件映射

| 原型 | 现有文件 | 改造要点 |
|---|---|---|
| `index.html` 工作台 | `aolo-merchant/src/views/home/HomeView.vue` | 4 张 KPI（今日销售额 / 待发货 / 进行中售后 / 在售商品）+ 近 14 天趋势（内联 SVG 柱 + 7 日均线）+ 待办卡 + 最近订单表（6 行）+ 店铺评分与健康卡 |
| `orders.html` 订单管理 | `views/orders/OrderListView.vue` | 状态 tabs 增加「待付款」；列表改表格；新增批量发货与底部批量条；`shippingBlocked` 行禁用「发货」并给 tooltip |
| `after-sales.html` 售后管理 | `views/after-sales/AfterSaleListView.vue` | 卡片式列表（缩略图 / 规格×数量 / 订单号 / 类型 / 退款额 / 倒计时）+ 右侧常驻处理面板（同意退款 / 拒绝 / 确认收到退货） |
| `products.html` 商品管理 | `views/products/ProductListView.vue` | 筛选行（分类 / 状态 / 审核 / 关键词）+ 表格（价格、SKU/库存、销售状态、审核 tag、更新时间）+ 批量上下架 |
| `store.html` 店铺设置 | `views/store/StoreView.vue` | 左表单（名称 / 简介 / 公告 / 联系方式 / 营业开关 / 运费模板）+ 右封面与 Logo 预览卡 + 资质卡 |
| `accounts.html` 子账号 | `views/accounts/SubAccountsView.vue` | 账号表（用户名 / 角色 / 状态 / 最近登录 / 操作）+ 角色说明卡 + 新增子账号 |
| 侧栏 + 顶栏 | `src/layouts/MerchantLayout.vue` | 全局唯一 shell：侧栏 232px（5 分组）+ 顶栏 64px（面包屑 / 搜索 / 通知 / 店铺切换 / 头像）；≤1023px 折叠抽屉 |

> 侧栏中「评价管理 / 佣金记录 / 通知中心 / 个人中心」本样板未出页面，链接为 `#`，样式与状态已给出。

## 4. 骨架与布局

```
┌────────── 232px ──────────┬─────────────────────────────────────────┐
│ 品牌区（Aolo 商家中心）    │ 顶栏 64px：面包屑+标题 │ 搜索 通知 店铺 头像 │
│ 分组菜单（40px/项）        ├─────────────────────────────────────────┤
│                           │ 内容区：max 1360px，padding 24px         │
│ 底部提示卡                │                                          │
└───────────────────────────┴─────────────────────────────────────────┘
```

- 侧栏：`position: fixed`，`--surface-warm` 底 + 右侧 1px `--border`；菜单项 40px 高、圆角 10px；选中态 `--primary-soft` 底 + 橙色图标 + 左侧 3px 橙条（`::before`，贴侧栏内边缘）；未选中墨色文字、图标 `--muted`。
- 顶栏：`position: sticky; top: 0`，半透明暖米底 + `backdrop-filter: blur(12px)`；右侧顺序固定为 **全局搜索 → 通知（红点）→ 店铺切换 → 头像 + 店铺名**。
- 内容卡：白底、18px 圆角、1px 边框、`--shadow-sm`；卡片之间 16px；卡头 52px 高，卡底用 `--surface-warm` 承载分页与批量操作。
- 表格：表头 `--surface-warm` + 11.5px 字；单元格 11px/14px 内边距；斑马纹 `#fdfbf8`；hover `#fdf2ea`；被锁定的行额外 `#fdf7f2` 底色。
- 图表：仅内联 SVG（`viewBox="0 0 760 208"`），柱用 `--primary`，7 日移动平均线用 `--gold`，网格为 `--border` 虚线；无任何图表库。

## 5. 组件规范

| 组件 | 规范 |
|---|---|
| 主按钮 `.btn-primary` | 橙底白字，h36 / px14 / radius 10，`0 4px 10px rgba(227,93,47,.2)`；hover 变 `--primary-hover` |
| 次按钮 `.btn-outline` | 白底 + `--border-strong` 描边，hover 描边与文字转橙 |
| 小按钮 `.btn-sm` | h30 / px10 / radius 8 / 12px 字，用于表格行内 |
| 链接按钮 `.link-btn` | 橙色文字，行内用 `·` 分隔（`.sep::after`） |
| 禁用态 | 用 `.is-disabled` + `aria-disabled="true"`（**不要用原生 `disabled`**，否则 tooltip 不触发），透明度 .5 + `cursor: not-allowed` |
| 状态 pill `.pill` | h22 / 11.5px / 圆角 6 / 前置 5px 圆点；`warn` 待发货、`primary` 进行中、`success` 已完成、`gray` 已取消、`danger` 失败/拒绝 |
| 标签 `.tag` | 11px / padding 1px 6px / 圆角 5 / 1px 同色系描边；用于审核状态、包邮、库存预警 |
| 状态 tabs `.tab` | h30 / radius 8 / 选中 `--primary-soft` + 橙字加粗；右侧 `em` 显示数量（11px `--muted`） |
| 表格复选框 | 15px，`accent-color: var(--primary)`；表头 `data-check-all`，行 `data-row-check` |
| 输入框 | h38 / radius 9 / 12.5px；focus 橙描边 + `0 0 0 3px rgba(227,93,47,.1)` 光晕 |
| 下拉 | 原生 `select` + `.select-wrap::after` 绘制的 6px 箭头，避免额外图标节点 |
| 开关 | 40×22 轨道，选中 `--primary`，滑块 16px 白点，`translateX(18px)` |
| 处理面板 `.as-panel` | 右侧 368px，`position: sticky; top: calc(var(--top-h)+16px)`；≤1180px 变为列表下方整宽 |
| Tooltip | 纯 CSS：`data-tip="文案"`，hover/focus 出现；默认向上，`data-tip-pos="bottom"` 向下 |
| 空态 `.empty` | 图标 34px + 主文案 13.5px + 辅助文案 12px，居中 48px 内边距 |

## 6. 数据与状态口径

- `mock.js` 字段形状对齐 `aolo-merchant/src/api/*.ts`：`MerchantOrder.subOrderNo`、`AfterSaleListItem.afterSaleNo`、`ProductMerchant.auditStatus / saleStatus`、`SubAccount.roleKey` 等，落地时直接换成接口返回。
- 订单状态色：`UNPAID` 灰 / `TO_SHIP` warning / `SHIPPED` primary / `COMPLETED` success / `CANCELLED` 灰。
- 售后状态色：`PENDING_MERCHANT` warning、`BUYER_RETURNED` primary、`REFUNDING` primary、`COMPLETED` success、`MERCHANT_REJECTED` 灰。
- 售后类型用 tag 区分：仅退款 `primary`、退货退款 `gold`。
- 金额、时间、状态自洽约定：
  - 待发货订单 `shipTime = null`，已发货/已完成才有 `logisticsNo` 与 `shipTime`；
  - 待付款订单 `payTime = null`；
  - 已取消订单无发货信息，备注写「超时未支付，系统自动取消」；
  - 倒计时与状态绑定：`PENDING_MERCHANT` 显示「商家处理剩余」，`BUYER_RETURNED` 显示「确认收货剩余」，`REFUNDING` 显示「退款处理中」且不再倒计时。
- 页面内列表由各页内联脚本从 `window.DB` 渲染，`shell.js` 只负责壳与交互，避免数据两处维护。

## 7. 响应式断点

| 断点 | 行为 |
|---|---|
| ≥1280 | 4 列 KPI；工作台双栏（趋势 1.6fr / 待办 1fr）；售后「列表 + 368px 面板」 |
| 1024–1279 | KPI 保持 4 列（1279 以下转 2 列）；搜索框收窄；侧栏仍常驻 |
| ≤1023 | **侧栏折叠为抽屉**（`transform: translateX(-100%)` + `.is-open`），主区 `margin-left: 0`，顶栏出现汉堡按钮，遮罩 `.mask` |
| ≤900 | 隐藏顶栏全局搜索；表格用横向滚动，`.col-hide-sm` 隐藏次要列；表单单列；角色卡单列 |
| ≤680 | KPI 单列；隐藏店铺切换；卡片底栏换行 |

自检尺寸：1440 / 1280 / 1024 / 900 / 768 / 390，均不得出现横向溢出（表格内部横向滚动除外）。

## 8. 验收口径

1. 6 个页面共用同一个 shell，侧栏高亮由 `body[data-page]`（缺失时按文件名兜底）决定，页面内不得出现第二套导航。
2. 侧栏 5 个分组齐全：经营概览 / 商品 / 交易 / 店铺 / 账号；选中项有浅橙底 + 橙色图标 + 左侧 3px 橙条。
3. 工作台 4 张 KPI 数值与 `mock.js` 一致（¥12,480 / 8 / 3 / 126），趋势末位 = 今日销售额，图表无第三方库。
4. 订单页存在一行「进行中售后」的禁用发货按钮，hover 出现 tooltip「存在进行中的售后，不能发货」，行底色与 `售后` tag 同步。
5. 售后页 3 条进行中售后状态、倒计时文案互不矛盾；处理面板包含同意退款 / 拒绝 / 确认收到退货。
6. 商品页能同时看到在售、已下架、待审核、已驳回四种状态，以及低库存与售罄的差异表达。
7. 店铺页表单可编辑，右侧封面与 Logo 预览卡随内容变化（落地时双向绑定）。
8. 所有页面 `<link>` / `<script src>` 均为相对路径，离线打开无 404、无 `http(s)://` 外链。
9. 断点 1440 / 1024 / 900 / 390 下无横向溢出；侧栏在 ≤1023 可被汉堡按钮唤出。

## 9. 给前端的关键实现点

1. 把 token 抽到 `src/styles/tokens.css`，用 `.m-*` 或 `.ui-*` 前缀覆盖 Element Plus 的 `--el-color-primary`、`--el-border-radius-base`，避免出现默认蓝。
2. `MerchantLayout.vue` 按 `shell.js` 的结构重写：`aside.side` 固定 232px，`main` 用 `margin-left: var(--side-w)`，顶栏 `sticky`。
3. 侧栏数据用「分组数组」配置（`group + items[]`），高亮取 `route.meta.activeMenu || route.name`；待发货/售后数量来自 `getTodoCounts()`。
4. `.nav-item.is-active::before` 的左边距为 `-12px`，用于贴住侧栏内边缘；改侧栏内边距时必须同步。
5. 表格统一用 `table.data`，数字列加 `class="num"`；金额展示 `¥` 小字号 + 数值 600 权重。
6. 状态映射集中成一个 `statusTone` 字典（订单、售后、商品各一份），禁止在模板里写 `v-if` 分支配色。
7. 禁用按钮必须用 `.is-disabled` + `aria-disabled` 并保留 `data-tip`，原生 `disabled` 会屏蔽 hover 事件导致 tooltip 失效。
8. 批量操作条用「全选联动」：`data-check-all` 控制 `data-row-check`，已选数量与按钮可用态由同一函数回填。
9. 趋势图落地可直接沿用生成逻辑（`viewBox 760×208`，柱宽 `min(26, step*0.52)`，Y 轴上限 16000），无需引入 ECharts。
10. 售后处理面板在 ≥1180px 用 `sticky` 常驻，窄屏改为列表下方整宽；抽屉形态可复用同一份组件。
11. 表单用 `form-grid` 两列 + `form-row` 整行，label 12.5px、hint 11px；保存按钮组固定在 `form-actions`。
12. 店铺封面建议限制 1200×480、Logo 1:1；未上传时用店铺首字占位（`.logo-preview`）。
13. 侧栏折叠交互：`.side.is-open` + `.mask.is-open` + `body.no-scroll`，关闭时三处状态必须一起复位。
14. 列表渲染注意转义（`Aolo.esc`），商品名与买家备注来自用户输入。
15. 所有 hover / active / disabled / focus-visible 状态在 `styles.css` 已给全，落地时不要退化成只有 hover 的默认样式。
