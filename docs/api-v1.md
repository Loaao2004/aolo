# Aolo 电商平台 V1 接口文档

- 版本：v1.0
- 数据库：`aolo`
- 后端工程：`aolo-backend`
- OpenAPI 管理：SpringDoc + Swagger UI
- 说明：本文档按页面和端整理，作为后端 Controller、DTO、VO 以及前端 API 封装的实现依据。
- **文档定位（2026-12-16 更新）**：本文档为 **V1 基线接口文档**，不再覆盖 V2.x 之后的全部接口。新增接口与契约以以下为准：
  - 全量 OpenAPI：`docs/openapi-all.json`（权威，Swagger UI `http://127.0.0.1:8082/swagger-ui/index.html`）
  - 专题设计：`docs/t1215-funds-design.md`（资金域：结算/提现/通知）、`docs/t1216-ux-design.md`（售后 SLA 阈值配置、通知 WebSocket 协议）、`docs/perf-report.md`（压测/安全基线）

---

## 1. 通用规范

### 1.1 本地端口约定

| 服务 | 端口 |
|---|---:|
| 后端 API | 8082 |
| 买家端 `aolo-web` | 5173 |
| 商家端 `aolo-merchant` | 5174 |
| 平台端 `aolo-platform` | 5175 |
| MySQL | 3306 |
| Redis | 6379 |

端口可在各项目 `.env` 和 `application-dev.yml` 中调整。

### 1.2 请求前缀

| 前缀 | 说明 |
|---|---|
| `/api/public/**` | 无需登录：首页、商品、分类、店铺、商家入驻申请 |
| `/api/member/**` | 买家登录后 |
| `/api/merchant/**` | 商家登录后 |
| `/api/platform/**` | 平台员工登录后 |

### 1.3 认证

请求头：

```
Authorization: Bearer <token>
```

三套 Token 互不通用：

| 端 | Token |
|---|---|
| 买家 | `member-token` |
| 商家 | `merchant-token` |
| 平台 | `platform-token` |

### 1.4 统一响应

```json
{
  "code": 200,
  "msg": "success",
  "data": {}
}
```

分页响应：

```json
{
  "code": 200,
  "msg": "success",
  "data": {
    "pageNum": 1,
    "pageSize": 20,
    "total": 100,
    "list": []
  }
}
```

### 1.5 数据类型约定

| 类型 | 约定 |
|---|---|
| ID | Long，自增主键 |
| 金额 | 字符串，两位小数，如 `"2999.00"` |
| 时间 | `yyyy-MM-dd HH:mm:ss` |
| 分页 | `pageNum` 默认 1，`pageSize` 默认 20，最大 100 |
| 排序 | `latest`、`priceAsc`、`priceDesc` |

### 1.6 错误码

| code | 含义 |
|---|---|
| 200 | 成功 |
| 400 | 参数错误 |
| 401 | 未登录或 Token 失效 |
| 403 | 无权限 |
| 404 | 资源不存在 |
| 409 | 业务冲突 |
| 500 | 服务端异常 |
| 1001 | 库存不足 |
| 1002 | 商品已下架 |
| 1003 | 订单状态不允许该操作 |
| 1004 | 重复提交 |
| 1005 | 提交令牌无效或已过期 |
| 1006 | 提交令牌正在处理中 |
| 1007 | 商家尚未创建店铺 |
| 1008 | 店铺不存在或已关闭 |

### 1.7 OpenAPI 分组

```yaml
springdoc:
  group-configs:
    - group: public
      paths-to-match: /api/public/**
    - group: member
      paths-to-match: /api/member/**
    - group: merchant
      paths-to-match: /api/merchant/**
    - group: platform
      paths-to-match: /api/platform/**
```

Swagger UI：`/swagger-ui/index.html`

OpenAPI JSON：

```
/v3/api-docs/public
/v3/api-docs/member
/v3/api-docs/merchant
/v3/api-docs/platform
```

---

## 2. 认证接口

### 2.1 买家

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/member/auth/register` | `MemberRegisterDTO` | `{ memberId }` |
| POST | `/api/member/auth/login` | `{ username, password }` | `{ token, member }` |
| POST | `/api/member/auth/logout` | — | 空 |
| GET | `/api/member/profile` | — | `MemberVO` |
| PUT | `/api/member/profile` | `{ nickname, avatar }` | 空 |
| PUT | `/api/member/password` | `{ oldPassword, newPassword }` | 空 |

`MemberRegisterDTO`：

```json
{
  "username": "buyer01",
  "password": "123456",
  "confirmPassword": "123456",
  "nickname": "小明"
}
```

### 2.2 商家

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/merchant/auth/login` | `{ username, password }` | `{ token, merchantUser, merchantId, roleKey, hasStore }` |
| POST | `/api/merchant/auth/logout` | — | 空 |
| GET | `/api/merchant/profile` | — | `MerchantUserVO` |
| PUT | `/api/merchant/password` | `{ oldPassword, newPassword }` | 空 |

`hasStore = false` 时，前端弹出“创建店铺 / 稍后再说”弹窗；商品、订单接口后端会返回 `1007`。

### 2.3 平台

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/platform/auth/login` | `{ username, password }` | `{ token, platformUser, roleKey }` |
| POST | `/api/platform/auth/logout` | — | 空 |
| GET | `/api/platform/profile` | — | `PlatformUserVO` |
| PUT | `/api/platform/password` | `{ oldPassword, newPassword }` | 空 |

开发环境启动时自动创建平台超级管理员种子账号：`admin / admin123`（仅 `dev` 环境、且 `platform_user` 表为空时创建）。第一版不做平台账号管理页面。

### 2.4 商家入驻申请

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/public/merchant/apply` | `MerchantApplyDTO` | `{ applyNo, status }` |

`MerchantApplyDTO`：

```json
{
  "merchantName": "Aolo 数码专营店",
  "contactName": "张三",
  "contactPhone": "13800000000",
  "username": "merchant01",
  "password": "123456",
  "licenseNo": "91330000XXXXXXXX",
  "licenseImage": "https://..."
}
```

流程：

```
提交申请 → PENDING
平台审核通过 → 创建 merchant、merchant_user（MERCHANT_ADMIN）
             → 不创建 store
商家登录 → hasStore=false → 可稍后创建店铺
```

---

## 3. 公共 / 买家浏览接口

### 3.1 首页

| 方法 | 路径 | 参数 | 响应 |
|---|---|---|---|
| GET | `/api/public/home` | — | `{ banners, categoryTree, latestProducts }` |
| GET | `/api/public/categories/tree` | — | 三级分类树 |

`banners` 第一版来自前端静态配置或空数组，后续接 Banner 管理。

### 3.2 商品列表 / 搜索

| 方法 | 路径 | 参数 | 响应 |
|---|---|---|---|
| GET | `/api/public/products` | `keyword`、`categoryId`、`minPrice`、`maxPrice`、`sort`、`pageNum`、`pageSize` | `PageResult<ProductCardVO>` |
| GET | `/api/public/products/{id}` | — | `ProductDetailVO` |
| GET | `/api/public/stores/search` | `keyword`、`limit` | `StoreVO[]` |
| GET | `/api/public/stores/{id}` | — | `StoreVO` |
| GET | `/api/public/stores/{id}/products` | `sort`、`pageNum`、`pageSize` | `PageResult<ProductCardVO>` |

搜索规则：

- `keyword` 同时匹配商品名称、副标题、店铺名称
- `categoryId` 可以是一级、二级、三级，后端按 `category.path` 包含所有子孙分类
- 只返回 `audit_status=APPROVED`、`sale_status=ON_SALE`、店铺正常的商品
- `sort=latest` 按 `on_sale_time` 倒序；`priceAsc` / `priceDesc` 按最低价排序

### 3.3 商品卡片 `ProductCardVO`

```json
{
  "id": 1,
  "name": "Aolo 智能手机",
  "subtitle": "8 核处理器",
  "mainImage": "https://...",
  "minPrice": "2999.00",
  "maxPrice": "3999.00",
  "storeId": 10,
  "storeName": "Aolo 数码专营店",
  "onSaleTime": "2026-12-03 10:00:00"
}
```

### 3.4 商品详情 `ProductDetailVO`

```json
{
  "id": 1,
  "name": "Aolo 智能手机",
  "subtitle": "8 核处理器",
  "mainImage": "https://...",
  "detailHtml": "<p>商品详情</p>",
  "categoryId": 100,
  "categoryPath": "数码 / 手机 / 智能手机",
  "store": {
    "id": 10,
    "storeName": "Aolo 数码专营店",
    "logo": "https://...",
    "description": "主营数码产品"
  },
  "images": [
    { "url": "https://...", "sort": 0 }
  ],
  "skus": [
    {
      "id": 1001,
      "skuCode": "BLACK-256",
      "specText": "黑色 / 256G",
      "specJson": { "颜色": "黑色", "内存": "256G" },
      "price": "2999.00",
      "stock": 100,
      "availableStock": 98
    }
  ]
}
```

`availableStock = stock - locked_stock`。

---

## 4. 买家接口

### 4.1 购物车

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| GET | `/api/member/cart` | — | `CartGroupVO[]` |
| POST | `/api/member/cart` | `{ skuId, quantity }` | `CartItemVO` |
| PUT | `/api/member/cart/{id}` | `{ quantity, checked }` | 空 |
| PUT | `/api/member/cart/check-all` | `{ checked }` | 空 |
| DELETE | `/api/member/cart/{id}` | — | 空 |
| DELETE | `/api/member/cart/batch` | `{ ids }` | 空 |
| GET | `/api/member/cart/count` | — | `{ count }` |

“立即购买”流程：调用 `POST /api/member/cart` 加入购物车，然后跳转购物车并勾选该商品，不单独建接口。

`CartGroupVO`：

```json
[
  {
    "storeId": 10,
    "storeName": "Aolo 数码专营店",
    "items": [
      {
        "id": 1,
        "skuId": 1001,
        "productId": 1,
        "productName": "Aolo 智能手机",
        "image": "https://...",
        "specText": "黑色 / 256G",
        "price": "2999.00",
        "quantity": 2,
        "stock": 100,
        "checked": true,
        "valid": true
      }
    ]
  }
]
```

### 4.2 收货地址

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| GET | `/api/member/addresses` | — | `AddressVO[]` |
| POST | `/api/member/addresses` | `AddressDTO` | `AddressVO` |
| PUT | `/api/member/addresses/{id}` | `AddressDTO` | 空 |
| DELETE | `/api/member/addresses/{id}` | — | 空 |
| PUT | `/api/member/addresses/{id}/default` | — | 空 |

`AddressDTO`：

```json
{
  "receiver": "张三",
  "phone": "13800000000",
  "province": "浙江省",
  "city": "杭州市",
  "district": "西湖区",
  "detail": "文三路 100 号",
  "isDefault": true
}
```

### 4.3 结算预览

| 方法 | 路径 | 参数 | 响应 |
|---|---|---|---|
| GET | `/api/member/checkout/preview` | `cartItemIds` | `CheckoutPreviewVO` |

`cartItemIds` 使用逗号分隔，例如 `1,2,3`。

`CheckoutPreviewVO`：

```json
{
  "groups": [
    {
      "storeId": 10,
      "storeName": "Aolo 数码专营店",
      "items": [],
      "totalAmount": "2999.00",
      "shippingFee": "0.00",
      "payAmount": "2999.00"
    }
  ],
  "totalAmount": "2999.00",
  "shippingFee": "0.00",
  "payAmount": "2999.00",
  "defaultAddressId": 1,
  "addresses": []
}
```

### 4.4 下单令牌

| 方法 | 路径 | 响应 |
|---|---|---|
| GET | `/api/member/orders/submit-token` | `{ token, expireSeconds }` |

Redis：

```
key:   aolo:order:submit:{memberId}:{token}
value: UNUSED / PROCESSING
TTL:   600 秒
```

### 4.5 创建订单

| 方法 | 路径 | 请求头 | 请求体 | 响应 |
|---|---|---|---|---|
| POST | `/api/member/orders` | `X-Submit-Token` | `OrderSubmitDTO` | `{ orderNo, payAmount, expireTime }` |

`OrderSubmitDTO`：

```json
{
  "addressId": 1,
  "cartItemIds": [1, 2],
  "remark": "请尽快发货"
}
```

流程：

```
校验令牌 → 校验地址/商品/库存
→ 创建 order_main、order_sub、order_item
→ 插入 stock_reservation，locked_stock 增加
→ 清空已下单购物车项
→ 返回主订单号和应付金额
```

### 4.6 我的订单

| 方法 | 路径 | 参数 | 响应 |
|---|---|---|---|
| GET | `/api/member/orders` | `status`、`pageNum`、`pageSize` | `PageResult<OrderCardVO>` |
| GET | `/api/member/orders/{orderNo}` | — | `OrderDetailVO` |
| POST | `/api/member/orders/{orderNo}/cancel` | — | 空 |
| POST | `/api/member/orders/{orderNo}/subs/{subOrderNo}/confirm` | — | 空 |

主订单状态：

```
UNPAID / PAID / COMPLETED / CLOSED
```

子订单状态：

```
UNPAID / TO_SHIP / SHIPPED / COMPLETED / CANCELLED
```

### 4.7 Mock 支付

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| GET | `/api/member/payments/{orderNo}` | — | `PaymentInfoVO` |
| POST | `/api/member/payments/{orderNo}/mock-success` | — | `{ status, payTime }` |
| POST | `/api/member/payments/{orderNo}/mock-cancel` | — | 空 |

`PaymentInfoVO`：

```json
{
  "orderNo": "20261203153000123456",
  "amount": "2999.00",
  "expireTime": "2026-12-03 16:00:00",
  "status": "UNPAID",
  "channels": [
    { "code": "MOCK", "name": "模拟支付", "enabled": true },
    { "code": "ALIPAY", "name": "支付宝", "enabled": false },
    { "code": "WECHAT", "name": "微信支付", "enabled": false }
  ]
}
```

Mock 支付成功时，后端需要在一个事务中：

1. `payment` 标记 `PAID`
2. `order_main` 标记 `PAID`
3. 所有 `order_sub` 标记 `TO_SHIP`
4. `stock_reservation` 从 `LOCKED` 改为 `DEDUCTED`
5. `product_sku.stock` 和 `locked_stock` 同时扣减
6. 写入 `commission_record`

---

## 5. 商家接口

### 5.1 店铺

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| GET | `/api/merchant/store` | — | `StoreVO` 或 `null` |
| POST | `/api/merchant/store` | `StoreCreateDTO` | `StoreVO` |
| PUT | `/api/merchant/store` | `StoreUpdateDTO` | 空 |

`StoreCreateDTO`：

```json
{
  "storeName": "Aolo 数码专营店",
  "logo": "https://...",
  "description": "主营数码产品"
}
```

规则：

- 只有 `MERCHANT_ADMIN` 可以创建/修改店铺
- 一个商家只能有一个未删除店铺
- 未创建店铺时，商品、订单接口返回 `1007`
- 店铺状态 `OPEN / CLOSED`

### 5.2 商品管理

| 方法 | 路径 | 参数/请求 | 响应 |
|---|---|---|---|
| GET | `/api/merchant/products` | `auditStatus`、`saleStatus`、`keyword`、`pageNum`、`pageSize` | `PageResult<ProductMerchantVO>` |
| GET | `/api/merchant/products/{id}` | — | `ProductDetailVO` |
| POST | `/api/merchant/products` | `ProductCreateDTO` | `{ productId }` |
| PUT | `/api/merchant/products/{id}` | `ProductUpdateDTO` | 空 |
| DELETE | `/api/merchant/products/{id}` | — | 空 |
| POST | `/api/merchant/products/{id}/submit-audit` | — | 空 |
| POST | `/api/merchant/products/{id}/on-sale` | — | 空 |
| POST | `/api/merchant/products/{id}/off-shelf` | — | 空 |

`ProductCreateDTO`：

```json
{
  "name": "Aolo 智能手机",
  "subtitle": "8 核处理器",
  "categoryId": 100,
  "mainImage": "https://...",
  "detailHtml": "<p>商品详情</p>",
  "images": [
    { "url": "https://...", "objectKey": "product/...", "storageType": "OSS", "sort": 0 }
  ],
  "skus": [
    {
      "skuCode": "BLACK-256",
      "specJson": { "颜色": "黑色", "内存": "256G" },
      "specText": "黑色 / 256G",
      "price": "2999.00",
      "stock": 100
    }
  ]
}
```

商品状态：

```
audit_status: DRAFT / PENDING / APPROVED / REJECTED
sale_status:  OFF_SHELF / ON_SALE
```

审核规则：

- 新商品提交审核
- 价格、库存、上下架免审
- 标题、分类、主图、详情、规格修改后重新审核
- 重新审核时强制下架

### 5.3 订单管理

| 方法 | 路径 | 参数/请求 | 响应 |
|---|---|---|---|
| GET | `/api/merchant/orders` | `status`、`orderNo`、`pageNum`、`pageSize` | `PageResult<MerchantOrderVO>` |
| GET | `/api/merchant/orders/{subOrderNo}` | — | `OrderDetailVO` |
| POST | `/api/merchant/orders/{subOrderNo}/ship` | `ShipDTO` | 空 |

`ShipDTO`：

```json
{
  "logisticsCompany": "顺丰",
  "logisticsNo": "SF123456789"
}
```

商家只能看到和操作自己 `merchant_id` 的子订单。

### 5.4 佣金查看

| 方法 | 路径 | 参数 | 响应 |
|---|---|---|---|
| GET | `/api/merchant/commissions` | `status`、`pageNum`、`pageSize` | `PageResult<CommissionRecordVO>` |

佣金比例由平台统一配置，支付成功时快照到佣金记录。

### 5.5 子账号管理

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| GET | `/api/merchant/roles` | — | 预设角色列表 |
| GET | `/api/merchant/sub-accounts` | `pageNum`、`pageSize` | `PageResult<MerchantUserVO>` |
| POST | `/api/merchant/sub-accounts` | `{ username, password, roleKey }` | `{ userId }` |
| PUT | `/api/merchant/sub-accounts/{id}/status` | `{ status }` | 空 |
| PUT | `/api/merchant/sub-accounts/{id}/reset-password` | `{ newPassword }` | 空 |

预设角色：

```
MERCHANT_ADMIN      商家管理员
MERCHANT_MANAGER    商家经理
MERCHANT_STAFF      商家员工
```

只有 `MERCHANT_ADMIN` 可以管理子账号。

### 5.6 文件上传

| 方法 | 路径 | 请求 | 响应 |
|---|---|---|---|
| POST | `/api/merchant/files/upload` | multipart `file`、`bizType=product` | `{ url, objectKey, storageType }` |

限制：

- 支持 jpg / png / webp
- 单文件最大 5MB
- 存储方式由 `file.storage.type` 决定：`LOCAL` / `OSS`

---

## 6. 平台接口

### 6.1 商家审核

| 方法 | 路径 | 参数/请求 | 响应 |
|---|---|---|---|
| GET | `/api/platform/merchants` | `status`、`keyword`、`pageNum`、`pageSize` | `PageResult<MerchantApplyVO>` |
| GET | `/api/platform/merchants/{id}` | — | `MerchantApplyDetailVO` |
| POST | `/api/platform/merchants/{id}/approve` | `{ remark }` | 空 |
| POST | `/api/platform/merchants/{id}/reject` | `{ reason }` | 空 |
| PUT | `/api/platform/merchants/{id}/status` | `{ status }` | 空 |

审核通过时：

1. 创建 `merchant`
2. 创建 `merchant_user`，角色 `MERCHANT_ADMIN`
3. 回写 `merchant.owner_user_id`
4. 更新 `merchant_apply.status = APPROVED`
5. **不创建店铺**

### 6.2 商品审核

| 方法 | 路径 | 参数/请求 | 响应 |
|---|---|---|---|
| GET | `/api/platform/product-audits` | `status`、`keyword`、`pageNum`、`pageSize` | `PageResult<ProductAuditVO>` |
| GET | `/api/platform/product-audits/{id}` | — | `ProductDetailVO` |
| POST | `/api/platform/product-audits/{id}/approve` | — | 空 |
| POST | `/api/platform/product-audits/{id}/reject` | `{ reason }` | 空 |

### 6.3 分类管理

| 方法 | 路径 | 参数/请求 | 响应 |
|---|---|---|---|
| GET | `/api/platform/categories/tree` | — | 三级分类树 |
| POST | `/api/platform/categories` | `{ parentId, name, icon, sort }` | `{ categoryId }` |
| PUT | `/api/platform/categories/{id}` | `{ name, icon, sort, status }` | 空 |
| DELETE | `/api/platform/categories/{id}` | — | 空 |

规则：

- 三级分类
- 商品只能绑定三级叶子分类
- 不允许修改父级
- 有子分类或商品时不能删除

### 6.4 订单监管

| 方法 | 路径 | 参数 | 响应 |
|---|---|---|---|
| GET | `/api/platform/orders` | `status`、`orderNo`、`storeId`、`pageNum`、`pageSize` | `PageResult<PlatformOrderVO>` |
| GET | `/api/platform/orders/{orderNo}` | — | `OrderDetailVO` |

平台只读监管，不直接发货、不修改订单状态。

### 6.5 佣金

| 方法 | 路径 | 参数/请求 | 响应 |
|---|---|---|---|
| GET | `/api/platform/commission-rule` | — | `{ rate, status }` |
| PUT | `/api/platform/commission-rule` | `{ rate }` | 空 |
| GET | `/api/platform/commission-records` | `status`、`merchantId`、`pageNum`、`pageSize` | `PageResult<CommissionRecordVO>` |
| POST | `/api/platform/commission-records/{id}/settle` | — | 空 |

佣金比例使用 `decimal(5,4)`，例如 `0.0500` 表示 5%。

---

## 7. 关键 VO

### 7.1 `OrderDetailVO`

```json
{
  "orderNo": "20261203153000123456",
  "status": "PAID",
  "totalAmount": "5998.00",
  "shippingFee": "0.00",
  "payAmount": "5998.00",
  "payTime": "2026-12-03 15:35:00",
  "receiver": {
    "name": "张三",
    "phone": "13800000000",
    "province": "浙江省",
    "city": "杭州市",
    "district": "西湖区",
    "detail": "文三路 100 号"
  },
  "subs": [
    {
      "subOrderNo": "20261203153000123456-01",
      "storeId": 10,
      "storeName": "Aolo 数码专营店",
      "status": "TO_SHIP",
      "totalAmount": "5998.00",
      "shippingFee": "0.00",
      "payAmount": "5998.00",
      "logisticsCompany": "",
      "logisticsNo": "",
      "items": [
        {
          "productId": 1,
          "skuId": 1001,
          "productName": "Aolo 智能手机",
          "skuSpec": "黑色 / 256G",
          "productImage": "https://...",
          "price": "2999.00",
          "quantity": 2,
          "totalAmount": "5998.00"
        }
      ]
    }
  ]
}
```

### 7.2 `CommissionRecordVO`

```json
{
  "id": 1,
  "orderSubNo": "20261203153000123456-01",
  "merchantId": 10,
  "storeId": 10,
  "orderAmount": "5998.00",
  "rate": "0.0500",
  "commissionAmount": "299.90",
  "status": "PENDING",
  "settleTime": null,
  "createTime": "2026-12-03 15:35:00"
}
```

---

## 8. 状态枚举

| 表 | 字段 | 枚举 |
|---|---|---|
| `member` | `status` | NORMAL / DISABLED / CANCELLED |
| `platform_user` | `role_key` | SUPER_ADMIN / PLATFORM_ADMIN |
| `merchant_user` | `role_key` | MERCHANT_ADMIN / MERCHANT_MANAGER / MERCHANT_STAFF |
| `merchant_apply` | `status` | PENDING / APPROVED / REJECTED |
| `merchant` | `status` | PENDING / APPROVED / REJECTED / DISABLED |
| `store` | `status` | OPEN / CLOSED |
| `product` | `audit_status` | DRAFT / PENDING / APPROVED / REJECTED |
| `product` | `sale_status` | OFF_SHELF / ON_SALE |
| `order_main` | `status` | UNPAID / PAID / COMPLETED / CLOSED |
| `order_sub` | `status` | UNPAID / TO_SHIP / SHIPPED / COMPLETED / CANCELLED |
| `stock_reservation` | `status` | LOCKED / DEDUCTED / RELEASED / EXCEPTION |
| `payment` | `status` | UNPAID / PAID / CANCELLED / FAILED |
| `payment` | `channel` | MOCK / ALIPAY / WECHAT |
| `commission_record` | `status` | PENDING / SETTLED |

---

## 9. 幂等与库存

### 9.1 下单幂等

两层保护：

1. Redis 令牌：`aolo:order:submit:{memberId}:{token}`，TTL 600 秒
2. 数据库唯一索引：`order_main.request_id`

流程：

```
GET /api/member/orders/submit-token
  → POST /api/member/orders 带 X-Submit-Token
  → Redis 原子消费令牌
  → 写入 order_main.request_id
  → 唯一键冲突则返回已有订单
```

### 9.2 库存预占

```
可售库存 = product_sku.stock - product_sku.locked_stock
```

下单：

```sql
UPDATE product_sku
SET locked_stock = locked_stock + #{qty}
WHERE id = #{skuId}
  AND stock - locked_stock >= #{qty}
```

支付成功：

```sql
UPDATE product_sku
SET stock = stock - #{qty},
    locked_stock = locked_stock - #{qty}
WHERE id = #{skuId}
  AND locked_stock >= #{qty}
```

取消/超时：

```sql
UPDATE product_sku
SET locked_stock = locked_stock - #{qty}
WHERE id = #{skuId}
  AND locked_stock >= #{qty}
```

---

## 10. 第一版不做的接口

- 平台账号/角色/菜单管理
- 平台/商家看板
- 商家管理员提升申请
- Banner 后台管理
- 优惠券、秒杀、评价、收藏
- 退款/售后
- 真实支付回调
- 搜索引擎
- H5 / 小程序

这些接口在后续版本补充。
