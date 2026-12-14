/* Aolo 商家中心 V3.3 · 单一 mock 数据源（纯静态，无网络请求）
 * 字段形状对齐 aolo-merchant/src/api/*.ts，便于前端对照真实接口：
 *   store      -> StoreInfo
 *   user       -> MerchantUser
 *   dashboard  -> MerchantDashboard（kpis / trend）
 *   orders     -> MerchantOrder[]
 *   afterSales -> AfterSaleListItem + 处理面板所需字段
 *   products   -> ProductMerchant[]（额外补 skuCount / stock）
 *   accounts   -> SubAccount[]
 * 图片全部引用本目录 assets/products/，不加载任何外网资源。
 */
window.DB = {
  store: {
    id: 3001,
    merchantId: 1001,
    storeName: '山野食集旗舰店',
    shortName: '山野食集',
    logo: '',
    description: '在云南与闽北自有合作农场，只做当季小批次：低温慢烤坚果、日晒咖啡豆、山场红茶与手作香氛。所有食品均标注采收与烘焙日期。',
    announcement: '12 月 20 日前下单，春节前照常发货；偏远地区满 199 元包邮，现货 48 小时内发出。',
    contactName: '林晚',
    contactPhone: '138-0013-8000',
    servicePhone: '400-820-3366',
    status: 'OPEN',
    shippingFee: 8,
    freeShippingThreshold: 199,
    shippingTemplate: '全国包邮（偏远地区补差 12 元）',
    createTime: '2025-03-18 10:24:00',
    updateTime: '2026-12-14 08:10:00',
  },

  user: {
    id: 10011,
    merchantId: 1001,
    merchantName: '山野食集（杭州）食品有限公司',
    username: 'shanye_admin',
    displayName: '林晚',
    roleKey: 'MERCHANT_ADMIN',
    roleName: '商家管理员',
    status: 'NORMAL',
    lastLoginTime: '2026-12-14 09:02:41',
  },

  /* 工作台 KPI：与 trend 末位、订单/售后列表口径保持一致 */
  kpis: {
    salesToday: 12480,
    salesTodayDelta: 0.074,      // 环比昨日 +7.4%
    orderToShip: 8,
    afterSaleOngoing: 3,
    productOnSale: 126,
    productTotal: 138,
    productPendingAudit: 2,
  },

  /* 近 14 天销售趋势（最后一天 = 今日 12480） */
  trend: [
    { statDate: '12-01', orderCount: 62, salesAmount: 9860 },
    { statDate: '12-02', orderCount: 68, salesAmount: 10240 },
    { statDate: '12-03', orderCount: 55, salesAmount: 8760 },
    { statDate: '12-04', orderCount: 71, salesAmount: 11280 },
    { statDate: '12-05', orderCount: 84, salesAmount: 13460 },
    { statDate: '12-06', orderCount: 66, salesAmount: 10120 },
    { statDate: '12-07', orderCount: 58, salesAmount: 9150 },
    { statDate: '12-08', orderCount: 74, salesAmount: 11890 },
    { statDate: '12-09', orderCount: 79, salesAmount: 12470 },
    { statDate: '12-10', orderCount: 69, salesAmount: 10930 },
    { statDate: '12-11', orderCount: 88, salesAmount: 13980 },
    { statDate: '12-12', orderCount: 96, salesAmount: 15240 },
    { statDate: '12-13', orderCount: 73, salesAmount: 11620 },
    { statDate: '12-14', orderCount: 76, salesAmount: 12480 },
  ],

  /* 待办 */
  todos: [
    { key: 'toShip', label: '待发货订单', desc: '超过 24 小时未发货 2 单', count: 8, page: 'orders.html', tone: 'warn', icon: 'truck' },
    { key: 'afterSale', label: '待处理售后', desc: '最早一单剩余 21:36:12', count: 3, page: 'after-sales.html', tone: 'primary', icon: 'refresh-ccw' },
    { key: 'review', label: '待回复差评', desc: '近 7 天新增 1 星 / 2 星评价', count: 5, page: 'index.html', tone: 'danger', icon: 'message-circle' },
  ],

  /* 店铺健康分 */
  health: {
    score: 92,
    grade: '优秀',
    rating: 4.9,
    ratingProduct: 4.9,
    ratingService: 4.8,
    ratingLogistics: 4.9,
    shipRate48h: 98.6,
    refundRate: 1.2,
    disputeCount: 0,
    fansDelta: 218,
  },

  /* 订单：字段对齐 MerchantOrder（subOrderNo / payAmount / shippingBlocked …） */
  orders: [
    {
      subOrderNo: 'SO20261214008', mainOrderNo: 'MO20261214003',
      status: 'TO_SHIP', buyer: '林知夏', payAmount: 356,
      createTime: '2026-12-14 09:42:18', payTime: '2026-12-14 09:43:02', shipTime: null,
      receiverName: '林知夏', remark: '礼盒请附赠贺卡，写「新年好」',
      items: [{ productName: '低温慢烤混合坚果礼盒 750g', skuSpec: '750g / 礼盒装', quantity: 2, price: 178, productImage: 'assets/products/p148.jpg' }],
    },
    {
      subOrderNo: 'SO20261214007', mainOrderNo: 'MO20261214002',
      status: 'TO_SHIP', buyer: '陈砚', payAmount: 128,
      createTime: '2026-12-14 09:15:44', payTime: '2026-12-14 09:16:10', shipTime: null,
      receiverName: '陈砚', remark: '',
      items: [{ productName: '云南小粒咖啡豆 中深烘 500g', skuSpec: '500g / 中深烘 / 整豆', quantity: 1, price: 128, productImage: 'assets/products/p179.jpg' }],
    },
    {
      subOrderNo: 'SO20261214006', mainOrderNo: 'MO20261214001',
      status: 'TO_SHIP', buyer: '苏晚', payAmount: 267,
      createTime: '2026-12-14 08:51:09', payTime: '2026-12-14 08:52:30', shipTime: null,
      receiverName: '苏晚', remark: '工作日白天收件',
      shippingBlocked: true, afterSaleNo: 'AS20261214003', afterSaleType: 'REFUND_ONLY', afterSaleStatus: 'PENDING_MERCHANT',
      items: [{ productName: '原木香薰蜡烛 雪松', skuSpec: '雪松 / 180g', quantity: 3, price: 89, productImage: 'assets/products/p191.jpg' }],
    },
    {
      subOrderNo: 'SO20261213012', mainOrderNo: 'MO20261213008',
      status: 'SHIPPED', buyer: '许亦舟', payAmount: 89,
      createTime: '2026-12-13 20:06:51', payTime: '2026-12-13 20:07:20', shipTime: '2026-12-14 09:20:11',
      receiverName: '许亦舟', remark: '',
      logisticsCompany: '顺丰速运', logisticsNo: 'SF7341628009153',
      items: [{ productName: '云南高山红茶 蜜香 250g', skuSpec: '250g / 罐装', quantity: 1, price: 89, productImage: 'assets/products/p203.jpg' }],
    },
    {
      subOrderNo: 'SO20261213009', mainOrderNo: 'MO20261213006',
      status: 'SHIPPED', buyer: '顾宁', payAmount: 118,
      createTime: '2026-12-13 15:32:07', payTime: '2026-12-13 15:33:40', shipTime: '2026-12-13 18:04:00',
      receiverName: '顾宁', remark: '',
      logisticsCompany: '中通快递', logisticsNo: 'ZT7865412399007',
      afterSaleNo: 'AS20261214002', afterSaleType: 'RETURN_REFUND', afterSaleStatus: 'BUYER_RETURNED',
      items: [{ productName: '手作黑糖姜茶 12 条装', skuSpec: '12 条 / 盒', quantity: 2, price: 59, productImage: 'assets/products/p251.jpg' }],
    },
    {
      subOrderNo: 'SO20261213004', mainOrderNo: 'MO20261213002',
      status: 'COMPLETED', buyer: '唐棠', payAmount: 79,
      createTime: '2026-12-13 11:08:36', payTime: '2026-12-13 11:09:12', shipTime: '2026-12-13 14:22:45', receiveTime: '2026-12-14 10:05:30',
      receiverName: '唐棠', remark: '',
      logisticsCompany: '京东物流', logisticsNo: 'JD0032771559',
      items: [{ productName: '冷萃咖啡液 10 支装', skuSpec: '10 支 / 无糖', quantity: 1, price: 79, productImage: 'assets/products/p287.jpg' }],
    },
    {
      subOrderNo: 'SO20261212021', mainOrderNo: 'MO20261212015',
      status: 'COMPLETED', buyer: '沈亦然', payAmount: 178,
      createTime: '2026-12-12 21:47:02', payTime: '2026-12-12 21:48:19', shipTime: '2026-12-13 09:10:04', receiveTime: '2026-12-14 08:31:12',
      receiverName: '沈亦然', remark: '',
      logisticsCompany: '顺丰速运', logisticsNo: 'SF7341627733021',
      afterSaleNo: 'AS20261213007', afterSaleType: 'RETURN_REFUND', afterSaleStatus: 'REFUNDING',
      items: [{ productName: '低温慢烤混合坚果礼盒 750g', skuSpec: '750g / 礼盒装', quantity: 1, price: 178, productImage: 'assets/products/p148.jpg' }],
    },
    {
      subOrderNo: 'SO20261212008', mainOrderNo: 'MO20261212005',
      status: 'UNPAID', buyer: '白露', payAmount: 89,
      createTime: '2026-12-12 10:12:55', payTime: null, shipTime: null,
      receiverName: '白露', remark: '',
      items: [{ productName: '原木香薰蜡烛 雪松', skuSpec: '雪松 / 180g', quantity: 1, price: 89, productImage: 'assets/products/p191.jpg' }],
    },
    {
      subOrderNo: 'SO20261211003', mainOrderNo: 'MO20261211002',
      status: 'CANCELLED', buyer: '江照野', payAmount: 128,
      createTime: '2026-12-11 09:30:14', payTime: null, shipTime: null,
      receiverName: '江照野', remark: '超时未支付，系统自动取消',
      items: [{ productName: '云南小粒咖啡豆 中深烘 500g', skuSpec: '500g / 中深烘 / 整豆', quantity: 1, price: 128, productImage: 'assets/products/p179.jpg' }],
    },
  ],

  orderStatusLabel: {
    UNPAID: '待付款', PAID: '已支付', TO_SHIP: '待发货', SHIPPED: '已发货',
    COMPLETED: '已完成', CANCELLED: '已取消', CLOSED: '已关闭', REFUNDED: '已退款',
  },

  /* 售后：3 条进行中 + 2 条历史 */
  afterSales: [
    {
      afterSaleNo: 'AS20261214003', orderNo: 'MO20261214001', subOrderNo: 'SO20261214006',
      type: 'REFUND_ONLY', status: 'PENDING_MERCHANT', reason: '拍错了 / 不想要了',
      refundAmount: 267, buyer: '苏晚', createTime: '2026-12-14 09:05:22',
      countdown: '21:36:12', countdownLabel: '商家处理剩余',
      description: '下单后发现家里还有两罐同款，麻烦帮忙退款，未拆封。',
      items: [{ productName: '原木香薰蜡烛 雪松', skuSpec: '雪松 / 180g', quantity: 3, price: 89, productImage: 'assets/products/p191.jpg' }],
    },
    {
      afterSaleNo: 'AS20261214002', orderNo: 'MO20261213006', subOrderNo: 'SO20261213009',
      type: 'RETURN_REFUND', status: 'BUYER_RETURNED', reason: '包装破损 / 少件',
      refundAmount: 118, buyer: '顾宁', createTime: '2026-12-14 07:48:03',
      countdown: '2 天 04:12', countdownLabel: '确认收货剩余',
      description: '外箱被压扁，其中一盒姜茶内袋破裂，已按原包装寄回。',
      returnLogisticsCompany: '中通快递', returnLogisticsNo: 'ZT7865412399118', returnTime: '2026-12-14 08:20:00',
      items: [{ productName: '手作黑糖姜茶 12 条装', skuSpec: '12 条 / 盒', quantity: 2, price: 59, productImage: 'assets/products/p251.jpg' }],
    },
    {
      afterSaleNo: 'AS20261213007', orderNo: 'MO20261212015', subOrderNo: 'SO20261212021',
      type: 'RETURN_REFUND', status: 'REFUNDING', reason: '口味不合适',
      refundAmount: 178, buyer: '沈亦然', createTime: '2026-12-13 16:20:41',
      countdown: '—', countdownLabel: '退款处理中',
      description: '坚果偏甜，已退回，商家已确认收货。',
      returnLogisticsCompany: '顺丰速运', returnLogisticsNo: 'SF7341627733099', returnTime: '2026-12-14 07:55:00',
      items: [{ productName: '低温慢烤混合坚果礼盒 750g', skuSpec: '750g / 礼盒装', quantity: 1, price: 178, productImage: 'assets/products/p148.jpg' }],
    },
    {
      afterSaleNo: 'AS20261210009', orderNo: 'MO20261210002', subOrderNo: 'SO20261210002',
      type: 'REFUND_ONLY', status: 'COMPLETED', reason: '七天无理由',
      refundAmount: 89, buyer: '陆微', createTime: '2026-12-10 14:02:11',
      countdown: '—', countdownLabel: '已于 12-11 退款成功',
      description: '未拆封，申请仅退款。',
      items: [{ productName: '云南高山红茶 蜜香 250g', skuSpec: '250g / 罐装', quantity: 1, price: 89, productImage: 'assets/products/p203.jpg' }],
    },
    {
      afterSaleNo: 'AS20261208004', orderNo: 'MO20261208001', subOrderNo: 'SO20261208001',
      type: 'REFUND_ONLY', status: 'MERCHANT_REJECTED', reason: '商品与描述不符',
      refundAmount: 69, buyer: '周屿', createTime: '2026-12-08 11:26:37',
      countdown: '—', countdownLabel: '已拒绝 · 等待平台仲裁',
      description: '买家称蜂蜜颜色偏深，已提供批次检测报告并拒绝。',
      items: [{ productName: '山野蜂蜜 百花蜜 500g', skuSpec: '500g / 玻璃罐', quantity: 1, price: 69, productImage: 'assets/products/p323.jpg' }],
    },
  ],

  afterSaleStatusLabel: {
    PENDING_MERCHANT: '待处理', WAIT_BUYER_RETURN: '待买家退货', BUYER_RETURNED: '待确认收货',
    MERCHANT_RECEIVED: '已收货', REFUNDING: '退款中', REFUND_FAILED: '退款失败',
    COMPLETED: '已完成', MERCHANT_REJECTED: '已拒绝',
  },

  afterSaleTypeLabel: { REFUND_ONLY: '仅退款', RETURN_REFUND: '退货退款' },

  /* 商品：126 在售 / 138 总数 / 2 待审核 */
  products: [
    {
      id: 9001, name: '低温慢烤混合坚果礼盒 750g', subtitle: '腰果 / 巴旦木 / 碧根果，低温 90℃ 慢烤',
      mainImage: 'assets/products/p148.jpg', category: '食品生鲜 / 坚果炒货',
      minPrice: 178, maxPrice: 178, skuCount: 3, stock: 268,
      saleStatus: 'ON_SALE', auditStatus: 'APPROVED', updateTime: '2026-12-14 08:20:11', sales30d: 486,
    },
    {
      id: 9002, name: '云南小粒咖啡豆 中深烘 500g', subtitle: '保山产区水洗豆，烘焙日期可查',
      mainImage: 'assets/products/p179.jpg', category: '食品生鲜 / 咖啡豆',
      minPrice: 128, maxPrice: 168, skuCount: 4, stock: 186,
      saleStatus: 'ON_SALE', auditStatus: 'APPROVED', updateTime: '2026-12-14 07:55:40', sales30d: 352,
    },
    {
      id: 9003, name: '原木香薰蜡烛 雪松', subtitle: '大豆蜡 + 无烟棉芯，180g 约 40 小时',
      mainImage: 'assets/products/p191.jpg', category: '家居生活 / 香氛蜡烛',
      minPrice: 89, maxPrice: 89, skuCount: 3, stock: 74,
      saleStatus: 'ON_SALE', auditStatus: 'PENDING', updateTime: '2026-12-13 21:12:09', sales30d: 208,
    },
    {
      id: 9004, name: '云南高山红茶 蜜香 250g', subtitle: '凤庆大叶种，蜜香明显，耐泡 6 道',
      mainImage: 'assets/products/p203.jpg', category: '食品生鲜 / 茶叶',
      minPrice: 89, maxPrice: 89, skuCount: 1, stock: 320,
      saleStatus: 'ON_SALE', auditStatus: 'APPROVED', updateTime: '2026-12-13 16:40:52', sales30d: 274,
    },
    {
      id: 9005, name: '手作黑糖姜茶 12 条装', subtitle: '小黄姜 + 古法黑糖，冲泡即饮',
      mainImage: 'assets/products/p251.jpg', category: '食品生鲜 / 冲调饮品',
      minPrice: 59, maxPrice: 59, skuCount: 2, stock: 12,
      saleStatus: 'ON_SALE', auditStatus: 'APPROVED', updateTime: '2026-12-13 10:26:31', sales30d: 611,
    },
    {
      id: 9006, name: '冷萃咖啡液 10 支装', subtitle: '冷萃 16 小时，常温锁鲜 9 个月',
      mainImage: 'assets/products/p287.jpg', category: '食品生鲜 / 咖啡豆',
      minPrice: 79, maxPrice: 79, skuCount: 1, stock: 0,
      saleStatus: 'OFF_SHELF', auditStatus: 'APPROVED', updateTime: '2026-12-12 19:03:18', sales30d: 158,
    },
    {
      id: 9007, name: '山野蜂蜜 百花蜜 500g', subtitle: '武夷山定点蜂场，波美度 41.5',
      mainImage: 'assets/products/p323.jpg', category: '食品生鲜 / 蜂蜜',
      minPrice: 69, maxPrice: 69, skuCount: 2, stock: 96,
      saleStatus: 'ON_SALE', auditStatus: 'REJECTED', updateTime: '2026-12-12 11:48:00', sales30d: 96,
    },
    {
      id: 9008, name: '冻干水果脆片 混合装 120g', subtitle: '无添加蔗糖，冻干锁色',
      mainImage: 'assets/products/p359.jpg', category: '食品生鲜 / 休闲零食',
      minPrice: 45, maxPrice: 45, skuCount: 4, stock: 152,
      saleStatus: 'ON_SALE', auditStatus: 'APPROVED', updateTime: '2026-12-11 15:20:44', sales30d: 402,
    },
  ],

  auditStatusLabel: { DRAFT: '草稿', PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回' },
  saleStatusLabel: { ON_SALE: '在售', OFF_SHELF: '已下架', OFF_SALE: '已下架' },

  /* 子账号：字段对齐 SubAccount */
  accounts: [
    { id: 1, username: 'shanye_admin', displayName: '林晚', roleKey: 'MERCHANT_ADMIN', status: 'NORMAL', lastLoginTime: '2026-12-14 09:02:41', current: true },
    { id: 2, username: 'linhz_ops', displayName: '林知夏', roleKey: 'MERCHANT_MANAGER', status: 'NORMAL', lastLoginTime: '2026-12-13 18:44:10', current: false },
    { id: 3, username: 'wang_shop', displayName: '王砚舟', roleKey: 'MERCHANT_STAFF', status: 'NORMAL', lastLoginTime: '2026-12-11 10:20:35', current: false },
    { id: 4, username: 'temp_cs01', displayName: '客服临时号', roleKey: 'MERCHANT_STAFF', status: 'DISABLED', lastLoginTime: '2026-11-28 16:05:52', current: false },
  ],

  roles: [
    {
      roleKey: 'MERCHANT_ADMIN', roleName: '商家管理员', desc: '店铺唯一负责人，拥有全部权限',
      scopes: ['商品与库存', '订单与发货', '售后与退款', '店铺设置', '子账号管理', '佣金与结算'],
    },
    {
      roleKey: 'MERCHANT_MANAGER', roleName: '商家经理', desc: '日常经营全流程，不含子账号管理',
      scopes: ['商品与库存', '订单与发货', '售后与退款', '评价回复', '佣金查看'],
    },
    {
      roleKey: 'MERCHANT_STAFF', roleName: '商家员工', desc: '只做履约与客服，不可改价、不可下架',
      scopes: ['订单发货', '售后处理', '评价回复'],
    },
  ],
  accountStatusLabel: { NORMAL: '已启用', DISABLED: '已禁用' },

  notifications: [
    { title: 'SO20261214006 买家申请仅退款', time: '9 分钟前', unread: true },
    { title: '商品「原木香薰蜡烛 雪松」审核通过', time: '1 小时前', unread: true },
    { title: 'AS20261214002 买家已寄回退货', time: '2 小时前', unread: true },
  ],
};
