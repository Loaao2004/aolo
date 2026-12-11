/* Aolo 买家端 V3.2 原型 · 单一 mock 数据源
 * 数据取自本地演示库（merchant01 店铺与商品），仅用于静态原型。
 */
window.DB = {
  categories: [
    { key: 'all', name: '全部', icon: 'grid' },
    { key: 'digital', name: '数码', icon: 'smartphone' },
    { key: 'appliance', name: '家用电器', icon: 'zap' },
    { key: 'clothing', name: '服饰', icon: 'shirt' },
    { key: 'beauty', name: '美妆个护', icon: 'sparkles' },
    { key: 'food', name: '食品生鲜', icon: 'apple' },
    { key: 'home', name: '家居生活', icon: 'sofa' },
    { key: 'sports', name: '运动户外', icon: 'dumbbell' },
    { key: 'baby', name: '母婴玩具', icon: 'baby' },
    { key: 'books', name: '图书文具', icon: 'book-open' },
    { key: 'auto', name: '汽车用品', icon: 'car' },
    { key: 'pets', name: '宠物用品', icon: 'paw-print' },
    { key: 'jewelry', name: '珠宝配饰', icon: 'gem' },
  ],

  /* 真实三级分类树（来自 /api/public/home，数量为演示库在售数） */
  categoryTree: [
    { key: 'digital', name: '数码', icon: 'smartphone', count: 36, groups: [
      { name: '手机', items: ['智能手机'] },
      { name: '电脑', items: ['笔记本电脑', '平板电脑', '显示器'] },
      { name: '音频', items: ['耳机', '音箱'] },
      { name: '智能穿戴', items: ['智能手表', '智能手环'] },
    ] },
    { key: 'appliance', name: '家用电器', icon: 'zap', count: 33, groups: [
      { name: '厨房电器', items: ['电饭煲', '空气炸锅', '料理机'] },
    ] },
    { key: 'clothing', name: '服饰', icon: 'shirt', count: 33, groups: [
      { name: '服装', items: ['男装', '女装'] },
      { name: '鞋包', items: ['运动鞋', '双肩包'] },
    ] },
    { key: 'beauty', name: '美妆个护', icon: 'sparkles', count: 33, groups: [
      { name: '护肤', items: ['面霜', '精华'] },
      { name: '彩妆', items: ['口红', '粉底液'] },
    ] },
    { key: 'food', name: '食品生鲜', icon: 'apple', count: 33, groups: [
      { name: '休闲食品', items: ['坚果炒货', '饼干糕点'] },
      { name: '粮油生鲜', items: ['大米', '水果'] },
    ] },
    { key: 'home', name: '家居生活', icon: 'sofa', count: 34, groups: [
      { name: '卧室用品', items: ['四件套', '枕头'] },
      { name: '厨房用品', items: ['炒锅', '餐具'] },
    ] },
    { key: 'sports', name: '运动户外', icon: 'dumbbell', count: 35, groups: [
      { name: '健身训练', items: ['瑜伽垫', '哑铃'] },
      { name: '户外装备', items: ['帐篷', '登山鞋'] },
    ] },
    { key: 'baby', name: '母婴玩具', icon: 'baby', count: 33, groups: [
      { name: '婴童用品', items: ['连体衣', '奶瓶'] },
      { name: '玩具', items: ['积木', '毛绒玩具'] },
    ] },
    { key: 'books', name: '图书文具', icon: 'book-open', count: 33, groups: [
      { name: '图书', items: ['文学小说', '少儿读物'] },
      { name: '文具', items: ['中性笔', '笔记本'] },
    ] },
    { key: 'auto', name: '汽车用品', icon: 'car', count: 33, groups: [
      { name: '车载电器', items: ['行车记录仪', '车载充电器'] },
      { name: '养护内饰', items: ['玻璃水', '手机支架'] },
    ] },
    { key: 'pets', name: '宠物用品', icon: 'paw-print', count: 33, groups: [
      { name: '宠物食品', items: ['猫粮', '狗粮'] },
      { name: '宠物日用', items: ['猫砂', '饮水机'] },
    ] },
    { key: 'jewelry', name: '珠宝配饰', icon: 'gem', count: 33, groups: [
      { name: '项链', items: ['银项链', '珍珠项链'] },
      { name: '手链', items: ['银手链', '珍珠手链'] },
    ] },
  ],

  products: [
    { id: 1, name: '华为 Mate 70 Pro', subtitle: '红枫原色影像，鸿蒙智能旗舰', img: 'assets/products/p001.jpg', category: 'digital', store: '极客数码旗舰店', price: 6499, originalPrice: 6999, tags: ['平台审核', '满99包邮'], sales: '2.3万', rating: 4.9, stock: 372, specs: { 版本: ['12GB+256GB', '12GB+512GB'], 颜色: ['曜石黑', '雪域白'] } },
    { id: 2, name: '小米 15 Pro', subtitle: '徕卡光学，骁龙旗舰', img: 'assets/products/p002.jpg', category: 'digital', store: '极客数码旗舰店', price: 5299, originalPrice: 5799, tags: ['平台审核', '满99包邮'], sales: '1.8万', rating: 4.9, stock: 286, specs: { 版本: ['12GB+256GB', '16GB+512GB'], 颜色: ['岩石灰', '云杉绿'] } },
    { id: 3, name: '荣耀 Magic7 Pro', subtitle: 'AI 鹰眼相机，青海湖电池', img: 'assets/products/p003.jpg', category: 'digital', store: '极客数码旗舰店', price: 5699, originalPrice: 6199, tags: ['平台审核', '满99包邮'], sales: '1.1万', rating: 4.8, stock: 208, specs: { 版本: ['12GB+256GB', '16GB+512GB'], 颜色: ['绒黑色', '雪域白'] } },
    { id: 4, name: 'OPPO Find X8 Pro', subtitle: '哈苏影像，天玑旗舰', img: 'assets/products/p004.png', category: 'digital', store: '极客数码旗舰店', price: 5999, originalPrice: 6499, tags: ['平台审核', '满99包邮'], sales: '9800', rating: 4.8, stock: 176, specs: { 版本: ['12GB+256GB', '16GB+512GB'], 颜色: ['星野黑', '云朵白'] } },
    { id: 5, name: '华为 MateBook X Pro', subtitle: '980 克超轻，3.1K 原色屏', img: 'assets/products/p006.jpg', category: 'digital', store: '极客数码旗舰店', price: 9999, originalPrice: 10999, tags: ['平台审核', '分期免息'], sales: '5600', rating: 4.9, stock: 96, specs: { 版本: ['Ultra 7 / 16GB / 1TB', 'Ultra 9 / 32GB / 1TB'], 颜色: ['雅川青', '宣白'] } },
    { id: 6, name: '格兰仕 5L 空气炸锅 KG50Y', subtitle: '无油低脂，一锅多用', img: 'assets/products/p068.jpg', category: 'appliance', store: '小家电精选专营店', price: 229, originalPrice: 299, tags: ['满99包邮', '7天无理由'], sales: '3.6万', rating: 4.7, stock: 512, specs: { 容量: ['5L'], 颜色: ['奶油白'] } },
    { id: 7, name: '苏泊尔 不粘炒锅 32cm', subtitle: '少油烟，不粘易清洗', img: 'assets/products/p191.jpg', category: 'home', store: '家居生活旗舰店', price: 299, originalPrice: 369, tags: ['满99包邮', '7天无理由'], sales: '2.9万', rating: 4.8, stock: 344, specs: { 口径: ['30cm', '32cm'], 类型: ['含盖'] } },
    { id: 8, name: '康宁 玻璃餐具套装 10 件', subtitle: '耐热玻璃，通透质感', img: 'assets/products/p203.jpg', category: 'home', store: '家纺睡眠生活馆', price: 399, originalPrice: 499, tags: ['满99包邮', '平台审核'], sales: '8600', rating: 4.8, stock: 158, specs: { 套装: ['10 件套'], 风格: ['透明'] } },
    { id: 9, name: '珀莱雅 双抗精华 30ml', subtitle: '抗氧抗糖，通透亮肤', img: 'assets/products/p126.jpg', category: 'beauty', store: '护肤专营店', price: 269, originalPrice: 329, tags: ['正品保障', '满99包邮'], sales: '5.2万', rating: 4.8, stock: 620, specs: { 规格: ['30ml', '50ml'] } },
    { id: 10, name: '科颜氏 高保湿面霜 50ml', subtitle: '冰川保护蛋白，长效保湿', img: 'assets/products/p124.jpg', category: 'beauty', store: '护肤专营店', price: 319, originalPrice: 380, tags: ['正品保障', '满99包邮'], sales: '4.4万', rating: 4.9, stock: 410, specs: { 规格: ['50ml', '125ml'] } },
    { id: 11, name: '阮仕珍珠 珍珠手链', subtitle: '淡水珍珠，莹润光泽之选', img: 'assets/products/p419.jpg', category: 'jewelry', store: '珍珠饰品专营店', price: 499, originalPrice: 599, tags: ['平台审核', '正品保障'], sales: '3200', rating: 4.9, stock: 584, specs: { 长度: ['40cm', '45cm'], 颜色: ['银色', '金色'] } },
    { id: 12, name: '萨洛蒙 越野跑鞋 XA Pro 3D', subtitle: '全地形抓地，稳定支撑', img: 'assets/products/p251.jpg', category: 'sports', store: '瑜伽生活馆', price: 1099, originalPrice: 1299, tags: ['满99包邮', '7天无理由'], sales: '7600', rating: 4.8, stock: 132, specs: { 尺码: ['40', '41', '42', '43'], 颜色: ['岩石灰', '黑色'] } },
    { id: 13, name: '小米米家宠物饮水机', subtitle: '无线续航，畅饮健康水', img: 'assets/products/p383.jpg', category: 'pets', store: '猫粮优选专营店', price: 199, originalPrice: 249, tags: ['满99包邮', '平台审核'], sales: '1.6万', rating: 4.7, stock: 268, specs: { 容量: ['2L'], 颜色: ['白色'] } },
    { id: 14, name: '洽洽 小黄袋每日坚果 780g', subtitle: '每日一袋，混合坚果', img: 'assets/products/p148.jpg', category: 'food', store: '零食优选旗舰店', price: 129, originalPrice: 169, tags: ['满99包邮', '48小时发货'], sales: '8.8万', rating: 4.8, stock: 900, specs: { 规格: ['780g / 30 袋'] } },
    { id: 15, name: '沃隆 每日坚果 750g', subtitle: '六种坚果，科学配比', img: 'assets/products/p149.jpg', category: 'food', store: '零食优选旗舰店', price: 149, originalPrice: 189, tags: ['满99包邮', '48小时发货'], sales: '6.1万', rating: 4.8, stock: 760, specs: { 规格: ['750g / 30 袋'] } },
    { id: 16, name: '疆果果 新疆阿克苏苹果 5kg', subtitle: '冰糖心，脆甜多汁', img: 'assets/products/p179.jpg', category: 'food', store: '鲜果时光生活馆', price: 59.9, originalPrice: 79.9, tags: ['产地直发', '满99包邮'], sales: '4.9万', rating: 4.7, stock: 480, specs: { 规格: ['5kg 中果', '5kg 大果'] } },
    { id: 17, name: '李宁 运动双肩包', subtitle: '轻量防泼水，通勤运动两用', img: 'assets/products/p107.jpg', category: 'clothing', store: '运动潮流专营店', price: 239, originalPrice: 299, tags: ['满99包邮', '7天无理由'], sales: '1.2万', rating: 4.7, stock: 210, specs: { 颜色: ['黑色', '白色'] } },
    { id: 18, name: '澳捷尔 泰迪熊公仔', subtitle: '柔软亲肤，陪伴成长', img: 'assets/products/p287.jpg', category: 'baby', store: '婴童生活馆', price: 79, originalPrice: 99, tags: ['满99包邮', '平台审核'], sales: '2.6万', rating: 4.8, stock: 360, specs: { 尺寸: ['40cm', '60cm'] } },
    { id: 19, name: '广博 软抄本 A5', subtitle: '顺滑纸张，日常记录', img: 'assets/products/p323.jpg', category: 'books', store: '文具优选生活馆', price: 3.5, originalPrice: 5, tags: ['48小时发货', '7天无理由'], sales: '8.1万', rating: 4.6, stock: 1200, specs: { 规格: ['A5 / 60页', 'A5 / 100页'] } },
    { id: 20, name: '尼绅 磁吸车载支架', subtitle: '稳固吸附，单手取放', img: 'assets/products/p359.jpg', category: 'auto', store: '车品养护生活馆', price: 59, originalPrice: 79, tags: ['满99包邮', '平台审核'], sales: '3.1万', rating: 4.7, stock: 540, specs: { 颜色: ['黑色', '银色'] } },
  ],

  seckill: [
    { productId: 1, price: 5069.22, original: 6499, total: 200, left: 129 },
    { productId: 2, price: 4133.22, original: 5299, total: 200, left: 139 },
    { productId: 3, price: 4445.22, original: 5699, total: 200, left: 142 },
    { productId: 4, price: 4679.22, original: 5999, total: 200, left: 157 },
  ],

  stores: [
    { name: '极客数码旗舰店', category: '数码 · 手机 / 电脑', count: 128, rating: 4.9, desc: '平台审核 · 全国联保 · 48 小时发货', images: ['assets/products/p001.jpg', 'assets/products/p002.jpg'] },
    { name: '家居生活旗舰店', category: '家居 · 厨具 / 餐具', count: 96, rating: 4.8, desc: '品质家居 · 满 99 包邮 · 7 天无理由', images: ['assets/products/p191.jpg', 'assets/products/p203.jpg'] },
    { name: '护肤专营店', category: '美妆 · 护肤 / 精华', count: 64, rating: 4.9, desc: '正品保障 · 假一赔十 · 极速退款', images: ['assets/products/p126.jpg', 'assets/products/p124.jpg'] },
    { name: '珍珠饰品专营店', category: '珠宝 · 珍珠 / 饰品', count: 42, rating: 4.9, desc: '淡水珍珠 · 证书齐全 · 礼盒包装', images: ['assets/products/p419.jpg', 'assets/products/p001.jpg'] },
  ],

  orders: [
    {
      no: 'O202612101241324617710', time: '2026-12-10 12:41', store: '极客数码旗舰店',
      status: '待发货', statusKey: 'toship',
      items: [{ name: '华为 Mate 70 Pro', img: 'assets/products/p001.jpg', spec: '曜石黑 / 12GB+256GB', qty: 1, price: 5069.22 }],
      total: 5069.22, discount: 0, actions: ['申请售后', '查看详情'],
    },
    {
      no: 'O202612101217238245573', time: '2026-12-10 12:17', store: '珍珠饰品专营店',
      status: '待发货', statusKey: 'toship',
      items: [
        { name: '阮仕珍珠 珍珠手链', img: 'assets/products/p419.jpg', spec: '银色 / 40cm', qty: 1, price: 499 },
        { name: '阮仕珍珠 珍珠手链', img: 'assets/products/p419.jpg', spec: '金色 / 45cm', qty: 1, price: 648.7 },
      ],
      total: 692.60, discount: 60, actions: ['申请售后', '查看详情'],
    },
    {
      no: 'O202612101100001234567', time: '2026-12-10 11:00', store: '极客数码旗舰店',
      status: '待付款', statusKey: 'unpaid',
      items: [{ name: '小米 15 Pro', img: 'assets/products/p002.jpg', spec: '云杉绿 / 12GB+256GB', qty: 1, price: 5299 }],
      total: 5299, discount: 0, actions: ['取消订单', '去支付'],
    },
    {
      no: 'O202612091000090001', time: '2026-12-09 10:00', store: '极客数码旗舰店',
      status: '已完成', statusKey: 'done',
      items: [{ name: '华为 MateBook X Pro', img: 'assets/products/p006.jpg', spec: '雅川青 / Ultra 7 / 16GB / 1TB', qty: 1, price: 9999 }],
      total: 9999, discount: 0, actions: ['再次购买', '去评价'],
    },
  ],

  afterSales: [
    {
      no: 'AS202612101241457635965', time: '2026-12-10 12:41', store: '极客数码旗舰店',
      status: '待商家处理', statusKey: 'pending', type: '仅退款', reason: '七天无理由退货', refund: 5069.22,
      items: [{ name: '华为 Mate 70 Pro', img: 'assets/products/p001.jpg', spec: '曜石黑 / 12GB+256GB', qty: 1 }],
      actions: ['查看详情', '撤销申请'],
    },
    {
      no: 'AS202612101419495280109', time: '2026-12-10 14:19', store: '极客数码旗舰店',
      status: '退款中', statusKey: 'refunding', type: '仅退款', reason: '商品与描述不符', refund: 5299,
      items: [{ name: '小米 15 Pro', img: 'assets/products/p002.jpg', spec: '云杉绿 / 12GB+256GB', qty: 1 }],
      actions: ['查看详情'],
    },
    {
      no: 'AS202612081010101010101', time: '2026-12-08 10:10', store: '护肤专营店',
      status: '已完成', statusKey: 'done', type: '退货退款', reason: '包装破损', refund: 269,
      items: [{ name: '珀莱雅 双抗精华 30ml', img: 'assets/products/p126.jpg', spec: '30ml', qty: 1 }],
      actions: ['查看详情', '再次购买'],
    },
  ],

  user: {
    name: '林小满', account: 'buyer01', phone: '138****0001', level: 'Aolo 会员',
    couponCount: 6, favoriteCount: 12, footprintCount: 28, reviewCount: 4,
    orderCounts: { unpaid: 1, toship: 2, toshipReceive: 0, toreview: 4 },
  },

  reviews: [
    { user: '陈**', rating: 5, date: '2026-12-08', spec: '曜石黑 / 12GB+256GB', text: '拍照很稳，系统流畅，包装严实，第二天就发货了。' },
    { user: '吴**', rating: 5, date: '2026-12-05', spec: '雪域白 / 12GB+512GB', text: '手感很好，屏幕通透，平台审核过的店确实靠谱。' },
    { user: '周**', rating: 4, date: '2026-11-30', spec: '曜石黑 / 12GB+256GB', text: '整体满意，续航不错，就是充电头需要单独买。' },
  ],
};
