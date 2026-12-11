# Aolo 买家端 V3.2 · 设计样板与实施说明（给 DSH）

> 样板入口：`design/buyer-v32/index.html`（离线可打开）。
> 目标：把买家端从“后台感”改成“商城感”，保留暖米色 + 柿子橙品牌基因，首屏突出商品推荐流。

## 1. 设计方向

- 风格：warm editorial retail（暖色画册感买手店）
- 关键词：温暖、克制、有品质感、大图、大标题、留白
- 结构变化：
  - 移除全局左侧导航栏与左下角个人中心
  - 顶部主导航 + 搜索 + 购物车 + 右上角头像菜单
  - 顶栏新增「全部分类」大菜单：悬停/点击展开 12 个一级分类、右侧显示二级分组与三级词条（参考 Mall4j/淘宝）
  - 分类只出现在顶栏大菜单、首页分类看板、商品列表筛选与移动端抽屉
  - 移动端：抽屉导航 + 底部 Tabbar
  - 首页：Hero（左侧常驻分类栏 + 主文案 + 主推视觉）→ 分类专区（4 张分类 Banner）→ 秒杀 → 推荐流 → 精选店铺 → 编辑横幅
  - 平台价值条已按用户要求删除；保障信息保留在顶部公告、Hero 辅助文案与商品详情服务承诺中
  - Hero 不再放悬浮小商品卡，改为“36 家精选店铺 / 432 件在售”数据卡，避免和主图抢注意力

## 2. Design Tokens

```css
--primary: #e35d2f;        /* 柿子橙 */
--primary-hover: #c94e24;
--primary-soft: #fbeae1;
--primary-deep: #a93e1b;
--ink: #221f1b;            /* 墨色正文 */
--sub: #6f6a62;
--muted: #9c968c;
--bg: #f6f2eb;             /* 暖米色背景 */
--surface: #ffffff;
--surface-warm: #fbf7f1;
--border: #e7dfd3;
--border-strong: #d8cdbd;
--success: #3e7c59;
--warning: #b7791f;
--danger: #c0392b;
--gold: #c8a24a;           /* 秒杀/会员点缀 */
--radius-sm: 10px; --radius: 16px; --radius-lg: 24px;
--shadow-sm: 0 1px 2px rgba(34,31,27,.05);
--shadow-md: 0 10px 30px rgba(34,31,27,.08);
--shadow-lg: 0 24px 60px rgba(34,31,27,.14);
--font-display: "Source Han Serif SC", "Noto Serif SC", Georgia, "Times New Roman", serif;
--font-sans: "PingFang SC", "Microsoft YaHei", "Noto Sans SC", sans-serif;
```

- 字号：12 / 13 / 14 / 16 / 20 / 24 / 32 / 40 / 52
- 间距：4px 基准（4/8/12/16/20/24/32/40/56/80）
- 内容宽度：1240px；Header 72px（移动端 60px）
- 图标：Lucide 线性图标，16/20/24，stroke 1.7，跟随 currentColor
- 动画：首屏/卡片 `fadeUp 520ms` 分级出现；hover 抬升 2~3px；不做浮夸动效

## 3. 页面与现有文件映射

| 原型 | 现有文件 | 改造要点 |
|---|---|---|
| `index.html` | `aolo-web/src/views/home/HomeView.vue` | Hero（左侧常驻分类栏，悬停浮出二三级 + 主推视觉）、价值条、分类专区（4 张分类 Banner）、秒杀、推荐流（分类过滤）、精选店铺、编辑横幅 |
| `products.html` | `views/product/ProductListView.vue` | 左侧筛选卡（分类图标+数量、价格区间、仅看包邮/有货）、排序、搜索词回显、分页、空态、复用商品卡 |
| `product.html` | `views/product/ProductDetailView.vue` | 画廊、价格/优惠、服务承诺、规格、数量、加购/购买/收藏、店铺卡、评价摘要、详情/参数/评价 tabs、看了又看、移动端吸底 |
| `orders.html` | `views/order/OrderListView.vue` | 单一订单状态、商品行、金额、操作、状态 tabs、空态；删除重复状态与小计 |
| `after-sales.html` | `views/after-sales/AfterSaleListView.vue` | 商品缩略图/名称/规格×数量、订单/子订单号、金额、状态 tabs、空态 |
| `profile.html` | `views/member/ProfileView.vue` | 用户卡、订单四宫格、资产入口、最近订单、账户设置 |
| 顶栏/页脚/抽屉 | `src/layouts/ShopLayout.vue` | 全局唯一 Layout；顶部公告 + 导航 + 「全部分类」大菜单 + 搜索 + 购物车 + 头像菜单；移动端抽屉 + Tabbar |

- 设计 token 建议落到 `aolo-web/src/styles/tokens.css`（或 `src/assets/theme.css`）并全局引入。
- 分类/商品/订单/售后数据继续走现有真实 API，原型里的 `mock.js` / `api.js` 仅用于展示取数位置与字段形状，不进入生产代码。

## 4. 组件规范

- 按钮：`btn-primary` 橙底白字；`btn-secondary` 白底描边；`btn-dark` 墨色；`btn-sm` 34px；`btn-lg` 52px；hover 变深，active 下沉 1px。
- 卡片：白底、20px 圆角、1px 边框；hover 抬升 + `--shadow-md`；商品图统一 1:1 或 4:5，`object-fit: contain`（白底商品图）。
- 分类大菜单：顶栏「全部分类」按钮（墨底 pill）；悬停/点击展开 900px 面板，左侧 12 个一级分类（图标 + 名称 + 在售数），右侧显示当前一级的二级分组与三级词条；切换一级即时更新右侧；移动端不展示，使用抽屉分类。
- 分类看板：Hero 左侧常驻分类卡，12 个一级分类（图标 + 名称 + 箭头）；悬停一级时右侧浮出该分类的二级分组 + 三级词条 + 「查看全部」；移动端隐藏，使用抽屉与顶栏大菜单。
- 分类专区：Hero 下方 4 张分类 Banner（数码上新/家居焕新/美妆礼遇/食品尝鲜），左侧文案 + 右侧商品图，浅色渐变底；移动端 2 列。
- 商品筛选卡：左侧 sticky 白卡，分类列表带图标与在售数（选中橙底），价格区间输入 + 应用，服务筛选（仅看包邮/有货）；移动端折叠为「筛选」按钮 + 横向分类 chips。
- 标签：包邮/秒杀/平台审核用 `tag`（11px，浅橙底）；订单/售后状态用 `pill`，一单只展示一个订单级状态。
- 分类 chip：默认白底描边，选中墨底白字；移动端横向滚动。
- 空态：图标 + 主文案 + 辅助文案 + 主行动按钮（统一 `.empty`）。
- 加载：商品卡/订单卡使用骨架屏（`.skeleton-*`）。
- 头像菜单：个人中心 / 我的订单 / 退款售后 / 优惠券 / 退出登录。
- 购物车：右上角图标打开右侧抽屉（桌面 420px，移动端 92vw），支持数量增减与合计。

## 5. 响应式

- ≥1024：完整顶栏、4 列商品、详情双栏
- 768~1023：3 列商品、隐藏顶部搜索与用户名、详情单栏
- ≤900：抽屉导航 + 底部 Tabbar；商品 2 列；详情移动端吸底操作栏
- ≤680：Hero 单列、分类 4 列、间距收紧、卡片信息精简
- 断点自检：375 / 390 / 768 / 1440 均无横向溢出

## 6. DSH 实施任务（详见 `deepseek-harness_readme.md` 与 `Trae_readme.md`）

1. `T-1210-18` App Shell + 设计 token（含移动端抽屉/Tabbar、头像菜单、购物车抽屉）
2. `T-1210-19` 首页重构（Hero、价值条、分类、秒杀、推荐流、店铺、编辑横幅）
3. `T-1210-20` 商品列表 + 商品详情重构
4. `T-1210-21` 订单 + 售后重构（订单状态去重、售后商品展示）
5. `T-1210-22` 个人中心重构
6. `T-1210-23` 现有 P0 修复（评价角标口径、默认地址操作、收藏快捷操作）
7. `T-1210-24` 视觉回归与构建（375/390/1440 截图、空态、`npm run build`）

## 7. 验收口径

- 所有买家端路由共享同一个 `ShopLayout`，页面内不得再出现侧栏或第二套导航。
- 顶栏「全部分类」悬停/点击可展开一级 + 二级 + 三级，切换一级即时刷新右侧；首页 Hero 左侧分类栏悬停可浮出二三级。
- 首页 Hero 下方有 4 张分类专区 Banner，点击进入对应分类。
- 首页首屏能明确回答“卖什么、凭什么信、下一件买什么”；推荐流在首屏后第一屏可见。
- 商品列表左筛选卡有分类图标、在售数、价格区间与服务筛选；移动端可折叠。
- 商品卡图片比例、卡高、价格基线一致；不再出现网格错落。
- 订单卡只出现一个订单级状态；售后列表无需点开即可识别商品。
- 加载/空态/错误态齐全；hover/active/disabled 状态齐全。
- `aolo-web` 构建通过；375/390/1440 无横向溢出；核心路径（首页→分类/列表→详情→加购→订单→售后）可走通。
