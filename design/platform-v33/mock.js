/* Aolo 平台管理 V3.3 · 单一 mock 数据源（纯静态，无网络请求）
 * 字段形状对齐 aolo-platform/src/api/*.ts，便于前端对照真实接口：
 *   kpis / trend          -> PlatformDashboard
 *   merchants             -> MerchantApply[]
 *   productAudits         -> ProductMerchant[]
 *   orders                -> PlatformOrder[]（列表行，不含 subs）
 *   categories            -> Category[]（此处只给示意子树）
 *   roles / permissionMap -> PlatformRole[] + menus 的权限点矩阵
 *   afterSales            -> AfterSaleListItem + 仲裁面板所需字段
 * 图片全部引用本目录 assets/products/，不加载任何外网资源。
 */
window.DB = {
  platform: { name: 'Aolo 平台管理', env: '生产', version: 'v3.3' },

  admin: {
    id: 1001,
    username: 'zhouyan',
    displayName: '周砚',
    roleKey: 'PLATFORM_SUPER_ADMIN',
    roleName: '超级管理员',
    lastLoginTime: '2026-12-14 08:41:02',
  },

  /* 今日（12-14）核心指标：GMV 为本月累计，尾数与 trend 合计一致 */
  kpis: {
    gmv: 1286400,          // 本月累计 GMV
    gmvToday: 128640,      // 今日 GMV = trend 末位
    orderToday: 428,
    orderTodayDelta: 0.064,
    merchantActive: 36,
    merchantTotal: 43,
    memberTotal: 9,
    memberDelta: 3,
  },

  /* 近 14 天（12-01 ~ 12-14）交易趋势：合计 1,286,400 = 本月 GMV */
  trend: [
    { statDate: '12-01', orderCount: 228, salesAmount: 68400 },
    { statDate: '12-02', orderCount: 249, salesAmount: 74800 },
    { statDate: '12-03', orderCount: 210, salesAmount: 62900 },
    { statDate: '12-04', orderCount: 265, salesAmount: 79600 },
    { statDate: '12-05', orderCount: 284, salesAmount: 85300 },
    { statDate: '12-06', orderCount: 304, salesAmount: 91200 },
    { statDate: '12-07', orderCount: 255, salesAmount: 76500 },
    { statDate: '12-08', orderCount: 274, salesAmount: 82100 },
    { statDate: '12-09', orderCount: 296, salesAmount: 88700 },
    { statDate: '12-10', orderCount: 321, salesAmount: 96400 },
    { statDate: '12-11', orderCount: 349, salesAmount: 104800 },
    { statDate: '12-12', orderCount: 395, salesAmount: 118600 },
    { statDate: '12-13', orderCount: 402, salesAmount: 128460 },
    { statDate: '12-14', orderCount: 428, salesAmount: 128640 },
  ],

  /* 商家 GMV 排行 Top5（本月口径，合计 951,000） */
  merchantRank: [
    { storeName: '山野食集旗舰店', category: '食品生鲜', gmv: 268400, orders: 892, delta: 0.084 },
    { storeName: '木白家居', category: '家居生活', gmv: 214600, orders: 641, delta: 0.121 },
    { storeName: '南岛咖啡实验室', category: '咖啡冲调', gmv: 186300, orders: 704, delta: 0.036 },
    { storeName: '苔原户外装备', category: '户外装备', gmv: 152800, orders: 386, delta: -0.021 },
    { storeName: '拾光母婴生活馆', category: '母婴亲子', gmv: 128900, orders: 512, delta: 0.058 },
  ],

  /* 类目销售占比（本月，合计 100%） */
  categoryShare: [
    { name: '食品生鲜', percent: 34.2 },
    { name: '家居生活', percent: 26.8 },
    { name: '咖啡冲调', percent: 18.5 },
    { name: '户外装备', percent: 12.4 },
    { name: '其他类目', percent: 8.1 },
  ],

  /* 待办中心：数量与各页列表/侧栏角标一致 */
  todos: [
    { key: 'merchant', label: '待审商家', desc: '最早提交于 12-13 21:05', count: 3, page: 'merchants.html', tone: 'primary', icon: 'building' },
    { key: 'product', label: '待审商品', desc: '其中 2 件含极限词', count: 7, page: 'product-audits.html', tone: 'warn', icon: 'clipboard' },
    { key: 'arbitrate', label: '待处理仲裁', desc: '剩余 12:48:33 内裁决', count: 1, page: 'after-sales.html', tone: 'danger', icon: 'scale' },
    { key: 'penalty', label: '违规待处理', desc: '超时未发货 1 / 假货 1', count: 2, page: 'penalties.html', tone: 'warn', icon: 'ban' },
  ],

  /* ============ 商家审核 ============ */
  merchants: [
    {
      id: 2001, applyNo: 'MF20261214003', storeName: '南岛咖啡实验室',
      merchantName: '杭州南岛咖啡有限公司', contactName: '沈括', contactPhone: '139-0571-2200',
      username: 'nandao_admin', licenseNo: '91330106MA2K9L8X3T',
      category: '食品生鲜 / 咖啡豆', mainCategory: '食品生鲜',
      legalPerson: '沈括', capital: '200 万元', foundDate: '2021-06-18',
      address: '浙江省杭州市西湖区文三路 199 号 3 幢 2 层',
      scope: '咖啡豆烘焙；预包装食品（含冷藏冷冻食品）销售；食品互联网销售。',
      status: 'PENDING', createTime: '2026-12-14 09:12:36', auditTime: null, auditRemark: '',
      docs: [
        { name: '营业执照', ok: true },
        { name: '食品经营许可证', ok: false },
        { name: '品牌授权书', ok: true },
      ],
      docIssue: '食品经营许可证仅上传第 1 页，缺少载明经营项目的第 2 页。',
      extra: '店铺计划上架 42 个 SKU，主营单品咖啡豆与手冲器具。',
    },
    {
      id: 2002, applyNo: 'MF20261214002', storeName: '木白家居',
      merchantName: '宁波木白家居用品有限公司', contactName: '白露', contactPhone: '137-5741-9082',
      username: 'mubai_admin', licenseNo: '91330203MA2J4T7P1K',
      category: '家居生活 / 床品套件', mainCategory: '家居生活',
      legalPerson: '白露', capital: '500 万元', foundDate: '2019-11-04',
      address: '浙江省宁波市鄞州区中河街道沧海路 88 号 A 座 6 层',
      scope: '家居用品、针纺织品、家具的设计与销售；货物进出口。',
      status: 'PENDING', createTime: '2026-12-14 08:40:12', auditTime: null, auditRemark: '',
      docs: [
        { name: '营业执照', ok: true },
        { name: '质检报告', ok: true },
        { name: '商标注册证', ok: true },
      ],
      docIssue: '',
      extra: '已签约 2 家代工厂，主推亚麻四件套与实木收纳。',
    },
    {
      id: 2003, applyNo: 'MF20261213011', storeName: '苔原户外装备',
      merchantName: '成都苔原户外用品有限公司', contactName: '顾行舟', contactPhone: '136-0281-4477',
      username: 'taiyuan_admin', licenseNo: '91510107MA6C2R8N4B',
      category: '户外装备 / 露营装备', mainCategory: '户外装备',
      legalPerson: '顾行舟', capital: '300 万元', foundDate: '2022-03-09',
      address: '四川省成都市武侯区武科东二路 12 号 2 栋 1 单元',
      scope: '户外用品、体育器材、服装鞋帽的销售；露营装备租赁。',
      status: 'PENDING', createTime: '2026-12-13 21:05:44', auditTime: null, auditRemark: '',
      docs: [
        { name: '营业执照', ok: true },
        { name: '质检报告', ok: true },
        { name: '品牌授权书', ok: false },
      ],
      docIssue: '品牌授权书为英文扫描件且无签章页，需补充中文翻译件与骑缝章。',
      extra: '申请主营「露营装备」二级类目，需同时开通「炊具餐具」三级。',
    },
    {
      id: 2004, applyNo: 'MF20261102006', storeName: '山野食集旗舰店',
      merchantName: '山野食集（杭州）食品有限公司', contactName: '林晚', contactPhone: '138-0013-8000',
      username: 'shanye_admin', licenseNo: '91330106MA2H8P6Q5R',
      category: '食品生鲜 / 坚果炒货', mainCategory: '食品生鲜',
      legalPerson: '林晚', capital: '800 万元', foundDate: '2020-04-22',
      address: '浙江省杭州市余杭区仓前街道文一西路 1218 号 5 幢',
      scope: '预包装食品销售；农产品初加工与销售；食品互联网销售。',
      status: 'APPROVED', createTime: '2026-11-02 10:24:00', auditTime: '2026-11-03 09:30:00', auditRemark: '资质齐全，同意入驻。',
      docs: [
        { name: '营业执照', ok: true },
        { name: '食品经营许可证', ok: true },
        { name: '品牌授权书', ok: true },
      ],
      docIssue: '',
      extra: '当前在营 SKU 126 个，店铺分 92。',
    },
    {
      id: 2005, applyNo: 'MF20261118009', storeName: '拾光母婴生活馆',
      merchantName: '上海拾光母婴用品有限公司', contactName: '温言', contactPhone: '135-0192-6613',
      username: 'shiguang_admin', licenseNo: '91310115MA1K7D2S8M',
      category: '母婴亲子 / 喂养用品', mainCategory: '母婴亲子',
      legalPerson: '温言', capital: '260 万元', foundDate: '2021-09-15',
      address: '上海市浦东新区张江路 665 号 3 号楼 8 层',
      scope: '母婴用品、玩具、日用百货销售；婴幼儿配方乳粉销售。',
      status: 'APPROVED', createTime: '2026-11-18 14:12:08', auditTime: '2026-11-19 10:05:00', auditRemark: '补充婴幼儿配方乳粉备案后通过。',
      docs: [
        { name: '营业执照', ok: true },
        { name: '食品经营许可证', ok: true },
        { name: '3C 认证', ok: true },
      ],
      docIssue: '',
      extra: '在营 SKU 38 个，近 30 天退款率 0.9%。',
    },
    {
      id: 2006, applyNo: 'MF20261210004', storeName: '隅田杂货',
      merchantName: '苏州隅田商贸有限公司', contactName: '江照野', contactPhone: '139-6210-3345',
      username: 'yutian_admin', licenseNo: '91320505MA1W9E3L2C',
      category: '家居生活 / 收纳整理', mainCategory: '家居生活',
      legalPerson: '江照野', capital: '100 万元', foundDate: '2023-01-12',
      address: '江苏省苏州市虎丘区塔园路 209 号 4 幢 201',
      scope: '日用百货、家居用品销售；文具用品零售。',
      status: 'REJECTED', createTime: '2026-12-10 16:33:21', auditTime: '2026-12-11 09:48:00',
      auditRemark: '食品经营许可证缺失第 2 页；且经营范围未包含预包装食品销售，请补充证件后重新提交。',
      docs: [
        { name: '营业执照', ok: true },
        { name: '食品经营许可证', ok: false },
        { name: '商标注册证', ok: true },
      ],
      docIssue: '食品经营许可证缺失第 2 页。',
      extra: '商家主营日式杂货，计划附带销售进口零食。',
    },
    {
      id: 2007, applyNo: 'MF20260906002', storeName: '旧巷书店',
      merchantName: '长沙旧巷文化传播有限公司', contactName: '陆微', contactPhone: '133-7310-2288',
      username: 'jiuxiang_admin', licenseNo: '91430104MA4L6X9C7D',
      category: '图书文娱 / 图书音像', mainCategory: '图书文娱',
      legalPerson: '陆微', capital: '60 万元', foundDate: '2018-07-30',
      address: '湖南省长沙市岳麓区麓山南路 152 号',
      scope: '图书零售；出版物互联网销售；文化艺术交流活动策划。',
      status: 'FROZEN', createTime: '2026-09-06 11:20:00', auditTime: '2026-09-07 10:00:00',
      auditRemark: '连续 30 天零成交，累计 3 次超时未发货，暂停营业 30 天。',
      docs: [
        { name: '营业执照', ok: true },
        { name: '出版物经营许可证', ok: true },
        { name: '商标注册证', ok: true },
      ],
      docIssue: '',
      extra: '冻结期至 2027-01-05，期满需重新提交经营计划。',
    },
  ],

  merchantStatusLabel: { PENDING: '待审核', APPROVED: '已通过', REJECTED: '已驳回', FROZEN: '已冻结' },
  merchantStatusTone: { PENDING: 'warn', APPROVED: 'success', REJECTED: 'danger', FROZEN: 'gray' },

  merchantRejectReasons: [
    '食品经营许可证缺失第 2 页',
    '营业执照经营范围不含所申请类目',
    '品牌授权书无签章页',
    '注册地址与实际经营地址不一致',
    '同一主体重复申请，请使用原账号',
  ],

  /* ============ 商品审核 ============ */
  productAudits: [
    {
      id: 9101, name: '手冲滤纸 100 张装 锥形', storeName: '南岛咖啡实验室',
      categoryPath: '食品生鲜 / 咖啡器具 / 滤纸滤杯', price: 29, skuCount: 2,
      mainImage: 'assets/products/p179.jpg', createTime: '2026-12-14 09:41:18',
      note: '标题含「最接近手冲风味」表述，图片未见极限词。',
    },
    {
      id: 9102, name: '亚麻水洗四件套 1.8m 床', storeName: '木白家居',
      categoryPath: '家居生活 / 床品套件 / 四件套', price: 469, skuCount: 6,
      mainImage: 'assets/products/p126.jpg', createTime: '2026-12-14 09:26:52',
      note: '质检报告编号与详情页标注不一致，需商家确认批次。',
    },
    {
      id: 9103, name: '露营钛杯 300ml 双层', storeName: '苔原户外装备',
      categoryPath: '户外装备 / 炊具餐具 / 杯壶', price: 168, skuCount: 3,
      mainImage: 'assets/products/p287.jpg', createTime: '2026-12-14 08:58:07',
      note: '',
    },
    {
      id: 9104, name: '冷萃咖啡液 6 支装 无糖', storeName: '南岛咖啡实验室',
      categoryPath: '食品生鲜 / 咖啡豆 / 咖啡液', price: 49, skuCount: 1,
      mainImage: 'assets/products/p287.jpg', createTime: '2026-12-14 08:31:44',
      note: '主图含「全网最低价」文案，属极限词，建议驳回改图。',
    },
    {
      id: 9105, name: '原木收纳托盘 三件套', storeName: '木白家居',
      categoryPath: '家居生活 / 收纳整理 / 桌面收纳', price: 129, skuCount: 2,
      mainImage: 'assets/products/p148.jpg', createTime: '2026-12-14 07:44:10',
      note: '类目建议改放「家居生活 / 收纳整理」，当前错放在「家居饰品」。',
    },
    {
      id: 9106, name: '轻量冲锋衣 女款 三合一', storeName: '苔原户外装备',
      categoryPath: '户外装备 / 冲锋衣 / 三合一', price: 899, skuCount: 8,
      mainImage: 'assets/products/p419.jpg', createTime: '2026-12-13 22:10:35',
      note: '详情页出现外部客服微信二维码，需删除后复审。',
    },
    {
      id: 9107, name: '婴儿硅胶软勺 2 支装', storeName: '拾光母婴生活馆',
      categoryPath: '母婴亲子 / 喂养用品 / 餐具', price: 39, skuCount: 2,
      mainImage: 'assets/products/p191.jpg', createTime: '2026-12-13 20:52:29',
      note: '缺少 3C 认证编号，母婴类目需资质方可上架。',
    },
  ],

  productRejectReasons: [
    '主图含极限词（最 / 第一 / 全网最低）',
    '标题与实物规格不一致',
    '类目错放，请调整到对应三级类目',
    '缺少必要资质（食品经营许可证 / 3C 认证）',
    '疑似侵犯品牌商标',
    '价格明显异常（低于类目均值 70%）',
    '详情页含外部联系方式',
  ],

  /* ============ 订单监管（12-14 当日，列表为第 1 页示例）============ */
  orders: [
    {
      orderNo: 'SO202612140428', storeName: '山野食集旗舰店', buyer: '林知夏', memberLevel: '金牌会员',
      itemCount: 2, payAmount: 356, refundAmount: 0, status: 'SHIPPED',
      createTime: '2026-12-14 09:42:18', payTime: '2026-12-14 09:43:02',
      product: '低温慢烤混合坚果礼盒 750g', image: 'assets/products/p148.jpg',
    },
    {
      orderNo: 'SO202612140427', storeName: '南岛咖啡实验室', buyer: '陈砚', memberLevel: '普通会员',
      itemCount: 1, payAmount: 128, refundAmount: 0, status: 'TO_SHIP',
      createTime: '2026-12-14 09:15:44', payTime: '2026-12-14 09:16:10',
      product: '云南小粒咖啡豆 中深烘 500g', image: 'assets/products/p179.jpg',
    },
    {
      orderNo: 'SO202612140426', storeName: '木白家居', buyer: '苏晚', memberLevel: '金牌会员',
      itemCount: 3, payAmount: 1268, refundAmount: 0, status: 'TO_SHIP',
      createTime: '2026-12-14 08:51:09', payTime: '2026-12-14 08:52:30',
      product: '亚麻水洗四件套 1.8m 床', image: 'assets/products/p126.jpg',
    },
    {
      orderNo: 'SO202612140425', storeName: '山野食集旗舰店', buyer: '许亦舟', memberLevel: '普通会员',
      itemCount: 1, payAmount: 89, refundAmount: 0, status: 'COMPLETED',
      createTime: '2026-12-14 08:30:51', payTime: '2026-12-14 08:31:12',
      product: '云南高山红茶 蜜香 250g', image: 'assets/products/p203.jpg',
    },
    {
      orderNo: 'SO202612140424', storeName: '苔原户外装备', buyer: '顾宁', memberLevel: '普通会员',
      itemCount: 1, payAmount: 899, refundAmount: 0, status: 'UNPAID',
      createTime: '2026-12-14 08:12:07', payTime: null,
      product: '轻量冲锋衣 女款 三合一', image: 'assets/products/p419.jpg',
    },
    {
      orderNo: 'SO202612140423', storeName: '南岛咖啡实验室', buyer: '唐棠', memberLevel: '金牌会员',
      itemCount: 4, payAmount: 236, refundAmount: 0, status: 'SHIPPED',
      createTime: '2026-12-14 07:58:36', payTime: '2026-12-14 07:59:01',
      product: '手冲滤纸 100 张装 锥形', image: 'assets/products/p179.jpg',
    },
    {
      orderNo: 'SO202612140422', storeName: '拾光母婴生活馆', buyer: '沈亦然', memberLevel: '普通会员',
      itemCount: 2, payAmount: 78, refundAmount: 78, status: 'REFUNDING',
      createTime: '2026-12-14 07:40:12', payTime: '2026-12-14 07:41:05',
      product: '婴儿硅胶软勺 2 支装', image: 'assets/products/p191.jpg',
      flag: '平台介入中',
    },
    {
      orderNo: 'SO202612140421', storeName: '木白家居', buyer: '白露', memberLevel: '普通会员',
      itemCount: 1, payAmount: 129, refundAmount: 0, status: 'CANCELLED',
      createTime: '2026-12-14 07:21:33', payTime: null,
      product: '原木收纳托盘 三件套', image: 'assets/products/p148.jpg',
    },
    {
      orderNo: 'SO202612140420', storeName: '山野食集旗舰店', buyer: '江照野', memberLevel: '普通会员',
      itemCount: 1, payAmount: 178, refundAmount: 178, status: 'REFUNDED',
      createTime: '2026-12-14 06:55:19', payTime: '2026-12-14 06:56:02',
      product: '低温慢烤混合坚果礼盒 750g', image: 'assets/products/p148.jpg',
    },
    {
      orderNo: 'SO202612140419', storeName: '苔原户外装备', buyer: '周屿', memberLevel: '金牌会员',
      itemCount: 2, payAmount: 336, refundAmount: 0, status: 'COMPLETED',
      createTime: '2026-12-14 06:12:40', payTime: '2026-12-14 06:13:08',
      product: '露营钛杯 300ml 双层', image: 'assets/products/p287.jpg',
    },
    {
      orderNo: 'SO202612140418', storeName: '南岛咖啡实验室', buyer: '陆微', memberLevel: '普通会员',
      itemCount: 1, payAmount: 49, refundAmount: 0, status: 'SHIPPED',
      createTime: '2026-12-14 05:48:22', payTime: '2026-12-14 05:49:00',
      product: '冷萃咖啡液 6 支装 无糖', image: 'assets/products/p287.jpg',
    },
    {
      orderNo: 'SO202612140417', storeName: '拾光母婴生活馆', buyer: '温言', memberLevel: '金牌会员',
      itemCount: 3, payAmount: 357, refundAmount: 0, status: 'TO_SHIP',
      createTime: '2026-12-14 05:20:11', payTime: '2026-12-14 05:21:36',
      product: '婴儿硅胶软勺 2 支装', image: 'assets/products/p191.jpg',
    },
  ],

  orderStatusLabel: {
    UNPAID: '待付款', TO_SHIP: '待发货', SHIPPED: '已发货', COMPLETED: '已完成',
    CANCELLED: '已取消', REFUNDING: '退款中', REFUNDED: '已退款', CLOSED: '已关闭',
  },
  orderStatusTone: {
    UNPAID: 'warn', TO_SHIP: 'primary', SHIPPED: 'primary', COMPLETED: 'success',
    CANCELLED: 'gray', REFUNDING: 'danger', REFUNDED: 'gray', CLOSED: 'gray',
  },

  /* 今日全平台汇总（与列表分页无关，口径见页面说明） */
  orderSummary: { orderCount: 428, payAmount: 128640, refundAmount: 3208, refundOrderCount: 11 },

  /* ============ 分类管理（示意子树 + 全量计数）============ */
  categoryTotals: { level1: 12, level2: 50, level3: 105 },

  categories: [
    {
      id: 100, name: '食品生鲜', level: 1, icon: 'bag', count2: 8, count3: 18, status: 'ENABLED', sort: 1, open: true,
      children: [
        {
          id: 1101, name: '坚果炒货', level: 2, count3: 3, status: 'ENABLED', sort: 1, open: true,
          children: [
            { id: 1201, name: '混合坚果', level: 3, status: 'ENABLED', sort: 1 },
            { id: 1202, name: '单品坚果', level: 3, status: 'ENABLED', sort: 2 },
            { id: 1203, name: '坚果礼盒', level: 3, status: 'ENABLED', sort: 3 },
          ],
        },
        { id: 1102, name: '咖啡豆', level: 2, count3: 2, status: 'ENABLED', sort: 2 },
        { id: 1103, name: '茶叶', level: 2, count3: 3, status: 'ENABLED', sort: 3 },
        { id: 1104, name: '冲调饮品', level: 2, count3: 2, status: 'ENABLED', sort: 4 },
        { id: 1105, name: '蜂蜜', level: 2, count3: 2, status: 'ENABLED', sort: 5 },
        { id: 1106, name: '休闲零食', level: 2, count3: 3, status: 'ENABLED', sort: 6 },
        { id: 1107, name: '粮油调味', level: 2, count3: 2, status: 'ENABLED', sort: 7 },
        { id: 1108, name: '生鲜果蔬', level: 2, count3: 1, status: 'DISABLED', sort: 8 },
      ],
    },
    {
      id: 200, name: '家居生活', level: 1, icon: 'store', count2: 7, count3: 15, status: 'ENABLED', sort: 2, open: true,
      children: [
        { id: 2101, name: '床品套件', level: 2, count3: 3, status: 'ENABLED', sort: 1 },
        { id: 2102, name: '收纳整理', level: 2, count3: 3, status: 'ENABLED', sort: 2, open: false },
        { id: 2103, name: '香氛蜡烛', level: 2, count3: 2, status: 'ENABLED', sort: 3 },
        { id: 2104, name: '餐具水具', level: 2, count3: 2, status: 'ENABLED', sort: 4 },
        { id: 2105, name: '家居饰品', level: 2, count3: 2, status: 'ENABLED', sort: 5 },
        { id: 2106, name: '清洁用品', level: 2, count3: 2, status: 'ENABLED', sort: 6 },
        { id: 2107, name: '家纺布艺', level: 2, count3: 1, status: 'ENABLED', sort: 7 },
      ],
    },
    { id: 300, name: '咖啡冲调', level: 1, icon: 'tag', count2: 3, count3: 6, status: 'ENABLED', sort: 3 },
    { id: 400, name: '户外装备', level: 1, icon: 'anchor', count2: 5, count3: 10, status: 'ENABLED', sort: 4 },
    { id: 500, name: '母婴亲子', level: 1, icon: 'user', count2: 4, count3: 8, status: 'ENABLED', sort: 5 },
    { id: 600, name: '美妆个护', level: 1, icon: 'sparkles', count2: 5, count3: 10, status: 'ENABLED', sort: 6 },
    { id: 700, name: '数码家电', level: 1, icon: 'settings', count2: 4, count3: 8, status: 'ENABLED', sort: 7 },
    { id: 800, name: '服饰鞋包', level: 1, icon: 'shirt', count2: 5, count3: 11, status: 'ENABLED', sort: 8 },
    { id: 900, name: '图书文娱', level: 1, icon: 'file-text', count2: 3, count3: 6, status: 'ENABLED', sort: 9 },
    { id: 1000, name: '宠物生活', level: 1, icon: 'heart', count2: 3, count3: 6, status: 'ENABLED', sort: 10 },
    { id: 1100, name: '运动健身', level: 1, icon: 'activity', count2: 2, count3: 4, status: 'ENABLED', sort: 11 },
    { id: 1200, name: '其他类目', level: 1, icon: 'more-horizontal', count2: 1, count3: 3, status: 'DISABLED', sort: 12 },
  ],

  /* 分类编辑面板默认选中：食品生鲜 / 坚果炒货 / 混合坚果 */
  categorySelected: { id: 1201, name: '混合坚果', level: 3, sort: 1, status: 'ENABLED', path: ['食品生鲜', '坚果炒货', '混合坚果'] },

  /* ============ 角色权限 ============ */
  permissionActions: [
    { key: 'view', label: '查看' },
    { key: 'create', label: '新增' },
    { key: 'edit', label: '编辑' },
    { key: 'delete', label: '删除' },
    { key: 'audit', label: '审核' },
  ],

  permissionModules: [
    { key: 'dashboard', name: '数据看板', code: 'platform:dashboard:view', icon: 'dashboard', group: '治理' },
    { key: 'merchant', name: '商家审核', code: 'platform:merchant', icon: 'building', group: '治理' },
    { key: 'product', name: '商品审核', code: 'platform:product', icon: 'clipboard', group: '治理' },
    { key: 'penalty', name: '违规处罚', code: 'platform:penalty', icon: 'ban', group: '治理' },
    { key: 'auditHistory', name: '审核历史', code: 'platform:audit-history', icon: 'file-text', group: '治理' },
    { key: 'order', name: '订单监管', code: 'platform:order', icon: 'truck', group: '交易' },
    { key: 'afterSale', name: '售后监管', code: 'platform:after-sale', icon: 'scale', group: '交易' },
    { key: 'commission', name: '佣金管理', code: 'platform:commission', icon: 'wallet', group: '交易' },
    { key: 'category', name: '分类管理', code: 'platform:category', icon: 'git-branch', group: '运营' },
    { key: 'coupon', name: '优惠券', code: 'platform:coupon', icon: 'ticket', group: '运营' },
    { key: 'banner', name: '首页 Banner', code: 'platform:banner', icon: 'image', group: '运营' },
    { key: 'seckill', name: '限时秒杀', code: 'platform:seckill', icon: 'flame', group: '运营' },
    { key: 'account', name: '平台账号', code: 'platform:account', icon: 'users', group: '权限' },
    { key: 'role', name: '角色权限', code: 'platform:role', icon: 'key', group: '权限' },
    { key: 'auditLog', name: '审计日志', code: 'platform:audit-log', icon: 'shield', group: '权限' },
  ],

  roles: [
    {
      roleKey: 'PLATFORM_SUPER_ADMIN', roleName: '超级管理员', builtIn: true, status: 'ENABLED', members: 2,
      desc: '全部模块与全部操作，含角色、账号与审计日志；仅限 2 人持有。',
      icon: 'shield',
    },
    {
      roleKey: 'PLATFORM_OPERATOR', roleName: '运营', builtIn: false, status: 'ENABLED', members: 4,
      desc: '类目、活动、C 端内容与商家日常维护；不含审核结论与账号权限。',
      icon: 'sliders',
    },
    {
      roleKey: 'PLATFORM_AUDITOR', roleName: '审核员', builtIn: false, status: 'ENABLED', members: 3,
      desc: '商家与商品资质审核、违规处罚发起；不可删除数据、不可改类目。',
      icon: 'clipboard',
    },
    {
      roleKey: 'PLATFORM_FINANCE', roleName: '财务', builtIn: false, status: 'ENABLED', members: 1,
      desc: '订单、售后、佣金只读 + 佣金规则维护；用于对账与结算复核。',
      icon: 'wallet',
    },
  ],

  /* 权限矩阵：字母含义 v=查看 c=新增 e=编辑 d=删除 a=审核；SUPER 用 * 表示全选 */
  rolePermissions: {
    PLATFORM_SUPER_ADMIN: {
      dashboard: 'vceda', merchant: 'vceda', product: 'vceda', penalty: 'vceda', auditHistory: 'vceda',
      order: 'vceda', afterSale: 'vceda', commission: 'vceda', category: 'vceda', coupon: 'vceda',
      banner: 'vceda', seckill: 'vceda', account: 'vceda', role: 'vceda', auditLog: 'vceda',
      __all: true,
    },
    PLATFORM_OPERATOR: {
      dashboard: 'v', merchant: 'vce', product: 'vce', penalty: 'vc', auditHistory: 'v',
      order: 'v', afterSale: 've', commission: 'v', category: 'vce', coupon: 'vce',
      banner: 'vce', seckill: 'vce', account: 'v', role: '', auditLog: 'v',
    },
    PLATFORM_AUDITOR: {
      dashboard: 'v', merchant: 'va', product: 'va', penalty: 'vca', auditHistory: 'v',
      order: 'v', afterSale: 'v', commission: '', category: 'v', coupon: 'v',
      banner: 'v', seckill: 'v', account: '', role: '', auditLog: '',
    },
    PLATFORM_FINANCE: {
      dashboard: 'v', merchant: 'v', product: 'v', penalty: 'v', auditHistory: 'v',
      order: 'v', afterSale: 'v', commission: 'vce', category: 'v', coupon: 'v',
      banner: '', seckill: '', account: '', role: '', auditLog: 'v',
    },
  },

  /* ============ 售后监管 · 仲裁 ============ */
  afterSales: [
    {
      afterSaleNo: 'AS20261214001', orderNo: 'SO202612140422', storeName: '拾光母婴生活馆',
      type: 'REFUND_ONLY', status: 'PLATFORM_PENDING', reason: '商品与描述不符（材质标注错误）',
      refundAmount: 78, buyer: '沈亦然', storeContact: '温言',
      createTime: '2026-12-14 07:44:20', applyArbitrationTime: '2026-12-14 10:02:11',
      countdown: '12:48:33', countdownLabel: '平台裁决剩余', countdownTone: 'danger',
      buyerClaim: '详情页写「食品级硅胶」，收到包装标注为 TPE，要求全额退款 78 元并承担退回运费。',
      merchantClaim: '商品为 TPE 材质但符合婴幼儿使用标准，已按 78 元补偿 20 元优惠券，不同意全额退款。',
      description: '买家收货后比对包装材质与详情页文案不一致，商家先提出补偿券，买家不接受并申请平台介入。',
      evidenceCount: 4, evidenceLabels: ['商品实拍', '包装标注', '聊天记录', '详情页截图'],
      product: { name: '婴儿硅胶软勺 2 支装', spec: '2 支 / 食品级', image: 'assets/products/p191.jpg' },
      timeline: [
        { title: '买家申请平台介入', by: '买家 沈亦然', time: '2026-12-14 10:02:11' },
        { title: '商家提交申诉材料（质检报告）', by: '商家 温言', time: '2026-12-14 10:31:40' },
        { title: '平台受理，进入仲裁队列', by: '系统', time: '2026-12-14 10:33:02' },
      ],
    },
    {
      afterSaleNo: 'AS20261213008', orderNo: 'SO202612130391', storeName: '山野食集旗舰店',
      type: 'RETURN_REFUND', status: 'REFUND_FAILED', reason: '退款失败 · 原路退回渠道异常',
      refundAmount: 178, buyer: '江照野', storeContact: '林晚',
      createTime: '2026-12-13 16:22:08', applyArbitrationTime: null,
      countdown: '—', countdownLabel: '无需倒计时 · 等待重试', countdownTone: 'idle',
      buyerClaim: '退货已签收，退款 3 天未到账，要求平台重新发起退款。',
      merchantClaim: '商家已确认收货并同意退款，失败原因为支付渠道返回「原交易已关闭」。',
      description: '退款单 RF20261214002 调用渠道失败，需平台重试退款或改为线下转账。',
      evidenceCount: 2, evidenceLabels: ['退货签收', '退款失败回执'],
      product: { name: '低温慢烤混合坚果礼盒 750g', spec: '750g / 礼盒装', image: 'assets/products/p148.jpg' },
      timeline: [
        { title: '退款调用失败：原交易已关闭', by: '系统', time: '2026-12-14 02:11:09' },
        { title: '商家确认收到退货', by: '商家 林晚', time: '2026-12-13 18:40:22' },
        { title: '买家寄回商品', by: '买家 江照野', time: '2026-12-13 17:05:36' },
      ],
    },
    {
      afterSaleNo: 'AS20261211005', orderNo: 'SO202612110284', storeName: '苔原户外装备',
      type: 'RETURN_REFUND', status: 'COMPLETED', reason: '七天无理由（已裁决）',
      refundAmount: 320, buyer: '周屿', storeContact: '顾行舟',
      createTime: '2026-12-11 09:18:40', applyArbitrationTime: '2026-12-11 15:02:00',
      countdown: '—', countdownLabel: '已于 12-12 裁决完成', countdownTone: 'idle',
      buyerClaim: '商品有异味，要求退货退款并承担退回运费。',
      merchantClaim: '商品已拆封使用，影响二次销售，仅同意退 50%。',
      description: '平台核验开箱视频后判定商品存在异味，支持买家全额退款。',
      evidenceCount: 3, evidenceLabels: ['开箱视频', '商品实拍', '物流面单'],
      product: { name: '露营钛杯 300ml 双层', spec: '300ml / 钛本色', image: 'assets/products/p287.jpg' },
      timeline: [
        { title: '平台裁决：支持买家，全额退款', by: '平台 周砚', time: '2026-12-12 10:12:00' },
        { title: '平台受理仲裁', by: '系统', time: '2026-12-11 15:03:11' },
        { title: '买家申请平台介入', by: '买家 周屿', time: '2026-12-11 15:02:00' },
      ],
    },
  ],

  afterSaleStatusLabel: {
    PENDING_MERCHANT: '待商家处理', WAIT_BUYER_RETURN: '待买家退货', BUYER_RETURNED: '待商家收货',
    MERCHANT_RECEIVED: '商家已收货', REFUNDING: '退款中', REFUND_FAILED: '退款失败',
    COMPLETED: '已完成', MERCHANT_REJECTED: '商家已拒绝', PLATFORM_PENDING: '平台介入中',
    PLATFORM_REJECTED: '平台已驳回', CANCELLED: '已取消',
  },
  afterSaleStatusTone: {
    PENDING_MERCHANT: 'warn', WAIT_BUYER_RETURN: 'warn', BUYER_RETURNED: 'warn',
    MERCHANT_RECEIVED: 'success', REFUNDING: 'primary', REFUND_FAILED: 'danger',
    COMPLETED: 'success', MERCHANT_REJECTED: 'danger', PLATFORM_PENDING: 'danger',
    PLATFORM_REJECTED: 'gray', CANCELLED: 'gray',
  },
  afterSaleTypeLabel: { REFUND_ONLY: '仅退款', RETURN_REFUND: '退货退款' },

  notifications: [
    { title: '南岛咖啡实验室提交入驻申请，待资质审核', time: '8 分钟前', unread: true, href: 'merchants.html' },
    { title: 'AS20261214001 进入仲裁队列，剩余 12:48:33', time: '26 分钟前', unread: true, href: 'after-sales.html' },
    { title: '商品「冷萃咖啡液 6 支装」主图含极限词', time: '1 小时前', unread: true, href: 'product-audits.html' },
    { title: '11 月佣金结算单已生成，待财务复核', time: '3 小时前', unread: false, href: '#' },
  ],
};
