import fs from 'node:fs/promises';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { catalog } from './catalog.mjs';
import { buildExtras } from './extras.mjs';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const OUTPUT = path.join(ROOT, 'docker/mysql-init/02-demo-data.sql');
const manifest = JSON.parse(await fs.readFile(path.join(__dirname, 'image-manifest.json'), 'utf8'));
const taxonomy = JSON.parse(await fs.readFile(path.join(__dirname, 'categories.json'), 'utf8'));

const MEMBER_PASSWORD = '$2a$10$IJJ.9sxPvDV18.2H2gmGdePxgbCqZ87eVCtlPQVuPCJYaT1tgRofe';
const MERCHANT_PASSWORD = '$2a$10$8EalctorIFF.kIKA2.p.a.ZbfT24YGw.ZPNXqJfrIjuU7NXxqNy9K';

const TOP_SLUG = {
  1: 'digital', 16: 'appliance', 22: 'apparel', 29: 'beauty', 36: 'food', 43: 'home',
  50: 'sports', 57: 'baby', 64: 'books', 71: 'auto', 78: 'pets', 85: 'jewelry'
};

const BANNER_FILES = (manifest.banners || []).map((item) => item.file);
const FALLBACKS = manifest.fallbacks || {};

let state = 20261209;
const random = () => {
  state = (state * 1103515245 + 12345) % 2147483648;
  return state / 2147483648;
};
const pick = (items) => items[Math.floor(random() * items.length)];
const int = (min, max) => min + Math.floor(random() * (max - min + 1));

const BASE = Date.UTC(2026, 11, 10, 11, 0, 0);
const fmt = (date) => {
  const d = new Date(date);
  const pad = (v) => String(v).padStart(2, '0');
  return `${d.getUTCFullYear()}-${pad(d.getUTCMonth() + 1)}-${pad(d.getUTCDate())} `
    + `${pad(d.getUTCHours())}:${pad(d.getUTCMinutes())}:${pad(d.getUTCSeconds())}`;
};
const ago = (days, hours = 0) => fmt(BASE - days * 86400000 - hours * 3600000);
const later = (days, hours = 0) => fmt(BASE + days * 86400000 + hours * 3600000);
const sqlDate = (value) => (value ? `'${value}'` : 'NULL');

const esc = (value) => String(value ?? '')
  .replace(/\\/g, '\\\\')
  .replace(/'/g, "''");
const q = (value) => `'${esc(value)}'`;
const money = (value) => Number(value || 0).toFixed(2);

const statements = [];
const section = (name) => statements.push(`\n-- ----------------------------\n-- ${name}\n-- ----------------------------`);

function insert(table, columns, rows, chunkSize = 150) {
  if (!rows.length) return;
  for (let start = 0; start < rows.length; start += chunkSize) {
    const chunk = rows.slice(start, start + chunkSize);
    const values = chunk.map((row) => `(${row.join(',')})`).join(',\n');
    statements.push(`INSERT INTO \`${table}\` (${columns.map((c) => `\`${c}\``).join(', ')}) VALUES\n${values};`);
  }
}

/** ---------- 商家、店铺、商品 ---------- */
const stores = [];
const products = [];
let storeId = 0;
let productId = 0;

for (const top of catalog) {
  for (const store of top.stores) {
    storeId += 1;
    stores.push({
      id: storeId,
      topId: top.topCategoryId,
      topName: top.topCategoryName,
      name: store.name,
      description: store.description,
      logo: `/demo/logos/store-${String(storeId).padStart(2, '0')}.svg`,
      shippingFee: [6, 8, 10][storeId % 3],
      threshold: [99, 129, 199][storeId % 3]
    });
    for (const product of store.products) {
      productId += 1;
      const key = `p${String(productId).padStart(3, '0')}`;
      const image = manifest.products[key]?.file || `demo/${TOP_SLUG[top.topCategoryId]}/${key}.jpg`;
      products.push({
        id: productId,
        key,
        storeId,
        merchantId: storeId,
        topId: top.topCategoryId,
        name: product.name,
        brand: product.brand,
        categoryId: product.categoryId,
        price: Number(product.price),
        subtitle: product.subtitle,
        image: `/${image}`
      });
    }
  }
}

// 补齐商品：每个三级分类补到 12 件（新分类整类生成）
const extras = buildExtras(catalog);
for (const extra of extras) {
  const image = manifest.products[extra.key]?.file
    || `demo/${TOP_SLUG[extra.topId] || 'other'}/${extra.key}.jpg`;
  products.push({ ...extra, image: `/${image}` });
}

const topSlugOf = (topId) => TOP_SLUG[topId] || 'other';
const htmlEscape = (value) => String(value)
  .replace(/&/g, '&amp;')
  .replace(/</g, '&lt;')
  .replace(/>/g, '&gt;');

for (const product of products) {
  const profile = product.id % 43;
  // 审核/下架样本只保留在原始目录商品（id<=432），扩充商品全部在售
  const canDraft = product.id > 20 && product.id <= 432;
  if (canDraft && profile === 0) {
    product.auditStatus = 'PENDING';
    product.saleStatus = 'OFF_SHELF';
  } else if (canDraft && profile === 1) {
    product.auditStatus = 'REJECTED';
    product.saleStatus = 'OFF_SHELF';
  } else if (canDraft && profile === 2) {
    product.auditStatus = 'APPROVED';
    product.saleStatus = 'OFF_SHELF';
  } else {
    product.auditStatus = 'APPROVED';
    product.saleStatus = 'ON_SALE';
  }
  product.detailHtml = `<p>${htmlEscape(product.subtitle)}</p>`
    + `<p>品牌：${htmlEscape(product.brand)}。正品保障，假一赔十；图片仅供参考，请以实物为准。</p>`
    + `<p><img src="${product.image}" alt="${htmlEscape(product.name)}" style="max-width:100%"/></p>`;
}

/** ---------- SKU ---------- */
const skus = [];
let skuId = 0;

function variantSet(product) {
  const top = product.topId;
  const cat = product.categoryId;
  if (top === 64 && (cat === 66 || cat === 67)) {
    return [
      { spec: { 装帧: '平装' }, text: '平装', inc: 0 },
      { spec: { 装帧: '精装' }, text: '精装', inc: 0.35 }
    ];
  }
  if (top === 22) {
    if (cat === 132 || cat === 133) {
      const colors = ['黑色', '米白', '卡其'];
      return [0, 1, 2].map((i) => ({
        spec: { 颜色: colors[i] }, text: colors[i], inc: i * 0.1
      }));
    }
    const colors = ['黑色', '白色', '藏青'];
    const sizes = cat === 27 ? ['40', '41', '42', '43'] : ['M', 'L', 'XL', '2XL'];
    return [0, 1, 2].map((i) => ({
      spec: { 颜色: colors[i], 尺码: sizes[i % sizes.length] },
      text: `${colors[i]} / ${sizes[i % sizes.length]}`,
      inc: i * 0.1
    }));
  }
  if (top === 57 && (cat === 59 || cat === 60)) {
    const colors = ['奶油白', '浅粉', '云灰'];
    const sizes = ['59', '66', '73', '80'];
    return [0, 1].map((i) => ({
      spec: { 颜色: colors[i], 尺码: sizes[i % sizes.length] },
      text: `${colors[i]} / ${sizes[i % sizes.length]}码`,
      inc: i * 0.12
    }));
  }
  if (top === 36 || top === 78) {
    return [
      { spec: { 规格: '标准装' }, text: '标准装', inc: 0 },
      { spec: { 规格: '家庭装' }, text: '家庭装', inc: 0.25 }
    ];
  }
  if (top === 29) {
    if (cat === 142 || cat === 143) {
      return [
        { spec: { 规格: '50ml' }, text: '50ml', inc: 0 },
        { spec: { 规格: '100ml' }, text: '100ml', inc: 0.45 }
      ];
    }
    if (cat === 145 || cat === 146) {
      return [
        { spec: { 规格: '400ml' }, text: '400ml', inc: 0 },
        { spec: { 规格: '750ml' }, text: '750ml', inc: 0.3 }
      ];
    }
    return [
      { spec: { 规格: '30ml' }, text: '30ml', inc: 0 },
      { spec: { 规格: '50ml' }, text: '50ml', inc: 0.4 }
    ];
  }
  if (top === 1) {
    if (cat === 3 || cat === 8 || cat === 9) {
      const colors = ['曜石黑', '雪域白', '雅川青'];
      const versions = cat === 3 ? ['12GB+256GB', '12GB+512GB', '16GB+1TB'] : ['16GB+512GB', '32GB+1TB'];
      return [0, 1, 2].slice(0, versions.length).map((i) => ({
        spec: { 颜色: colors[i], 版本: versions[i] },
        text: `${colors[i]} / ${versions[i]}`,
        inc: i * 0.15
      }));
    }
    if (cat === 21) {
      return [
        { spec: { 尺寸: '27英寸' }, text: '27英寸', inc: 0 },
        { spec: { 尺寸: '32英寸' }, text: '32英寸', inc: 0.3 }
      ];
    }
    if (cat === 14 || cat === 15) {
      return [
        { spec: { 颜色: '黑色', 表带: '氟橡胶' }, text: '黑色 / 氟橡胶', inc: 0 },
        { spec: { 颜色: '银色', 表带: '金属' }, text: '银色 / 金属', inc: 0.2 }
      ];
    }
    return [
      { spec: { 颜色: '黑色' }, text: '黑色', inc: 0 },
      { spec: { 颜色: '白色' }, text: '白色', inc: 0.08 }
    ];
  }
  if (top === 16) {
    return [
      { spec: { 颜色: '白色', 容量: '标准容量' }, text: '白色 / 标准容量', inc: 0 },
      { spec: { 颜色: '钛金灰', 容量: '大容量' }, text: '钛金灰 / 大容量', inc: 0.25 }
    ];
  }
  if (top === 43) {
    const colors = ['米白', '浅灰', '雾蓝'];
    const sizes = ['标准尺寸', '加大尺寸'];
    return [0, 1].map((i) => ({
      spec: { 颜色: colors[i], 尺寸: sizes[i] },
      text: `${colors[i]} / ${sizes[i]}`,
      inc: i * 0.18
    }));
  }
  if (top === 50) {
    return [
      { spec: { 颜色: '黑色', 规格: '标准' }, text: '黑色 / 标准', inc: 0 },
      { spec: { 颜色: '灰色', 规格: '进阶' }, text: '灰色 / 进阶', inc: 0.2 }
    ];
  }
  if (top === 71) {
    return [
      { spec: { 颜色: '黑色' }, text: '黑色', inc: 0 },
      { spec: { 颜色: '银色' }, text: '银色', inc: 0.1 }
    ];
  }
  if (top === 85) {
    if ([222, 223, 224].includes(cat)) {
      return [
        { spec: { 颜色: '金色', 圈号: '12号' }, text: '金色 / 12号', inc: 0 },
        { spec: { 颜色: '银色', 圈号: '15号' }, text: '银色 / 15号', inc: 0.25 }
      ];
    }
    if ([226, 227, 228].includes(cat)) {
      return [
        { spec: { 材质: '925银' }, text: '925银', inc: 0 },
        { spec: { 材质: '足金' }, text: '足金', inc: 0.6 }
      ];
    }
    if ([230, 231, 232].includes(cat)) {
      return [
        { spec: { 颜色: '金色' }, text: '金色', inc: 0 },
        { spec: { 颜色: '银色' }, text: '银色', inc: 0.1 }
      ];
    }
    return [
      { spec: { 颜色: '银色', 长度: '40cm' }, text: '银色 / 40cm', inc: 0 },
      { spec: { 颜色: '金色', 长度: '45cm' }, text: '金色 / 45cm', inc: 0.3 }
    ];
  }
  return [
    { spec: { 规格: '标准' }, text: '标准', inc: 0 },
    { spec: { 规格: '升级' }, text: '升级', inc: 0.2 }
  ];
}

for (const product of products) {
  product.skuIds = [];
  for (const variant of variantSet(product)) {
    skuId += 1;
    const price = Math.round(product.price * (1 + variant.inc) * 100) / 100;
    skus.push({
      id: skuId,
      productId: product.id,
      code: `SKU${String(skuId).padStart(6, '0')}`,
      specJson: JSON.stringify(variant.spec),
      specText: variant.text,
      price,
      stock: int(60, 600)
    });
    product.skuIds.push(skuId);
  }
  const prices = product.skuIds.map((id) => skus.find((s) => s.id === id).price);
  product.minPrice = Math.min(...prices);
  product.maxPrice = Math.max(...prices);
}

/** ---------- 会员 ---------- */
const memberRows = [];
const addressRows = [];
const members = [];
const memberNames = ['王小明', '李静', '张伟', '刘芳', '陈晨', '赵磊', '周敏', '吴桐'];
const cities = [
  ['广东省', '深圳市', '南山区', '科技园南区 1 号楼 101 室'],
  ['上海市', '上海市', '浦东新区', '张江高科 88 号 5 栋 302'],
  ['北京市', '北京市', '朝阳区', '望京 SOHO T1 1808'],
  ['浙江省', '杭州市', '西湖区', '文三路 100 号 2 单元 601'],
  ['江苏省', '南京市', '鼓楼区', '中山北路 66 号 1202'],
  ['四川省', '成都市', '高新区', '天府三街 199 号 8 栋 901'],
  ['湖北省', '武汉市', '洪山区', '光谷大道 77 号 3 栋 502'],
  ['陕西省', '西安市', '雁塔区', '高新路 25 号 6 层']
];

for (let i = 1; i <= 8; i += 1) {
  members.push({
    id: i,
    username: `buyer${String(i).padStart(2, '0')}`,
    nickname: i === 1 ? '林小满' : `${memberNames[i - 1]}的账号`,
    phone: `138000000${String(i).padStart(2, '0')}`
  });
  memberRows.push([
    i, q(members[i - 1].username), q(MEMBER_PASSWORD), q(members[i - 1].nickname),
    q(''), q(members[i - 1].phone), q('NORMAL'), sqlDate(ago(60 - i, 2)), sqlDate(ago(2, i))
  ]);
  for (let a = 0; a < 2; a += 1) {
    const city = cities[(i + a - 1) % cities.length];
    addressRows.push([
      (i - 1) * 2 + a + 1, i, q(memberNames[(i + a - 1) % memberNames.length]),
      q(`1380000${String(i).padStart(2, '0')}${String(a + 1).padStart(2, '0')}`),
      q(city[0]), q(city[1]), q(city[2]), q(city[3]),
      a === 0 ? 1 : 0, sqlDate(ago(55 - i, 1)), sqlDate(ago(10, i + a))
    ]);
  }
}

// API 回归写入账号（tests/api 固定使用 id 9 / 默认地址 17）
memberRows.push([
  9, q('wbqa01'), q(MEMBER_PASSWORD), q('API回归买家'), q(''), q('13800000009'), q('NORMAL'),
  sqlDate('2026-12-10 13:00:00'), sqlDate('2026-12-10 13:00:00')
]);
addressRows.push([
  17, 9, q('API回归'), q('13800000009'), q('上海市'), q('上海市'), q('浦东新区'), q('测试路 1 号'),
  1, sqlDate('2026-12-10 13:00:00'), sqlDate('2026-12-10 13:00:00')
]);

/** ---------- 商家与店铺 ---------- */
const merchantRows = [];
const merchantUserRows = [];
const storeRows = [];
const contactNames = ['陈经理', '林经理', '王经理', '周经理', '赵经理', '孙经理'];

for (const store of stores) {
  const merchantName = store.name.replace(/(旗舰店|专营店|生活馆|优选店|官方店)$/, '') || store.name;
  merchantRows.push([
    store.id, q(`M20261209${String(store.id).padStart(4, '0')}`), q(merchantName),
    q(contactNames[store.id % contactNames.length]), q(`1390000${String(store.id).padStart(4, '0')}`),
    q(`91310000MA1FL${String(store.id).padStart(4, '0')}`), q(store.logo),
    store.id, q('APPROVED'), q('资质齐全，审核通过'), sqlDate(ago(40 - (store.id % 20), 2)),
    sqlDate(ago(45, 1)), sqlDate(ago(1, store.id % 9)), 0
  ]);
  merchantUserRows.push([
    store.id, store.id, q(`merchant${String(store.id).padStart(2, '0')}`),
    q(MERCHANT_PASSWORD), q('MERCHANT_ADMIN'), q('NORMAL'),
    sqlDate(ago(45, 1)), sqlDate(ago(1, 1))
  ]);
  storeRows.push([
    store.id, store.id, q(store.name), q(store.logo), q(store.description),
    q('OPEN'), money(store.shippingFee), money(store.threshold),
    sqlDate(ago(44, 2)), sqlDate(ago(1, store.id % 8)), 0
  ]);
}

// 商家 1 额外两个子账号
merchantUserRows.push([
  37, 1, q('mgr01'), q(MERCHANT_PASSWORD), q('MERCHANT_MANAGER'), q('NORMAL'),
  sqlDate(ago(30, 3)), sqlDate(ago(2, 1))
]);
merchantUserRows.push([
  38, 1, q('sub01'), q(MERCHANT_PASSWORD), q('MERCHANT_STAFF'), q('NORMAL'),
  sqlDate(ago(30, 2)), sqlDate(ago(2, 2))
]);

/** ---------- 商品与 SKU ---------- */
const productRows = [];
const skuRows = [];
const productImageRows = [];

for (const product of products) {
  const auditTime = product.auditStatus === 'PENDING'
    ? 'NULL'
    : sqlDate(ago(30 - (product.id % 20), 3));
  productRows.push([
    product.id, product.storeId, product.merchantId, product.categoryId,
    q(product.name), q(product.subtitle), q(product.image), q(product.detailHtml),
    money(product.minPrice), money(product.maxPrice), q(product.auditStatus), q(''),
    auditTime, q(product.saleStatus),
    product.saleStatus === 'ON_SALE' ? sqlDate(ago(20 - (product.id % 12), 4)) : 'NULL',
    sqlDate(ago(35, 4)), sqlDate(ago(1, product.id % 12)), 0
  ]);

  const allImages = [product.image];
  const fallback = FALLBACKS[topSlugOf(product.topId)] || [];
  for (const item of fallback.slice(0, 2)) {
    if (!allImages.includes(`/${item.file}`)) allImages.push(`/${item.file}`);
  }
  allImages.slice(0, 3).forEach((url, index) => {
    productImageRows.push([
      productImageRows.length + 1, product.id, q(url), q(url.replace(/^\//, '')),
      q('LOCAL'), index + 1, sqlDate(ago(30, index))
    ]);
  });
}

for (const sku of skus) {
  skuRows.push([
    sku.id, sku.productId, q(sku.code), q(sku.specJson), q(sku.specText),
    money(sku.price), sku.stock, 0, q('NORMAL'), sqlDate(ago(30, 2)), sqlDate(ago(1, 1))
  ]);
}

/** ---------- Banner ---------- */
const bannerRows = [];
const bannerTitles = ['全场好物 · 品质优选', '品牌闪购 · 限时特惠', '焕新季 · 至高满减', '会员专享 · 积分好礼'];
for (let i = 0; i < Math.min(4, BANNER_FILES.length); i += 1) {
  bannerRows.push([
    i + 1, q(bannerTitles[i]), q(`/${BANNER_FILES[i]}`), q(`/products/${Math.min(products.length, 1 + i * 3)}`),
    q('HOME_TOP'), (i + 1) * 10, q(i === 3 ? 'DISABLED' : 'ENABLED'),
    sqlDate(ago(10, 1)), sqlDate(later(60, 1)), 1, sqlDate(ago(10, 1)), sqlDate(ago(1, 1))
  ]);
}

/** ---------- 优惠券 ---------- */
const couponRows = [];
const couponDefs = [
  [1, '全场满300减30', 'PLATFORM', null, 300, 30, 1000, 186, 1],
  [2, '新人满99减10', 'PLATFORM', null, 99, 10, 500, 92, 1],
  [3, '数码满1000减100', 'PLATFORM', null, 1000, 100, 300, 57, 1],
  [4, '满500减50', 'PLATFORM', null, 500, 50, 600, 121, 2],
  [5, '满2000减200', 'PLATFORM', null, 2000, 200, 200, 33, 1],
  [6, '奥洛数码专享券', 'STORE', 1, 500, 60, 300, 48, 2],
  [7, '家电满800减80', 'STORE', 5, 800, 80, 200, 26, 1],
  [8, '服饰满200减20', 'STORE', 9, 200, 20, 400, 75, 2]
];
for (const [id, name, scope, storeIdValue, threshold, discount, total, claimed, perLimit] of couponDefs) {
  couponRows.push([
    id, q(`C20261209${String(id).padStart(4, '0')}`), q(name), q('FULL_REDUCTION'), q(scope),
    storeIdValue === null ? 'NULL' : storeIdValue, money(threshold), money(discount),
    total, claimed, perLimit, sqlDate(ago(12, 1)), sqlDate(later(45, 1)),
    q('ACTIVE'), q(scope === 'STORE' ? '仅限本店铺商品使用，单笔订单限用一张' : '全场通用，单笔订单限用一张'), 1, sqlDate(ago(12, 1)), sqlDate(ago(1, 1))
  ]);
}

/** ---------- 订单、支付、售后、佣金 ---------- */
const orderMainRows = [];
const orderSubRows = [];
const orderItemRows = [];
const paymentRows = [];
const refundRows = [];
const afterSaleRows = [];
const afterSaleItemRows = [];
const afterSaleLogRows = [];
const commissionRows = [];
const reviewRows = [];

const skuById = new Map(skus.map((sku) => [sku.id, sku]));
const productById = new Map(products.map((p) => [p.id, p]));
const productsByStore = new Map();
for (const product of products) {
  if (!productsByStore.has(product.storeId)) productsByStore.set(product.storeId, []);
  productsByStore.get(product.storeId).push(product);
}
const storeById = new Map(stores.map((store) => [store.id, store]));
const addressByMember = new Map();
for (const row of addressRows) {
  if (!addressByMember.has(row[1])) addressByMember.set(row[1], row);
}

const completedSubs = [];
const refundedSubs = [];
let subId = 0;
let itemId = 0;
let paymentSeq = 0;
let refundSeq = 0;
let afterSaleSequence = 0;
let refundAfterSaleSequence = 0;

function addressText(row) {
  return { name: String(row[2]).replace(/^'|'$/g, ''), phone: String(row[3]).replace(/^'|'$/g, ''), province: String(row[4]).replace(/^'|'$/g, ''), city: String(row[5]).replace(/^'|'$/g, ''), district: String(row[6]).replace(/^'|'$/g, ''), detail: String(row[7]).replace(/^'|'$/g, '') };
}

for (let i = 1; i <= 360; i += 1) {
  const memberId = ((i - 1) % 8) + 1;
  const address = addressText(addressByMember.get(memberId));
  const storeCount = i % 5 === 0 ? 2 : 1;
  const chosenStores = [];
  if (i <= 12 && i % 3 === 0) {
    chosenStores.push(storeById.get(1));
  }
  while (chosenStores.length < storeCount) {
    const candidate = stores[int(0, stores.length - 1)];
    if (!chosenStores.some((s) => s.id === candidate.id)) chosenStores.push(candidate);
  }

  const isClosed = i > 260 && i <= 320;
  const isRefunded = i > 320;
  const isCompleted = i > 120 && i <= 260;
  const isShipped = i > 80 && i <= 120;
  const days = i <= 12 ? 0 : int(1, 25);
  const createTime = i <= 12 ? ago(0, int(1, 9)) : ago(days, int(1, 20));
  const mainStatus = isClosed ? 'CLOSED' : (isRefunded ? 'REFUNDED' : (isCompleted ? 'COMPLETED' : 'PAID'));

  let totalAmount = 0;
  let shippingTotal = 0;
  const subs = [];

  for (const store of chosenStores) {
    const pool = (productsByStore.get(store.id) || []).filter((p) => p.saleStatus === 'ON_SALE');
    const source = pool.length ? pool : (productsByStore.get(store.id) || []);
    const itemCount = int(1, Math.min(2, source.length));
    const picked = [];
    while (picked.length < itemCount) {
      const candidate = source[int(0, source.length - 1)];
      if (!picked.some((p) => p.id === candidate.id)) picked.push(candidate);
    }
    const items = picked.map((product) => {
      const sku = skuById.get(product.skuIds[int(0, product.skuIds.length - 1)]);
      const quantity = int(1, 2);
      return { product, sku, quantity, total: sku.price * quantity };
    });
    const goodsTotal = items.reduce((sum, item) => sum + item.total, 0);
    const shipping = goodsTotal >= store.threshold ? 0 : store.shippingFee;
    const payAmount = goodsTotal + shipping;
    totalAmount += goodsTotal;
    shippingTotal += shipping;
    subId += 1;
    subs.push({ id: subId, store, items, goodsTotal, shipping, payAmount });
  }

  const payAmount = totalAmount + shippingTotal;
  const payTime = isClosed ? null : ago(days, Math.max(0, 9 - (i % 6)));
  const closeTime = isClosed ? ago(days, 1) : null;
  const receiverName = address.name;
  const receiverPhone = address.phone;

  orderMainRows.push([
    i, q(`O20261209${String(100000 + i)}`), q(`seed-v3-${i}`), memberId,
    money(totalAmount), money(shippingTotal), money(payAmount), 'NULL', money(0),
    q(mainStatus), sqlDate(payTime), sqlDate(closeTime),
    q(isClosed ? (i % 2 ? '超时未支付' : '买家取消') : ''),
    q(receiverName), q(receiverPhone), q(address.province), q(address.city),
    q(address.district), q(address.detail), q(i % 6 === 0 ? '请尽快发货，谢谢' : ''),
    sqlDate(createTime), sqlDate(isRefunded ? ago(Math.max(0, days - 1), 2) : (isCompleted ? ago(Math.max(0, days - 2), 2) : (isShipped ? ago(days, 1) : createTime)))
  ]);

  for (const sub of subs) {
    const subStatus = isClosed ? 'CANCELLED' : (isRefunded ? 'REFUNDED' : (isCompleted ? 'COMPLETED' : (isShipped ? 'SHIPPED' : 'TO_SHIP')));
    const shipTime = (isShipped || isCompleted) ? ago(Math.max(0, days - 1), 3) : null;
    const receiveTime = isCompleted ? ago(Math.max(0, days - 2), 2) : null;
    orderSubRows.push([
      sub.id, q(`S20261209${String(200000 + sub.id)}`), i, sub.store.id, sub.store.id,
      money(sub.goodsTotal), money(sub.shipping), money(sub.payAmount), q(subStatus),
      q(isShipped || isCompleted ? pick(['顺丰速运', '京东物流', '中通快递']) : ''),
      q(isShipped || isCompleted ? `SF${String(900000000 + sub.id)}` : ''),
      sqlDate(shipTime), sqlDate(receiveTime),
      q(isClosed ? '买家取消' : ''),
      sqlDate(createTime), sqlDate(receiveTime || shipTime || (isRefunded ? ago(Math.max(0, days - 1), 1) : createTime))
    ]);

    for (const item of sub.items) {
      itemId += 1;
      item.orderItemId = itemId;
      orderItemRows.push([
        itemId, sub.id, i, item.product.id, item.sku.id, q(item.product.name),
        q(item.sku.specText), q(item.product.image), money(item.sku.price),
        item.quantity, money(item.total), sqlDate(createTime)
      ]);
    }

    if (isCompleted) {
      completedSubs.push({ sub, orderId: i, memberId, completedAt: receiveTime });
    }
    if (isRefunded) {
      refundedSubs.push({ sub, orderId: i, memberId, paidAt: payTime });
    }
  }

  if (!isClosed) {
    paymentSeq += 1;
    paymentRows.push([
      paymentSeq, q(`P20261209${String(300000 + paymentSeq)}`), i, money(payAmount),
      q('MOCK'), q(`MOCK-${String(400000 + paymentSeq)}`), q('PAID'),
      sqlDate(payTime), sqlDate(payTime), sqlDate(payTime),
      sqlDate(createTime), sqlDate(payTime)
    ]);
  } else {
    paymentSeq += 1;
    paymentRows.push([
      paymentSeq, q(`P20261209${String(300000 + paymentSeq)}`), i, money(payAmount),
      q('MOCK'), q(''), q('UNPAID'), 'NULL', 'NULL', 'NULL',
      sqlDate(createTime), sqlDate(createTime)
    ]);
  }

  if (isRefunded) {
    for (const sub of subs) {
      refundAfterSaleSequence += 1;
      const afterSaleId = refundAfterSaleSequence;
      const refundTime = ago(Math.max(0, days - 1), 1);
      afterSaleRows.push([
        afterSaleId, q(`AS20261209${String(500000 + afterSaleId)}`), i, sub.id,
        q(`O20261209${String(100000 + i)}`), q(`S20261209${String(200000 + sub.id)}`),
        memberId, sub.store.id, sub.store.id, q('REFUND_ONLY'), q('COMPLETED'),
        q('不想要了'), q('商品与描述不符，申请退款'), q(''),
        money(sub.payAmount), q(''), q(''), 'NULL',
        q('同意退款'), sqlDate(refundTime), sqlDate(refundTime),
        q('平台已介入处理'), sqlDate(refundTime), sqlDate(refundTime), 'NULL',
        sqlDate(ago(Math.max(0, days - 1), 3)), sqlDate(refundTime)
      ]);
      for (const item of sub.items) {
        afterSaleItemRows.push([
          afterSaleItemRows.length + 1, afterSaleId, item.orderItemId,
          item.sku.id, q(item.product.name), q(item.sku.specText),
          q(item.product.image), money(item.sku.price), item.quantity,
          money(item.total), sqlDate(refundTime)
        ]);
      }
      afterSaleLogRows.push([
        afterSaleLogRows.length + 1, afterSaleId, q('MEMBER'), memberId, q('APPLY'),
        q(''), q('PENDING_MERCHANT'), q('买家申请退款'), sqlDate(ago(Math.max(0, days - 1), 3))
      ]);
      afterSaleLogRows.push([
        afterSaleLogRows.length + 1, afterSaleId, q('MERCHANT'), sub.store.id, q('AGREE'),
        q('PENDING_MERCHANT'), q('COMPLETED'), q('商家同意退款'), sqlDate(refundTime)
      ]);

      refundSeq += 1;
      refundRows.push([
        refundSeq, q(`R20261209${String(600000 + refundSeq)}`), afterSaleId,
        q(`P20261209${String(300000 + i)}`), q('MOCK'), money(sub.payAmount), q('SUCCESS'),
        q(`REQ-${String(700000 + refundSeq)}`), q(`MOCK-REFUND-${String(800000 + refundSeq)}`),
        q('售后退款'), q(''), sqlDate(refundTime),
        sqlDate(ago(Math.max(0, days - 1), 3)), sqlDate(refundTime)
      ]);
    }
  }
}

/** ---------- 额外售后（待处理/待退货/平台介入等） ---------- */
const afterSaleStatuses = [
  ['PENDING_MERCHANT', 'REFUND_ONLY', '商家待处理'],
  ['WAIT_BUYER_RETURN', 'RETURN_REFUND', '等待买家退货'],
  ['PLATFORM_PENDING', 'RETURN_REFUND', '平台介入中'],
  ['MERCHANT_REJECTED', 'REFUND_ONLY', '商家已拒绝'],
  ['CANCELLED', 'REFUND_ONLY', '买家已撤销']
];
const extraCount = Math.min(25, completedSubs.length);
for (let i = 0; i < extraCount; i += 1) {
  const source = completedSubs[i * 3 % completedSubs.length];
  const [status, type, remark] = afterSaleStatuses[i % afterSaleStatuses.length];
  afterSaleSequence += 1;
  const id = afterSaleSequence + refundAfterSaleSequence;
  const lastItem = orderItemRows.filter((row) => row[1] === source.sub.id).slice(-1)[0];
  const amount = Number(lastItem?.[12] || source.sub.payAmount);
  afterSaleRows.push([
    id, q(`AS20261209${String(510000 + id)}`), source.orderId, source.sub.id,
    q(`O20261209${String(100000 + source.orderId)}`),
    q(`S20261209${String(200000 + source.sub.id)}`), source.memberId,
    source.sub.store.id, source.sub.store.id, q(type), q(status),
    q(pick(['商品有瑕疵', '尺寸不合适', '不想要了', '发错货'])),
    q(remark), q(''), money(amount), q(''), q(''), 'NULL', q(''),
    'NULL', 'NULL', q(''), 'NULL', 'NULL', 'NULL',
    sqlDate(ago(6, i % 5)), sqlDate(ago(1, i % 6))
  ]);
  for (const row of orderItemRows.filter((item) => item[1] === source.sub.id).slice(0, 1)) {
    afterSaleItemRows.push([
      afterSaleItemRows.length + 1, id, row[0], row[4], row[5], row[6], row[7],
      row[8], row[9], row[10], sqlDate(ago(6, 1))
    ]);
  }
  afterSaleLogRows.push([
    afterSaleLogRows.length + 1, id, q('MEMBER'), source.memberId, q('APPLY'),
    q(''), q('PENDING_MERCHANT'), q(remark), sqlDate(ago(6, i % 5))
  ]);
  if (status === 'MERCHANT_REJECTED') {
    afterSaleLogRows.push([
      afterSaleLogRows.length + 1, id, q('MERCHANT'), source.sub.store.id,
      q('REJECT'), q('PENDING_MERCHANT'), q('MERCHANT_REJECTED'),
      q('商品已使用，影响二次销售'), sqlDate(ago(4, 1))
    ]);
  }
  if (status === 'CANCELLED') {
    afterSaleLogRows.push([
      afterSaleLogRows.length + 1, id, q('MEMBER'), source.memberId,
      q('CANCEL'), q('PENDING_MERCHANT'), q('CANCELLED'),
      q('买家主动撤销'), sqlDate(ago(4, 2))
    ]);
  }
}

/** ---------- 佣金 ---------- */
for (const sub of orderSubRows) {
  const subStatus = String(sub[8]).replace(/^'|'$/g, '');
  if (subStatus === 'CANCELLED') continue;
  commissionRows.push([
    commissionRows.length + 1, sub[0], sub[4], sub[3], money(sub[5]), 0.05,
    money(Number(sub[5]) * 0.05),
    subStatus === 'REFUNDED' ? q('CANCELLED') : (subStatus === 'COMPLETED' ? q('SETTLED') : q('PENDING')),
    subStatus === 'COMPLETED' ? sqlDate(ago(1, 1)) : 'NULL',
    sqlDate(ago(10, 1)), sqlDate(ago(1, 1))
  ]);
}

/** ---------- 评价 ---------- */
const reviewContents = [
  '东西不错，和描述一致，物流也很快，值得回购。',
  '包装很仔细，做工比预期好，使用几天没有发现问题。',
  '性价比很高，客服回复及时，整体满意。',
  '第二次购买了，品质稳定，推荐给朋友了。',
  '实物比图片好看，功能齐全，家里人都说不错。',
  '发货速度快，说明书清楚，上手很简单。',
  '细节做得不错，日常使用完全够用。',
  '价格合适，质量在线，有需要还会再来。'
];
const reviewTargets = [];
for (const source of completedSubs) {
  const items = orderItemRows.filter((row) => row[1] === source.sub.id);
  for (const item of items) {
    if (random() < 0.72) reviewTargets.push({ source, item });
    if (reviewTargets.length >= 400) break;
  }
  if (reviewTargets.length >= 400) break;
}
for (const { source, item } of reviewTargets) {
  const rating = random() > 0.15 ? 5 : 4;
  const hasReply = random() > 0.7;
  reviewRows.push([
    reviewRows.length + 1, item[0], source.orderId, source.sub.id, item[3], item[4],
    source.memberId, source.sub.store.id, source.sub.store.id, item[5], item[7], item[6],
    rating, q(pick(reviewContents)), q(JSON.stringify([item[7]])), 0, q('PUBLISHED'),
    q(hasReply ? '感谢您的认可，我们会继续努力！' : ''),
    hasReply ? sqlDate(ago(1, 2)) : 'NULL',
    sqlDate(ago(2, 3)), sqlDate(ago(1, 2))
  ]);
}

/** ---------- 收藏、购物车 ---------- */
const favoriteRows = [];
for (let i = 1; i <= 24; i += 1) {
  const memberId = (i % 4) + 1;
  favoriteRows.push([
    i, memberId, products[(i * 13) % products.length].id, sqlDate(ago(5, i % 8))
  ]);
}
const cartRows = [];
for (let i = 1; i <= 10; i += 1) {
  const product = products[(i * 7) % 60 + 12];
  const sku = skuById.get(product.skuIds[0]);
  cartRows.push([
    i, 1, product.storeId, product.id, sku.id, int(1, 2), i <= 6 ? 1 : 0,
    sqlDate(ago(0, i)), sqlDate(ago(0, i))
  ]);
}

/** ---------- 会员券 ---------- */
const memberCouponRows = [];
for (let i = 1; i <= 24; i += 1) {
  const memberId = (i % 8) + 1;
  const couponId = Math.floor((i - 1) / 8) + 1;
  const used = i % 4 === 0;
  memberCouponRows.push([
    i, q(`MC20261209${String(900000 + i)}`), couponId, memberId,
    q(used ? 'USED' : 'UNUSED'), sqlDate(ago(5, i % 7)),
    used ? sqlDate(ago(3, 1)) : 'NULL',
    used ? (i % 120) + 100 : 'NULL',
    used ? money(couponDefs[couponId - 1][5]) : money(0),
    sqlDate(ago(5, i % 7)), sqlDate(ago(1, i % 6))
  ]);
}

/** ---------- 秒杀 ---------- */
const seckillActivityRows = [
  [1, q('双十二数码狂欢'), q('手机、耳机、手表限时直降'), sqlDate(ago(0, 2)), sqlDate(later(7, 0)), q('ENABLED'), 1, sqlDate(ago(3, 1)), sqlDate(ago(1, 1))],
  [2, q('周末家电闪购'), q('厨房电器与生活家电专场'), sqlDate(later(1, 0)), sqlDate(later(3, 0)), q('ENABLED'), 1, sqlDate(ago(2, 1)), sqlDate(ago(1, 1))],
  [3, q('服饰焕新返场'), q('运动鞋与双肩包清仓'), sqlDate(ago(15, 0)), sqlDate(ago(8, 0)), q('DISABLED'), 1, sqlDate(ago(20, 1)), sqlDate(ago(8, 1))]
];
const seckillItemRows = [];
const seckillPicks = [
  ...products.filter((p) => p.topId === 1).slice(0, 6),
  ...products.filter((p) => p.topId === 16).slice(0, 3),
  ...products.filter((p) => p.topId === 22).slice(0, 3)
];
seckillPicks.forEach((product, index) => {
  const activityId = index < 6 ? 1 : (index < 9 ? 2 : 3);
  const sku = skuById.get(product.skuIds[0]);
  const price = Math.round(Number(sku.price) * 0.78 * 100) / 100;
  seckillItemRows.push([
    index + 1, activityId, product.id, sku.id, money(price),
    int(50, 200), int(5, 40), 2, index + 1,
    q(activityId === 3 ? 'DISABLED' : 'ENABLED'), sqlDate(ago(3, 1)), sqlDate(ago(1, 1))
  ]);
});

/** ---------- 商家入驻申请 ---------- */
const applyRows = [];
const applyNames = ['悦选生活馆', '山海数码专营店', '小满母婴优选', '川味食品旗舰店', '格子图书专营店', '毛球宠物生活馆'];
const applyStatuses = ['PENDING', 'PENDING', 'PENDING', 'APPROVED', 'REJECTED', 'APPROVED'];
applyNames.forEach((name, index) => {
  const id = index + 1;
  applyRows.push([
    id, q(`A20261209${String(id).padStart(4, '0')}`), q(name), q(contactNames[index % contactNames.length]),
    q(`1370000${String(id).padStart(4, '0')}`), q(`apply${String(id).padStart(2, '0')}`),
    q(MERCHANT_PASSWORD), q(`91310000MA2AP${String(id).padStart(4, '0')}`),
    q(`/demo/logos/store-${String(id).padStart(2, '0')}.svg`),
    q(applyStatuses[index]), q(applyStatuses[index] === 'REJECTED' ? '营业执照信息不完整' : ''),
    applyStatuses[index] === 'PENDING' ? 'NULL' : sqlDate(ago(3, id)),
    applyStatuses[index] === 'PENDING' ? 'NULL' : 1,
    sqlDate(ago(6, id)), sqlDate(ago(3, id))
  ]);
});

/** ---------- 审计日志 ---------- */
const auditLogRows = [];
const auditActions = [
  ['POST', '/api/platform/merchants/12/audit', '审核商家入驻', '{"approved":true}'],
  ['POST', '/api/platform/product-audits/33/audit', '审核商品', '{"approved":true}'],
  ['POST', '/api/platform/orders/O20261209100088/subs/S20209200088/close', '强制关闭订单', '{"reason":"违规商品"}'],
  ['POST', '/api/platform/coupons', '创建优惠券', '{"name":"全场满300减30"}'],
  ['POST', '/api/platform/banners', '创建 Banner', '{"title":"双十二主会场"}'],
  ['POST', '/api/platform/seckill', '创建秒杀活动', '{"name":"双十二数码狂欢"}'],
  ['POST', '/api/platform/merchant-accounts/5/status', '禁用商家账号', '{"status":"DISABLED"}'],
  ['POST', '/api/platform/penalties', '商家处罚', '{"type":"WARNING"}']
];
auditActions.forEach((item, index) => {
  auditLogRows.push([
    index + 1, 1, q('admin'), q('SUPER_ADMIN'), q(item[0]), q(item[1]), q(item[2]),
    q(item[3]), 200, q(''), q('127.0.0.1'), int(20, 180), sqlDate(ago(3, index))
  ]);
});

const auditHistoryRows = [];
for (let i = 1; i <= 12; i += 1) {
  const isMerchant = i % 2 === 0;
  const merchantIdValue = (i % 36) + 1;
  auditHistoryRows.push([
    i, q(isMerchant ? 'MERCHANT' : 'PRODUCT'), isMerchant ? merchantIdValue : (i * 7) % 400 + 1,
    merchantIdValue, q(isMerchant ? `M20261209${String(merchantIdValue).padStart(4, '0')}` : `P20261209${String(i).padStart(4, '0')}`),
    q(isMerchant ? '商家入驻审核' : '商品审核'), q(i % 3 === 0 ? 'REJECT' : 'APPROVE'),
    q(i % 3 === 0 ? '资料不完整，驳回' : '审核通过'), 1, q('admin'), sqlDate(ago(10, i))
  ]);
}

/** ---------- 输出 SQL ---------- */
statements.push('-- AOLO V3 demo seed: 36 merchants / 432 products / 360 orders');
statements.push('SET NAMES utf8mb4;');
statements.push('SET FOREIGN_KEY_CHECKS = 0;');
statements.push('START TRANSACTION;');

section('清空业务数据（保留平台账号 / RBAC / 佣金规则）');
for (const table of [
  'stock_reservation', 'payment_notify_log', 'refund_record', 'after_sale_log',
  'after_sale_item', 'after_sale', 'order_item', 'order_sub', 'payment', 'order_main',
  'commission_record', 'product_review', 'product_favorite', 'cart_item',
  'member_coupon', 'coupon', 'seckill_record', 'seckill_item', 'seckill_activity',
  'banner', 'product_image', 'product_sku', 'product', 'category', 'store', 'merchant_user',
  'merchant', 'merchant_apply', 'merchant_penalty', 'audit_history',
  'platform_audit_log', 'member_address', 'member'
]) {
  statements.push(`DELETE FROM \`${table}\`;`);
}

section('会员与地址');
insert('member', ['id', 'username', 'password', 'nickname', 'avatar', 'phone', 'status', 'create_time', 'update_time'], memberRows);
insert('member_address', ['id', 'member_id', 'receiver', 'phone', 'province', 'city', 'district', 'detail', 'is_default', 'create_time', 'update_time'], addressRows);

section('商品分类（3 级，12 个一级）');
insert(
  'category',
  ['id', 'parent_id', 'name', 'level', 'path', 'icon', 'sort', 'status'],
  (taxonomy.categories || []).map((c) => [c.id, c.parentId, q(c.name), c.level, q(c.path), q(c.icon ?? ''), c.sort, q(c.status)]),
);

section('商家、商家账号、店铺');
insert('merchant', ['id', 'merchant_no', 'merchant_name', 'contact_name', 'contact_phone', 'license_no', 'license_image', 'owner_user_id', 'status', 'audit_remark', 'audit_time', 'create_time', 'update_time', 'deleted'], merchantRows);
insert('merchant_user', ['id', 'merchant_id', 'username', 'password', 'role_key', 'status', 'create_time', 'update_time'], merchantUserRows);
insert('store', ['id', 'merchant_id', 'store_name', 'logo', 'description', 'status', 'shipping_fee', 'free_shipping_threshold', 'create_time', 'update_time', 'deleted'], storeRows);

section('商品、SKU、图片');
insert('product', ['id', 'store_id', 'merchant_id', 'category_id', 'name', 'subtitle', 'main_image', 'detail_html', 'min_price', 'max_price', 'audit_status', 'audit_remark', 'audit_time', 'sale_status', 'on_sale_time', 'create_time', 'update_time', 'deleted'], productRows);
insert('product_sku', ['id', 'product_id', 'sku_code', 'spec_json', 'spec_text', 'price', 'stock', 'locked_stock', 'status', 'create_time', 'update_time'], skuRows);
insert('product_image', ['id', 'product_id', 'url', 'object_key', 'storage_type', 'sort', 'create_time'], productImageRows);

section('Banner / 优惠券');
insert('banner', ['id', 'title', 'image_url', 'link_url', 'position', 'sort_order', 'status', 'start_time', 'end_time', 'create_by', 'create_time', 'update_time'], bannerRows);
insert('coupon', ['id', 'coupon_no', 'name', 'type', 'scope', 'store_id', 'threshold_amount', 'discount_amount', 'total_quantity', 'claimed_quantity', 'per_member_limit', 'start_time', 'end_time', 'status', 'description', 'create_by', 'create_time', 'update_time'], couponRows);
insert('member_coupon', ['id', 'member_coupon_no', 'coupon_id', 'member_id', 'status', 'receive_time', 'use_time', 'order_main_id', 'discount_amount', 'create_time', 'update_time'], memberCouponRows);

section('订单 / 支付 / 售后 / 退款 / 佣金');
insert('order_main', ['id', 'order_no', 'request_id', 'member_id', 'total_amount', 'shipping_fee', 'pay_amount', 'member_coupon_id', 'discount_amount', 'status', 'pay_time', 'close_time', 'cancel_reason', 'receiver_name', 'receiver_phone', 'receiver_province', 'receiver_city', 'receiver_district', 'receiver_detail', 'remark', 'create_time', 'update_time'], orderMainRows);
insert('order_sub', ['id', 'sub_order_no', 'main_order_id', 'store_id', 'merchant_id', 'total_amount', 'shipping_fee', 'pay_amount', 'status', 'logistics_company', 'logistics_no', 'ship_time', 'receive_time', 'cancel_reason', 'create_time', 'update_time'], orderSubRows);
insert('order_item', ['id', 'order_sub_id', 'main_order_id', 'product_id', 'sku_id', 'product_name', 'sku_spec', 'product_image', 'price', 'quantity', 'total_amount', 'create_time'], orderItemRows);
insert('payment', ['id', 'payment_no', 'main_order_id', 'amount', 'channel', 'external_trade_no', 'status', 'pay_time', 'callback_time', 'notify_time', 'create_time', 'update_time'], paymentRows);
insert('after_sale', ['id', 'after_sale_no', 'main_order_id', 'sub_order_id', 'order_no', 'sub_order_no', 'member_id', 'merchant_id', 'store_id', 'type', 'status', 'reason', 'description', 'images', 'refund_amount', 'return_logistics_company', 'return_logistics_no', 'return_time', 'merchant_remark', 'merchant_audit_time', 'receive_time', 'platform_remark', 'platform_audit_time', 'complete_time', 'cancel_time', 'create_time', 'update_time'], afterSaleRows);
insert('after_sale_item', ['id', 'after_sale_id', 'order_item_id', 'sku_id', 'product_name', 'sku_spec', 'product_image', 'price', 'quantity', 'refund_amount', 'create_time'], afterSaleItemRows);
insert('after_sale_log', ['id', 'after_sale_id', 'operator_type', 'operator_id', 'action', 'from_status', 'to_status', 'remark', 'create_time'], afterSaleLogRows);
insert('refund_record', ['id', 'refund_no', 'after_sale_id', 'payment_no', 'channel', 'amount', 'status', 'request_no', 'external_refund_no', 'reason', 'error_msg', 'refund_time', 'create_time', 'update_time'], refundRows);
insert('commission_record', ['id', 'order_sub_id', 'merchant_id', 'store_id', 'order_amount', 'rate', 'commission_amount', 'status', 'settle_time', 'create_time', 'update_time'], commissionRows);

section('评价 / 收藏 / 购物车 / 秒杀 / 入驻申请 / 审计');
insert('product_review', ['id', 'order_item_id', 'main_order_id', 'sub_order_id', 'product_id', 'sku_id', 'member_id', 'merchant_id', 'store_id', 'product_name', 'product_image', 'sku_spec', 'rating', 'content', 'images', 'anonymous', 'status', 'merchant_reply', 'reply_time', 'create_time', 'update_time'], reviewRows);
insert('product_favorite', ['id', 'member_id', 'product_id', 'create_time'], favoriteRows);
insert('cart_item', ['id', 'member_id', 'store_id', 'product_id', 'sku_id', 'quantity', 'checked', 'create_time', 'update_time'], cartRows);
insert('seckill_activity', ['id', 'name', 'description', 'start_time', 'end_time', 'status', 'create_by', 'create_time', 'update_time'], seckillActivityRows);
insert('seckill_item', ['id', 'activity_id', 'product_id', 'sku_id', 'seckill_price', 'seckill_stock', 'sold_count', 'per_member_limit', 'sort_order', 'status', 'create_time', 'update_time'], seckillItemRows);
insert('merchant_apply', ['id', 'apply_no', 'merchant_name', 'contact_name', 'contact_phone', 'username', 'password', 'license_no', 'license_image', 'status', 'audit_remark', 'audit_time', 'reviewer_id', 'create_time', 'update_time'], applyRows);
insert('platform_audit_log', ['id', 'user_id', 'username', 'role_key', 'method', 'path', 'action', 'request_body', 'status_code', 'error_msg', 'ip', 'duration_ms', 'create_time'], auditLogRows);
insert('audit_history', ['id', 'biz_type', 'biz_id', 'merchant_id', 'biz_no', 'biz_name', 'action', 'remark', 'operator_id', 'operator_name', 'create_time'], auditHistoryRows);

statements.push('COMMIT;');
statements.push('SET FOREIGN_KEY_CHECKS = 1;');

await fs.mkdir(path.dirname(OUTPUT), { recursive: true });
await fs.writeFile(OUTPUT, `${statements.join('\n')}\n`, 'utf8');

console.log('[seed] generated', OUTPUT);
console.log('[seed] counts', {
  merchants: merchantRows.length,
  stores: storeRows.length,
  products: productRows.length,
  skus: skuRows.length,
  orders: orderMainRows.length,
  subOrders: orderSubRows.length,
  orderItems: orderItemRows.length,
  afterSales: afterSaleRows.length,
  refunds: refundRows.length,
  reviews: reviewRows.length,
  commissions: commissionRows.length
});
