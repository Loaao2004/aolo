# 买家端（aolo-web）前端分析

> 依据：`README.md`、`Trae_readme.md`、`docs/api-v1.md`、实况 OpenAPI（74 path）与真实接口返回。
> 目标：Vue 3 + Vite + TS + Element Plus + Pinia + Vue Router + Axios，端口 **5173**，接口代理到 `http://127.0.0.1:8082`。
> 视觉：明亮商城风格（区别于平台端 Cisco 深色控制台），主色 `#e8552f`（暖橙），正文 `#14171a`，背景 `#f6f5f2`，价格色 `#d93f21`。

## 一、路由

| 路由 | 页面 | 鉴权 | 主要接口 |
| --- | --- | --- | --- |
| `/` | 首页 | 否 | `GET /api/public/home` |
| `/products` | 商品列表/搜索 | 否 | `GET /api/public/products`、`GET /api/public/categories/tree` |
| `/products/:id` | 商品详情 | 否 | `GET /api/public/products/{id}` |
| `/stores/:id` | 店铺主页 | 否 | `GET /api/public/stores/{id}`、`/stores/{id}/products` |
| `/cart` | 购物车 | 是 | `GET/POST/PUT/DELETE /api/member/cart/**` |
| `/checkout` | 结算 | 是 | `GET /api/member/checkout/preview`、`POST /api/member/orders` |
| `/orders` | 我的订单 | 是 | `GET /api/member/orders`、支付/取消/确认收货 |
| `/orders/:orderNo` | 订单详情 | 是 | `GET /api/member/orders/{orderNo}`、`GET /api/member/payments/{orderNo}` |
| `/login`、`/register` | 登录/注册 | 否 | `POST /api/member/auth/login`、`/auth/register` |
| `/profile` | 个人资料 | 是 | `GET/PUT /api/member/profile`、`PUT /api/member/password` |
| `/addresses` | 收货地址 | 是 | `GET/POST/PUT/DELETE /api/member/addresses` |

## 二、真实数据形状（2026-12-04 实测）

- 首页：`{ banners: [], categoryTree: CategoryVO[], latestProducts: ProductCardVO[] }`
- 商品卡片：`{ id, name, subtitle, mainImage, minPrice, maxPrice, storeId, storeName, onSaleTime }`
- 商品详情：商品卡片字段 + `categoryId, merchantId, detailHtml, images[], skus[], store{id,storeName,logo,description,status}`；SKU `{id,skuCode,specJson,price,stock,availableStock,status}`
- 分类：`{ id, parentId, name, level, path, icon, sort, status, children }`，12 个一级大类、88 个有效分类
- 购物车：`{ stores:[{storeId,storeName,storeStatus,items[],checkedAmount,allChecked}], itemCount, totalQuantity, checkedQuantity, checkedAmount, allChecked }`；item 含 `invalid/invalidReason`
- 结算预览：`{ groups:[{storeId,storeName,items[],totalAmount,shippingFee,payAmount}], totalAmount, shippingFee, payAmount, defaultAddressId, addresses[] }`
- 订单列表：平铺分页 `{pageNum,pageSize,total,list}`，order 含 `subs[]`（子订单含 `items[]`、物流、时间）
- 支付信息：`{ orderNo, amount, expireTime, status, channels:[{code,name,enabled}] }`
- 运费固定 0；金额 number；时间 ISO-8601。

## 三、关键约定

1. 前缀：`/api/public/**` 免登录；`/api/member/**` 需 `Authorization: Bearer <token>`。
2. 响应统一 `{code,msg,data}`，code=200 成功；401 清 token 跳登录。
3. 分页平铺 `pageNum/pageSize`（最大 100）；商品排序 `sort=latest|priceAsc|priceDesc`。
4. 下单 `POST /api/member/orders` body `{ requestId, addressId?, remark? }`，结算购物车 `checked=true` 的商品；`requestId` 用 `crypto.randomUUID()` 保证幂等。
5. Mock 支付：`POST /api/member/orders/{orderNo}/pay`，body 可带渠道；支付信息查询 `GET /api/member/payments/{orderNo}`。
6. 确认收货按子订单：`POST /api/member/orders/{orderNo}/subs/{subOrderNo}/confirm`。
7. 商品详情 `detailHtml` 必须 sanitize 后渲染。
8. 图片是绝对地址 `http://127.0.0.1:8082/uploads/...`，直接使用。
9. 必须用 `localhost:5173` 访问（CORS）；后端重启后旧 token 失效。

## 四、页面结构

- 公共布局：顶部导航（Logo、搜索、首页/全部商品/购物车/我的）、内容区、页脚；购物车角标随登录态刷新。
- 首页：品牌横幅 + 12 个一级分类入口 + 最新上架商品网格。
- 列表：分类 chips + 价格区间 + 排序 + 商品网格 + 分页。
- 详情：左图集/右信息（价格、SKU 规格按钮、数量、加购、店铺卡）+ 详情富文本。
- 购物车：按店铺分组、勾选/全选、数量修改、失效项提示、底部结算栏。
- 结算：地址选择、按店铺分组清单、备注、金额汇总、提交订单 + Mock 支付弹窗。
- 订单：状态 tabs、订单卡（主单 + 子单）、支付/取消/确认收货、详情页。
- 我的：资料、改密、地址管理。

## 五、不在本期

优惠券、评价、收藏、退款售后、真实支付、H5 适配（桌面优先，窄屏可用）。
