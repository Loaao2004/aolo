# T-1216 体验打磨设计（SLA 阈值配置化 / 通知实时推送 / 平台 Tabbar）

> 2026-12-16。后端实现：Trae；平台端：WB；商家端 / 买家端：DSH。
> 权威接口以 `docs/openapi-all.json` 为准（已含 sla-config 两个路径）；任务看板见 `Trae_readme.md §五`。

## 1. T-1216-01 售后 SLA 阈值配置化 + 三端口径统一

### 1.1 数据与权限
- 表 `after_sale_sla_config`（单行 id=1：`warn_hours` / `overdue_hours` / `update_by` / `update_time`），默认 24/48。DDL + 默认行 + 权限：`db/v3_sla_config.sql`（已加入 `docker/mysql-init/01-schema.sh`）。
- 权限点 `platform:after-sale:sla-config`（BUTTON 菜单 `after-sale-sla-config`，授 `SUPER_ADMIN`、`PLATFORM_ADMIN`；`PLATFORM_AUDITOR` 只读）。
- 运行时：`AfterSaleSlaConfigService` 内存缓存（启动加载、PUT 后刷新）；`AfterSaleService.applySla` 与 `AfterSaleTimeoutTask.scanSla` 同源，改阈值后下一请求 / 下一轮任务即生效，无需重启。表缺失/读取失败回退默认 24/48。

### 1.2 接口
1. `GET /api/platform/after-sales/sla-config`（权限 `platform:after-sale:view`）
   ```json
   {"code":200,"msg":"success","data":{"warnHours":24,"overdueHours":48,"updateBy":1,"updateTime":"2026-12-16T12:00:00"}}
   ```
2. `PUT /api/platform/after-sales/sla-config`（权限 `platform:after-sale:sla-config`）
   body `{"warnHours":12,"overdueHours":36}`；约束：`warnHours` 1~720、`overdueHours` 2~720、`overdueHours > warnHours`，违规 `code=400`。返回同 GET VO（`updateBy` = 当前平台账号 ID）。
3. `GET /api/merchant/after-sales/sla-config`（商家登录即可）：同 VO，只读。

### 1.3 SLA 语义
- 仅 `PENDING_MERCHANT` / `PLATFORM_PENDING` 计算 `pendingHours`（小时，1 位小数）与 `slaLevel`：`>= overdueHours` → `OVERDUE`；`>= warnHours` → `WARN`；否则 `NORMAL`。其他状态 `pendingHours=null`、`slaLevel=NORMAL`。
- 催办（`AfterSaleTimeoutTask`，60s 一轮）：达到 `warnHours` 发 WARN（`AFTER_SALE_SLA`，标题「售后待处理提醒 / 售后待裁决提醒」）；达到 `overdueHours` 发 OVERDUE（标题「售后处理已超 {overdueHours} 小时 / 售后裁决已超 {overdueHours} 小时」）；正文含阈值小时数；dedupe 键仍为 `sla:{afterSaleNo}:{status}:{WARN|OVERDUE}`（同级别只提醒一次）。
- 不变：商家 7 天未处理自动同意（`app.after-sale.auto-approve-days`）是独立规则，仍按 `createTime` 7 天。

### 1.4 前端改造
**平台端（WB，`aolo-platform`）**
- `api/after-sales.ts`：新增 `getSlaConfig()`、`updateSlaConfig(body)` 与 `AfterSaleSlaConfig` 类型。
- `views/after-sales/AfterSaleListView.vue`：页头说明「超时 24 小时未裁决…」改数据驱动（`warnHours` / `overdueHours`）；`waitInfo()` 本地兜底 `hours > 24` 改 `hours >= warnHours`；page-head-actions 增「SLA 阈值」按钮 + 弹窗（两个 number 输入，前端校验 1~720 且 overdue>warn，保存调 PUT，成功 toast 并刷新配置/列表；无 `platform:after-sale:sla-config` 权限时 `.is-disabled` + `aria-disabled="true"` + `data-tip` 且点击无效，与结算页一致）。
- 角色权限矩阵自动出现「售后SLA阈值配置」按钮项（无需改 RolesView）。

**商家端（DSH，`aolo-merchant`）**
- `api/after-sales.ts`：`AfterSaleListItem` 补 `pendingHours?: number|null; slaLevel?: string|null; latestStatusTime?: string|null`；可加 `getSlaConfig()`。
- `views/after-sales/AfterSaleListView.vue`：售后卡片用后端 `pendingHours` / `slaLevel` 展示等待时长与级别（`WARN` 橙 / `OVERDUE` 红）；删除本地 `deadlineMs = 7 天` 当 SLA 口径的倒计时；规则弹窗「超过 7 天未响应自动同意」保留。

### 1.5 验收
- 后端：`.tmp/t1216-backend-verify.mjs` 通过（默认 24/48、400 校验、12/36 联动、500/600 全 NORMAL、1/2 全 OVERDUE、恢复、审核员 GET 200 / PUT 403）。
- 平台端：390/1440 文案随阈值变化；审核员按钮禁用；管理员改阈值后刷新列表级别变化；build ✓、0 console。
- 商家端：待处理卡片级别与平台一致；build ✓、0 console。

## 2. T-1216-02 通知实时推送 + 买家端通知中心

### 2.1 协议
- 端点：`ws(s)://<当前站点>/api/ws/notify?token=<Sa-Token>`（同源走 `/api/` 反代；Nginx 已加 `location /api/ws/` upgrade + 3600s；三端 Vite `/api/ws` 代理到 `ws://127.0.0.1:8083`）。
  > **方案 B（12-16）起**：该端点由独立部署的 `aolo-notify-service`（8083）提供，Nginx `/api/ws/` → `notify:8083`（WS 升级由 Nginx 直通，不经网关）；单体在通知落库事务提交后把载荷发布到 Redis 频道 `aolo:notify:push`，notify 订阅后下发。**方案 B 完成版（12-16 下午）**：三端通知 REST（`GET /api/{member|merchant|platform}/notifications`、`unread-count`、`/{id}/read`、`/read-all`）也由 notify 提供，其余 REST 统一经独立网关 `aolo-gateway`（8080）；**对外 URL、鉴权、响应字段与消息协议不变**；直连环境（无 Nginx）需用 `AOLO_WS_BASE_URL` 指向 notify。详见 `docs/plan-b-microservices.md`。
- 握手鉴权：token 依次按 `memberStpLogic` / `merchantStpLogic` / `platformStpLogic` 校验；商家需账号启用并按 `merchantId` 归到商家共享收件箱；无效 / 无 token → 服务端 `close(4401)`。
- 收件箱 key：`MEMBER:{memberId}`、`MERCHANT:{merchantId}`、`PLATFORM:{platformUserId}`。
- 服务端推送（仅新建通知且 dedupe 未命中时）：
  ```json
  {"type":"notification","unreadCount":3,"notification":{"id":123,"receiverType":"MERCHANT","receiverId":1,"type":"WITHDRAW_REJECTED","title":"…","content":"…","bizType":"WITHDRAWAL","bizNo":"WD…","readFlag":false,"createTime":"2026-12-16T12:00:00"}}
  ```
  `notification` 字段与 `GET /api/{member|merchant|platform}/notifications` 列表项一致；`unreadCount` 与 `GET .../unread-count` 同值。
- 心跳：客户端每 ~25s 发 `{"type":"ping"}`，服务端回 `{"type":"pong"}`。
- 触发：`NotificationService.create` 落库成功后发布事件，`@TransactionalEventListener(AFTER_COMMIT, fallbackExecution=true)` 推送（事务内调用方等提交后收到；无事务立即推）。
- 已读 / 全部已读不推送，调用接口成功后前端本地更新未读。

### 2.2 前端接入
通用规则（三端）：
- 建连：`new WebSocket(`${location.protocol === 'https:' ? 'wss' : 'ws'}://${location.host}/api/ws/notify?token=${encodeURIComponent(token)}`)`。
- 收到 `type === 'notification'`：用 `unreadCount` 更新角标；`notification` 插入/刷新最近列表（按 id 去重）；在通知页则刷新列表。
- 重连：非主动登出关闭 → 指数退避 1s/2s/4s/8s/16s/30s；`code === 4401` 停止重连（登录态失效）。
- 降级：WS 未连接期间保留 60s 轮询兜底；登出 / 切账号关闭连接并重置状态。

**平台端（WB）** `layouts/BasicLayout.vue`：保留 `unreadTimer` 兜底；新增 WS（token 取 `utils/token.ts`），收到消息更新 `unreadCount` 并刷新 `notifications` 最近 8 条；登出关闭。
**商家端（DSH）** `stores/notifications.ts`：`startPolling` 改为「WS + 60s 轮询兜底」；收到消息更新 `unread` / `recent`；`stopPolling` / `reset` 关闭连接。
**买家端（DSH）** 新建：
- `aolo-web/src/api/notifications.ts`：`getNotifications({unreadOnly,pageNum,pageSize})`、`getUnreadCount()`、`markRead(id)`、`readAll()`（`/api/member/notifications*`）。
- `aolo-web/src/stores/notifications.ts`：unread + 最近列表 + WS / 轮询兜底（未登录不连接、不轮询）。
- `ShopLayout.vue`：桌面与移动端铃铛入口 + 未读角标（0 隐藏、>99 显示 `99+`）。
- 路由 `/notifications` 通知中心页：全部 / 未读 tab、分页或加载更多、单条点击标记已读并跳转（`bizType === 'AFTER_SALE'` → 对应售后/订单页，`bizNo` 为售后单号；其他留在列表或订单页）、「全部已读」。
- 买家通知类型由后端写入：`AFTER_SALE_AUDIT`、`AFTER_SALE_ARBITRATE`。

### 2.3 验收
- 后端：WS 无 / 错 token close 4401；三端 token `ping/pong`；商家提现申请 → 平台 WS 收到 `WITHDRAW_APPLY` 且 `unreadCount` 与 REST 一致；驳回 → 商家 WS 收到 `WITHDRAW_REJECTED`（`.tmp/t1216-backend-verify.mjs`）。
- 前端：三端实收推送角标 +1、通知列表出现新条目；断网 / 关闭 WS 后轮询兜底；重连成功；登出不再重连；0 console 错误；买家端 390 / 1440 无溢出。

## 3. T-1216-03 平台端 Tabbar 57→56px（P3）
- `aolo-platform/src/layouts/BasicLayout.vue`：`.tabbar` 增加 `height: 56px;`；`.tabbar-item` `height: 56px` → `55px`（对齐商家端 `.tabbar{height:56px}` + `.tab{height:55px}`）。
- 复跑 `.tmp/pw/t1215-07-*.mjs` + 截图核对 390 / 768 下 Tabbar `offsetHeight === 56`。

## 4. 环境与验证记录（12-16）
- Docker 全栈用 12-15 旧镜像 `up -d` 恢复（8082 / 5173 / 5174 / 5175 均 200，数据未动）。
- 后端：`mvn -q -DskipTests package` ✓；本地 18082 实例验证 `.tmp/t1216-backend-verify.mjs` 11/11；只读 API 回归 38/38；本地库测试后已用备份恢复（保留 `after_sale_sla_config`）；Docker 库已执行 `db/v3_sla_config.sql`（未重建镜像）。
- 待用户「可以了」后：`docker compose up -d --build`（backend + 三端，Nginx/Vite 配置随镜像生效）→ 真栈回归（`run.mjs` 38、`funds.mjs` 14、WS 三端、买家通知中心）。
