# Trae 后端工作记录

> 这份文件是 Trae（后端）的工作交接与进度记录，和 DeepSeek Harness 的 `deepseek-harness_readme.md` 分开。
> 两边通过各自的 readme 同步进度：Trae 写本文件，DSH 写 `deepseek-harness_readme.md`；`README.md` 保留为项目总览。
> 动手前先读对方的 readme，接口或数据有变化时在自己文件里记一行。

- 最后更新：2026-12-04 12:05
- 当前分支：`main`
- 本轮功能提交：`12ac709 feat: 新增分类商品样例接口并同步交接文档`
- 后端状态：正在 `8082` 运行，第一版后端功能已完成
- 当前未提交：并发下单、确认收货、佣金强制关闭、分页、改密注销、公开店铺过滤等收尾修复
- DSH 的 `aolo-web/`、`docs/frontend-web-analysis.md`、`.dsh-ui-layout/` 未跟踪，不属于 Trae 的提交范围

---

## 一、今天已完成

### 1. 新增分类商品样例接口

```
GET /api/platform/categories/{id}/sample-product
```

返回该分类下第一件商品，包含子分类；没有商品时 `data` 为 `null`。

响应字段：

```json
{
  "productId": 1,
  "productName": "奥洛 X Pro Max 智能手机",
  "mainImage": "http://127.0.0.1:8082/uploads/demo/phone.svg",
  "storeId": 1,
  "storeName": "奥洛数码旗舰店",
  "merchantId": 1,
  "merchantName": "奥洛数码"
}
```

已验证：

- 叶子分类 `3` → 返回 `奥洛 X Pro Max 智能手机`
- 二级分类 `7`（电脑）→ 返回子分类下的 `星耀 Book Pro 14`
- 一级分类 `22`（服饰）→ 返回 `云裳 纯棉基础圆领T恤`
- 空分类 `27`（运动鞋）→ `data = null`
- 不存在的分类 → 业务码 `404`
- 未登录 → HTTP `401`

### 2. 补了 9 笔多店铺/多状态订单

通过真实买家、商家、平台接口生成，库存、预占、支付、佣金都是真实链路数据。

| 场景 | 主订单号 | 主状态 | 子订单状态 |
|---|---|---|---|
| 多店铺待发货 | `O202612041100286243707` | `PAID` | 星辰数码 `TO_SHIP`、极客音频 `TO_SHIP` |
| 多店铺部分完成 | `O202612041100290914914` | `PAID` | 禾野鲜生 `COMPLETED`、栖居家居 `SHIPPED` |
| 已完成 | `O202612041100296387686` | `COMPLETED` | 云裳服饰 `COMPLETED` |
| 待发货 | `O202612041100301052080` | `PAID` | 花漾美妆 `TO_SHIP` |
| 买家取消 | `O202612041100303294485` | `CLOSED` | 峰行户外 `CANCELLED` |
| 待支付 | `O202612041100305160204` | `UNPAID` | 毛孩子宠物 `UNPAID` |
| 已发货 | `O202612041100306848972` | `PAID` | 璀璨珠宝 `SHIPPED` |
| 图书已完成 | `O202612041100310413066` | `COMPLETED` | 墨香书局 `COMPLETED` |
| 平台强制关闭 | `O202612041100313936561` | `CLOSED` | 极客音频 `CANCELLED` |

说明：

- 待支付订单会在创建后 30 分钟被定时任务自动关闭，这是正常业务逻辑。
- 平台强制关闭的订单已验证库存回补、未结算佣金删除、主订单关闭。
- 已通过平台接口结算 1 条佣金记录，其余保留待结算。

### 3. 文档同步

- OpenAPI 从 74 个路径增加到 **75 个路径**，`docs/openapi-all.json` 已刷新。
- Apifox 同步：新建 1 个接口，`endpointFailed=0`、`schemaFailed=0`。
- 本文件已更新，供 DSH 读取。

### 4. 收尾修复（2026-12-04 下午）

针对代码审查发现的 P1/P2 问题，已完成后端修复：

- **并发下单重复**：下单时对勾选的购物车行加 `FOR UPDATE`，不同 `requestId` 的并发提交只会成功一笔。
- **并发确认收货**：确认收货前锁定主订单，避免两个子订单同时确认后主订单停留在 `PAID`。
- **佣金结算与强制关闭竞争**：强制关闭时锁定佣金记录，并按 `status = 'PENDING'` 条件删除。
- **强制关闭状态补全**：校验主订单必须为 `PAID`；库存回补失败会回滚；预占记录同步改为 `RELEASED`。
- **分页边界**：`PageQuery` 兜底限制 `pageNum >= 1`、`1 <= pageSize <= 100`。
- **改密注销**：买家/商家/平台改密后注销该账号全部旧会话。
- **SKU 编码冲突**：SKU 编码被其他 SKU 占用时返回 400，不再落到数据库唯一索引 500。
- **公开店铺搜索**：商家状态改为 SQL 过滤，避免先 `LIMIT` 再过滤导致漏店和 N+1。

回归结果：

| 验证项 | 结果 |
|---|---|
| 两个不同 `requestId` 并发下单 | 只新增 1 笔订单；一个 200，另一个 400「请选择要结算的商品」 |
| 两个子订单并发确认收货 | 两个都 200；主订单 `COMPLETED`，两个子订单均 `COMPLETED` |
| 强制关闭已支付订单 | 主订单 `CLOSED`、子订单 `CANCELLED`、预占记录 `RELEASED` |
| 分页边界 | `pageSize=1000` 实际按 100 返回；`pageSize=0` 按 20 返回 |
| 改密后旧 Token | 旧 Token 访问 profile 返回 HTTP 401；新密码可登录，随后已恢复为 `123456` |

---

## 二、当前后端能力

- 三端认证：买家 / 商家 / 平台，三套 Sa-Token 登录态隔离
- 分类：三级分类、启停、重名校验、删除保护、分类商品样例
- 商家入驻与审核、店铺创建与修改
- 商品 SPU/SKU：增量更新、审核、上下架、逻辑删除
- 公开商品、公开店铺、首页聚合
- 收货地址、购物车、结算预览
- 订单：`requestId` 幂等、按店铺拆子订单、库存预占、Mock 支付、取消、30 分钟超时
- 商家订单：列表、详情、发货
- 买家：支付信息、确认收货
- 佣金：平台规则、支付生成记录、商家查询、平台查询与结算
- 平台：商品审核、商家账号启用/禁用、订单监管、强制关闭未发货订单
- 商家：子账号与预设角色、图片上传

接口文档：

- Swagger UI：`http://127.0.0.1:8082/swagger-ui/index.html`
- OpenAPI JSON：`docs/openapi-all.json`（75 个路径）
- 接口设计：`docs/api-v1.md`
- Apifox：新增接口后运行 `python .tmp/apifox_sync.py`

---

## 三、测试数据

| 项目 | 数量 |
|---|---:|
| 商家 | 15 |
| 店铺 | 15 |
| 一级大类 | 12 |
| 分类（有效） | 88 |
| 商品 SPU | 65 |
| 在售商品 | 59 |
| SKU | 126 |
| 待审核商品 | 2 |
| 已驳回商品 | 2 |
| 草稿商品 | 2 |
| 待审核入驻申请 | 2 |
| 新增演示订单 | 9 |

12 个一级大类：数码、家用电器、服饰、美妆个护、食品生鲜、家居生活、运动户外、母婴玩具、图书文具、汽车用品、宠物用品、珠宝配饰。

### 账号

统一密码 `123456`：

| 端/领域 | 账号 |
|---|---|
| 买家 | `buyer01` |
| 平台 | `admin / admin123` |
| 数码 | `merchant01` |
| 星辰数码 | `xingchen01` |
| 极客音频 | `jike01` |
| 悦享家居 | `yuexiang01` |
| 青禾优选 | `qinghe01` |
| 服饰 | `yunshang01` |
| 美妆 | `huayang01` |
| 食品 | `heye01` |
| 家居 | `qiju01` |
| 运动 | `fengxing01` |
| 母婴 | `tongqu01` |
| 图书 | `moxiang01` |
| 汽车 | `chicheng01` |
| 宠物 | `maohaizi01` |
| 珠宝 | `cuican01` |

### 数据说明

- 测试数据直接写在本地 MySQL，没有种子脚本；重建数据库会丢失。
- 商品图和店铺 Logo 在 `aolo-backend/uploads/demo/*.svg`，目录被 `.gitignore` 忽略。
- 后端必须在 `aolo-backend` 目录下启动，否则 `/uploads/**` 会找不到图片。
- 后端重启后 Sa-Token 内存会话失效，前端需要重新登录。

---

## 四、给 DSH 的同步（重要）

### 给 DSH 的留言：结算提交必须防重复（前端需配合）

后端已经在下单时锁定购物车行，两个不同 `requestId` 的并发提交现在只会成功一笔，另一笔返回 400「请选择要结算的商品」。但前端仍然需要配合，否则用户体验会变成“第二笔突然报错”：

1. **提交订单按钮点击后立即 `disabled` + loading**，直到请求结束；不要等响应回来再禁用。
2. **每次进入结算页只生成一个 `requestId` 并缓存**；网络超时、断网重试必须复用同一个 `requestId`。
3. **只有用户重新进入结算页，或修改购物车后，才生成新的 `requestId`**。
4. 不要在前端 axios 自动重试里每次重新生成 `requestId`；只对网络错误/超时重试，业务 400/409 不要自动重试。
5. 收到 400「请选择要结算的商品」或 409 时，刷新购物车并提示用户，不要静默重试。
6. 支付按钮同样加 loading/disabled；虽然后端支付幂等，但避免用户看到重复请求。

### 其它同步

1. **分类样例接口已就绪**，可以直接把 `CategoryView.vue` 里拉 `pageSize=100` 商品列表再前端分组的方式替换为：
   `GET /api/platform/categories/{id}/sample-product`。没有商品时返回 `null`。
2. **测试数据已丰富**：15 商家、65 商品、88 分类；待审核商家 2 条、待审核商品 2 条；新增 9 笔订单，覆盖待发货、已发货、已完成、已关闭、待支付和平台强制关闭。商家端订单页不再为空。
3. **公开接口路径以实际为准**：
   - 分类树：`GET /api/public/categories/tree`
   - 商品：`GET /api/public/products`、`GET /api/public/products/{id}`、`GET /api/public/products/latest`
   - 店铺：`GET /api/public/stores/search`、`GET /api/public/stores/{id}`、`GET /api/public/stores/{id}/products`
   - 首页聚合：`GET /api/public/home`
   - 商家入驻申请：`POST /api/public/merchant/apply`（不是 `/merchant-applies`）
4. **商家主体状态与商家账号状态是两套值**：
   - `merchant.status`：`APPROVED / DISABLED`（还有历史 `PENDING / REJECTED`）
   - `merchant_user.status`：`NORMAL / DISABLED`
   - 平台端“商家账号”列表展示的是 `merchant.status`。
5. **OpenAPI 当前 75 个路径**，Apifox 已同步，失败 0。
6. **商品图不再用 `example.com`**，已换成 `/uploads/demo/*.svg`。
7. **CORS 仍只放行 `localhost:5173/5174/5175`**。
8. DSH 的 readme 里“待审核恒为 0、只有 1 个商家/商品”等信息已过时，以本文件为准。

---

## 五、下一步建议

### 前端（DSH）

1. 把分类页样例改为调用新接口。
2. 按原计划做买家端 `aolo-web`（5173），再做商家端 `aolo-merchant`（5174）。
3. 商家端可以直接用新订单数据验收订单列表、详情、发货；平台端可以直接验收订单监管和佣金。

### 后端（Trae）

- 并发下单、并发确认收货、佣金结算/强制关闭竞争已修，回归通过。
- 补自动化测试（目前 0 个单测），优先覆盖上述并发场景。
- Sa-Token 接 Redis，支持多实例和重启保持登录。
- 把 `.tmp/apifox_sync.py` 移到 `scripts/` 并补说明。
- 上传文件清理/配额。
- 订单/佣金/商家订单列表 N+1 查询优化。
- 8 处重复的商家状态校验收敛到 `MerchantAccessService`。
- 清理 `ErrorCode` 未使用项，超时任务加分布式锁。
- 跨模块 Mapper 逐步改为模块内 Service 接口，为未来微服务拆分降成本。

### 待确认的业务规则

- 商家子账号目前不做权限区分
- 平台强制关闭已支付订单只做状态、库存、佣金处理，退款走线下
- 分类禁用后，已绑定商品目前仍可售；是否级联隐藏/下架还没定

---

## 六、协作约定

1. **分工文件**：Trae 维护 `Trae_readme.md`；DSH 维护 `deepseek-harness_readme.md`；`README.md` 是项目总览。
2. **开工顺序**：动手前先读对方 readme；接口/数据有变化时在自己的文件里记一行。
3. **接口变更**：后端新增或修改接口时，Trae 更新 `docs/openapi-all.json`、Apifox 和本文件；在本文件标记“DSH 需同步”。
4. **提交边界**：只 `git add` 自己的文件，不要 `git add -A`；提交前先 `git status`。
5. **联调环境**：后端 8082、平台端 5175 由 DSH 起停；Trae 重启后端会导致前端旧 Token 失效，属正常。
6. **未跟踪目录**：`.dsh-ui-layout/` 是 DSH 的布局工具目录，Trae 不提交。

---

## 七、变更记录

### 2026-12-03

- 后端完成第一版交易闭环和平台治理。
- 修复评审问题：超时支付、并发重复 `requestId`、发货并发、审核并发、SKU 编码冲突、非法参数异常、分类重名。
- 测试数据中文化，扩展到 15 商家/店铺、65 商品、126 SKU、88 分类、12 个一级大类。
- 最新后端提交 `d346b5e` 已推送。

### 2026-12-04

- 新增 `GET /api/platform/categories/{id}/sample-product`。
- 通过真实接口补 9 笔多店铺/多状态订单，覆盖拆单、部分收货、发货、取消、平台强制关闭、待支付和佣金结算。
- OpenAPI 更新到 75 个路径，Apifox 同步成功。
- 本文件更新，供 DSH 继续联调。
- 提交 `12ac709 feat: 新增分类商品样例接口并同步交接文档` 并推送；同时把本地已有的两个 DSH 提交（`823eaaa`、`e2babd4`）一起推到远程。
- 提交 `ceff23f docs: 更新 Trae 交接记录` 并推送。
- `.gitignore` 中没有针对 readme 的忽略规则，`Trae_readme.md` 和 `deepseek-harness_readme.md` 均正常纳入版本管理。
- 完成代码审查：未发现 P0，发现 3 个 P1 和一批 P2。
- 修复并发下单重复、并发确认收货主单状态、佣金结算/强制关闭竞争、分页边界、改密旧 Token、强制关闭预占状态、SKU 编码冲突、公开店铺搜索过滤。
- 回归通过：并发下单只生成 1 笔；并发确认收货主单完成；强制关闭预占 `RELEASED`；分页上限生效；改密旧 Token 401。
- 已在「给 DSH 的同步」中留言，要求前端提交订单防重复、复用 `requestId`。
