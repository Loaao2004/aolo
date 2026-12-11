import fs from 'node:fs/promises';
import os from 'node:os';
import path from 'node:path';
import { execFile } from 'node:child_process';
import { promisify } from 'node:util';
import { fileURLToPath } from 'node:url';
import { catalog } from './catalog.mjs';
import { buildExtras, storeLayout } from './extras.mjs';

const execFileAsync = promisify(execFile);
const __dirname = path.dirname(fileURLToPath(import.meta.url));
const ROOT = path.resolve(__dirname, '../..');
const OUT_DIR = path.join(ROOT, 'aolo-backend/aolo-admin/src/main/resources/static/demo');
const MANIFEST_PATH = path.join(__dirname, 'image-manifest.json');
const BAIDU_COOKIE = path.join(os.tmpdir(), 'aolo-baidu-cookies.txt');
const UA = 'AoloDemoSeed/1.0 (portfolio demo; local use only)';
const BROWSER_UA = 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0 Safari/537.36';
const LIMIT = Number(process.env.IMAGE_LIMIT || 0);
const POOL_LIMIT = Number(process.env.POOL_LIMIT || 0);
const SKIP_POOLS = process.env.SKIP_POOLS === '1';
const RETRY_NON_BAIDU = process.env.RETRY_NON_BAIDU === '1';
const RETRY_CATEGORIES = (process.env.RETRY_CATEGORIES || '')
  .split(',').map((value) => Number(value)).filter(Boolean);

const TOP_SLUG = {
  1: 'digital', 16: 'appliance', 22: 'apparel', 29: 'beauty', 36: 'food', 43: 'home',
  50: 'sports', 57: 'baby', 64: 'books', 71: 'auto', 78: 'pets', 85: 'jewelry'
};

// 51 个三级类目的英文图库检索词。
const CATEGORY_TERMS = {
  3: 'smartphone', 8: 'laptop computer', 9: 'tablet computer', 21: 'computer monitor',
  11: 'headphones', 12: 'loudspeaker', 14: 'smartwatch', 15: 'fitness tracker',
  18: 'rice cooker', 19: 'air fryer', 20: 'blender kitchen',
  24: "men's clothing", 25: "women's clothing", 27: 'sneaker shoe', 28: 'backpack',
  31: 'face cream cosmetics', 32: 'serum cosmetics', 34: 'lipstick', 35: 'foundation makeup',
  38: 'nuts snack food', 39: 'biscuit cookie', 41: 'rice grain', 42: 'fruit',
  45: 'bedding set', 46: 'pillow', 48: 'wok pan', 49: 'tableware',
  52: 'yoga mat', 53: 'dumbbell', 55: 'tent camping', 56: 'hiking shoes',
  59: 'baby clothes', 60: 'baby bottle', 62: 'building blocks toy', 63: 'plush toy',
  66: 'novel book', 67: 'children book', 69: 'ballpoint pen', 70: 'notebook stationery',
  73: 'dash camera car', 74: 'car charger', 76: 'windshield washer fluid', 77: 'phone holder car',
  80: 'cat food', 81: 'dog food', 83: 'cat litter', 84: 'pet water fountain',
  87: 'silver necklace', 88: 'pearl necklace', 90: 'silver bracelet', 91: 'pearl bracelet',
  102: 'mirrorless camera', 103: 'action camera',
  112: 'vacuum cleaner', 113: 'air purifier', 115: 'refrigerator', 116: 'washing machine',
  117: 'air conditioner', 119: 'electric toothbrush', 120: 'hair dryer',
  132: 'hat cap', 133: 'scarf', 135: 'underwear', 136: 'loungewear pajama',
  142: 'perfume bottle', 143: 'aroma diffuser candle', 145: 'shampoo bottle', 146: 'body lotion',
  152: 'coffee beans', 153: 'tea leaves', 155: 'instant noodles', 156: 'self heating food',
  162: 'storage box', 163: 'cleaning supplies', 165: 'carpet rug', 166: 'wall art print',
  172: 'basketball ball', 173: 'badminton shuttlecock', 175: 'bicycle', 176: 'swimming goggles',
  182: 'baby food puree', 183: 'baby bath product', 185: 'kids clothing', 186: 'kids shoes',
  192: 'printer', 193: 'paper shredder', 195: 'art supplies paint', 196: 'journal notebook',
  202: 'car floor mat', 203: 'car perfume', 205: 'tire inflator pump', 206: 'car jump starter',
  212: 'cat toy wand', 213: 'dog chew toy', 215: 'pet carrier backpack', 216: 'dog leash',
  222: 'gold ring', 223: 'diamond ring', 224: 'silver ring',
  226: 'earrings stud', 227: 'hoop earrings', 228: 'drop earrings',
  230: 'brooch pin', 231: 'hair accessory clip', 232: 'anklet'
};

const BRAND_EN = {
  '华为': 'HUAWEI', '小米': 'Xiaomi', '荣耀': 'HONOR', '联想': 'Lenovo', '戴尔': 'Dell',
  '华硕': 'ASUS', '苹果': 'Apple', '三星': 'Samsung', '索尼': 'Sony', '美的': 'Midea',
  '格力': 'GREE', '海尔': 'Haier', '九阳': 'Joyoung', '苏泊尔': 'SUPOR', '方太': 'FOTILE',
  '老板': 'Robam', '安踏': 'ANTA', '李宁': 'LI-NING', '波司登': 'Bosideng', '海澜之家': 'HLA',
  '优衣库': 'UNIQLO', '珀莱雅': 'PROYA', '自然堂': 'CHANDO', '欧莱雅': "L'Oreal",
  '兰蔻': 'Lancome', '雅诗兰黛': 'Estee Lauder', '薇诺娜': 'WINONA', '花西子': 'Florasis',
  '三只松鼠': 'Three Squirrels', '良品铺子': 'BESTORE', '五芳斋': 'WU FANG ZHAI',
  '蒙牛': 'Mengniu', '伊利': 'Yili', '金龙鱼': 'Arawana', '福临门': 'FORTUNE',
  '水星家纺': 'Mercury', '富安娜': 'Fuanna', '罗莱': 'LUOLAI', '林氏家居': 'Linsy',
  '网易严选': 'NetEase Yanxuan', '迪卡侬': 'Decathlon', '耐克': 'Nike', '阿迪达斯': 'Adidas',
  '凯乐石': 'KAILAS', '探路者': 'TOREAD', 'babycare': 'babycare', '飞鹤': 'Feihe',
  '好奇': 'Huggies', '帮宝适': 'Pampers', '乐高': 'LEGO', '费雪': 'Fisher-Price',
  '得力': 'Deli', '晨光': 'M&G', '中信出版社': 'CITIC Press', '人民文学出版社': "People's Literature Publishing House",
  '周大福': 'Chow Tai Fook', '周生生': 'Chow Sang Sang', '老凤祥': 'Lao Feng Xiang',
  '六福珠宝': 'Lukfook', '途虎': 'Tuhu', '360': '360', '盯盯拍': 'DDPAI', '70迈': '70mai',
  '小佩': 'PETKIT', '皇家': 'Royal Canin', '麦富迪': 'Myfoodie', '网易严选': 'NetEase Yanxuan',
  '蓝氏': 'LANSHI', '卫仕': 'WOWO'
};

// 每个一级类目 3 张 Unsplash 兜底图，类目池为空时使用。
const FALLBACKS = {
  digital: ['photo-1511707171634-5f897ff02aa9', 'photo-1496181133206-80ce9b88a853', 'photo-1505740420928-5e560c06d30e'],
  appliance: ['photo-1556911220-bff31c812dba', 'photo-1584622650111-993a426fbf0a', 'photo-1574269909862-7e1d70bb8078'],
  apparel: ['photo-1521572163474-6864f9cf17ab', 'photo-1542291026-7eec264c27ff', 'photo-1553062407-98eeb64c6a62'],
  beauty: ['photo-1556228720-195a672e8a03', 'photo-1596462502278-27bfdc403348', 'photo-1571781926291-c477ebfd024b'],
  food: ['photo-1504674900247-0877df9cc836', 'photo-1542838132-92c53300491e', 'photo-1498837167922-ddd27525d352'],
  home: ['photo-1555041469-a586c61ea9bc', 'photo-1513694203232-719a280e022f', 'photo-1584100936595-c0654b55a2e2'],
  sports: ['photo-1571019613454-1cb2f99b2d8b', 'photo-1551632811-561732d1e306', 'photo-1517836357463-d25dfeac3438'],
  baby: ['photo-1515488042361-ee00e0ddd4e4', 'photo-1596461404969-9ae70f2830c1', 'photo-1522771930-78848d9293e8'],
  books: ['photo-1512820790803-83ca734da794', 'photo-1456513080510-7bf3a84b82f8', 'photo-1495446815901-a7297e633e8d'],
  auto: ['photo-1492144534655-ae79c964c9d7', 'photo-1503376780353-7e6692767b70', 'photo-1489824904134-891ab64532f1'],
  pets: ['photo-1517849845537-4d257902454a', 'photo-1573865526739-10659fec78a5', 'photo-1583337130417-3346a1be7dee'],
  jewelry: ['photo-1515562141207-7a88fb7ce338', 'photo-1611652022419-a9419f74343d', 'photo-1599643478518-a784e5dc4c8f']
};

const sleep = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

async function curlText(url, timeoutSeconds = 25) {
  const { stdout } = await execFileAsync('curl.exe', [
    '-sS', '--retry', '3', '--retry-delay', '1', '--retry-all-errors',
    '--max-time', String(timeoutSeconds), '-H', `User-Agent: ${UA}`, url
  ], { maxBuffer: 10 * 1024 * 1024, timeout: (timeoutSeconds + 8) * 1000 });
  return stdout;
}

async function curlTextBrowser(url, timeoutSeconds = 30) {
  const { stdout } = await execFileAsync('curl.exe', [
    '-sSL', '--retry', '3', '--retry-delay', '1', '--retry-all-errors',
    '--max-time', String(timeoutSeconds),
    '-H', `User-Agent: ${BROWSER_UA}`,
    '-H', 'Accept-Language: zh-CN,zh;q=0.9,en;q=0.8',
    url
  ], { maxBuffer: 20 * 1024 * 1024, timeout: (timeoutSeconds + 8) * 1000 });
  return stdout;
}

async function curlBuffer(url, attempts = 3) {
  let lastError;
  for (let i = 0; i < attempts; i += 1) {
    try {
      const { stdout } = await execFileAsync('curl.exe', [
        '-sS', '--retry', '2', '--retry-delay', '1', '--retry-all-errors',
        '--max-time', '45', '-H', `User-Agent: ${UA}`, url
      ], { encoding: 'buffer', maxBuffer: 40 * 1024 * 1024, timeout: 55000 });
      if (!stdout?.length) throw new Error('empty response');
      return stdout;
    } catch (error) {
      lastError = error;
      await sleep(900 * (i + 1));
    }
  }
  throw lastError;
}

async function commonsSearch(query, limit = 8) {
  const url = 'https://commons.wikimedia.org/w/api.php?action=query&format=json'
    + '&generator=search&gsrsearch=' + encodeURIComponent(`filetype:bitmap ${query}`)
    + `&gsrnamespace=6&gsrlimit=${limit}&prop=imageinfo&iiprop=url|mime&iiurlwidth=900`;
  const stdout = await curlText(url);
  if (!stdout) return [];
  const json = JSON.parse(stdout);
  const pages = json?.query?.pages ? Object.values(json.query.pages) : [];
  return pages
    .map((page) => {
      const info = page.imageinfo?.[0];
      if (!info?.thumburl) return null;
      if (!/^image\/(jpeg|png|webp)$/.test(info.mime || '')) return null;
      if (/(logo|icon|map|diagram|screenshot|poster|chart)/i.test(page.title || '')) return null;
      return { url: info.thumburl.split('?')[0], mime: info.mime, title: page.title };
    })
    .filter(Boolean);
}

function decodeHtml(value) {
  return String(value)
    .replace(/&quot;/g, '"')
    .replace(/&#39;/g, "'")
    .replace(/&lt;/g, '<')
    .replace(/&gt;/g, '>')
    .replace(/&amp;/g, '&');
}

async function bingSearch(query) {
  const url = 'https://www.bing.com/images/search?q=' + encodeURIComponent(query)
    + '&form=HDRSC2&first=1';
  const stdout = await curlTextBrowser(url, 30);
  if (!stdout) return [];
  const urls = [...stdout.matchAll(/murl&quot;:&quot;(.*?)&quot;/g)]
    .map((match) => decodeHtml(match[1]))
    .filter((item) => /^https?:\/\//.test(item))
    .filter((item) => !/\.(svg|gif)(\?|$)/i.test(item));
  return [...new Set(urls)];
}

async function ensureBaiduCookie() {
  await execFileAsync('curl.exe', [
    '-sSL', '--max-time', '25', '-A', BROWSER_UA,
    '-H', 'Accept-Language: zh-CN,zh;q=0.9',
    '-c', BAIDU_COOKIE, '-o', 'NUL', 'https://www.baidu.com/'
  ], { timeout: 30000 });
}

async function baiduSearch(query, page = 0) {
  const url = 'https://image.baidu.com/search/acjson?tn=resultjson_com&ipn=rj'
    + '&word=' + encodeURIComponent(query)
    + `&pn=${page * 30}&rn=30&gsm=1e`;
  const stdout = await execFileAsync('curl.exe', [
    '-sSL', '--max-time', '30', '-A', BROWSER_UA,
    '-H', 'Accept-Language: zh-CN,zh;q=0.9',
    '-b', BAIDU_COOKIE, '-e', 'https://image.baidu.com/', url
  ], { maxBuffer: 20 * 1024 * 1024, timeout: 35000 }).then((result) => result.stdout);
  if (!stdout) return [];
  let json;
  try {
    json = JSON.parse(stdout);
  } catch {
    // 百度偶尔返回非法转义字符，清洗后再试；仍失败则直接提取图片地址。
    const sanitized = stdout
      .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, ' ')
      .replace(/\\(?!["\\/bfnrtu])/g, '\\\\');
    try {
      json = JSON.parse(sanitized);
    } catch {
      const urls = [...stdout.matchAll(/"middleURL":"(https:[^"]+)"/g)]
        .map((match) => decodeHtml(match[1]))
        .filter((url) => /^https?:\/\//.test(url));
      return [...new Set(urls)].map((url) => ({
        url, thumbUrl: url, title: '', width: 0, height: 0
      }));
    }
  }
  if (json.antiFlag) throw new Error('baidu anti-spider');
  return (json.data || [])
    .filter((item) => item && (item.middleURL || item.thumbURL))
    .map((item) => ({
      url: item.middleURL || item.thumbURL,
      thumbUrl: item.thumbURL,
      title: decodeHtml(item.fromPageTitleEnc || ''),
      width: Number(item.width) || 0,
      height: Number(item.height) || 0
    }));
}

function baiduScore(item, product) {
  let score = 0;
  const title = item.title || '';
  const isBook = [66, 67].includes(product.categoryId);
  if (item.width >= 600) score += 1;
  if (item.width >= 900) score += 1;
  if (item.width && item.height) {
    const ratio = item.width / item.height;
    if (ratio >= 0.8 && ratio <= 1.5) score += 2;
    if (ratio < 0.6 || ratio > 2.0) score -= 4;
  }
  if (/(官方|旗舰|产品图|商品图|外观|图赏|正品)/.test(title)) score += 3;
  if (/(评测|开箱|发布会|参数|对比|二手|维修|贴膜|手机壳|壁纸|头像|表情包|漫画)/.test(title)) score -= 4;
  if (isBook) {
    if (/(封面|书封|图书|书籍|正版)/.test(title)) score += 4;
    if (/(作者|访谈|演讲|签售|讲座|活动|照片)/.test(title)) score -= 6;
  }
  if (product.brand && title.toLowerCase().includes(String(product.brand).toLowerCase())) score += 2;
  const tokens = (product.name.replace(product.brand || '', '').match(/[A-Za-z0-9]+/g) || []);
  for (const token of tokens) {
    if (token.length >= 3 && title.toLowerCase().includes(token.toLowerCase())) score += 1;
  }
  return score;
}

async function downloadBaiduImage(url) {
  const { stdout } = await execFileAsync('curl.exe', [
    '-sSL', '--retry', '2', '--retry-delay', '1', '--retry-all-errors',
    '--max-time', '40', '--max-filesize', '12582912',
    '-H', `User-Agent: ${BROWSER_UA}`, '-H', 'Referer: https://image.baidu.com/', url
  ], { encoding: 'buffer', maxBuffer: 20 * 1024 * 1024, timeout: 50000 });
  if (!stdout?.length) throw new Error('empty image');
  if (stdout.length < 12000) throw new Error('image too small');
  const ext = imageExtension(stdout);
  if (!ext) throw new Error('not a jpeg/png/webp image');
  return { buffer: stdout, ext };
}

function imageExtension(buffer) {
  if (buffer.length > 3 && buffer[0] === 0xff && buffer[1] === 0xd8 && buffer[2] === 0xff) return 'jpg';
  if (buffer.length > 8 && buffer[0] === 0x89 && buffer[1] === 0x50 && buffer[2] === 0x4e && buffer[3] === 0x47) return 'png';
  if (buffer.length > 12
    && buffer.subarray(0, 4).toString('ascii') === 'RIFF'
    && buffer.subarray(8, 12).toString('ascii') === 'WEBP') return 'webp';
  return null;
}

function imageDimensions(buffer) {
  if (buffer.length > 24 && buffer[0] === 0x89 && buffer[1] === 0x50) {
    return { width: buffer.readUInt32BE(16), height: buffer.readUInt32BE(20) };
  }
  if (buffer.length > 4 && buffer[0] === 0xff && buffer[1] === 0xd8) {
    let offset = 2;
    while (offset + 8 < buffer.length) {
      if (buffer[offset] !== 0xff) {
        offset += 1;
        continue;
      }
      const marker = buffer[offset + 1];
      if (marker >= 0xc0 && marker <= 0xcf && ![0xc4, 0xc8, 0xcc].includes(marker)) {
        return {
          height: buffer.readUInt16BE(offset + 5),
          width: buffer.readUInt16BE(offset + 7)
        };
      }
      if (offset + 3 >= buffer.length) break;
      const length = buffer.readUInt16BE(offset + 2);
      if (length < 2) break;
      offset += 2 + length;
    }
  }
  return null;
}

function bingScore(url) {
  const lower = url.toLowerCase();
  let score = 0;
  const official = [
    'huawei.com', 'apple.com', 'mi.com', 'honor.com', 'oppo.com', 'opposhop.cn',
    'vivo.com', 'samsung.com', 'sony.com', 'dyson.com', 'nike.com', 'adidas.com',
    'uniqlo.com', 'decathlon.com', 'ikea.com', 'lululemon.com', 'underarmour.com',
    'vmall.com', 'midea.com', 'gree.com', 'haier.com', 'supor.com', 'joyoung.com'
  ];
  if (official.some((domain) => lower.includes(domain))) score += 6;
  if (lower.includes('zol-img.com.cn')) score += 4;
  if (/(jd\.com|360buyimg|alicdn|tmall|suning|vmall)/.test(lower)) score += 3;
  if (/(sinaimg|sina\.com|sohu|163\.com|qq\.com|ifeng|weibo|zhihu|toutiao)/.test(lower)) score -= 3;
  if (/(poster|banner|kv|activity|news|article|video|cover|sale)/.test(lower)) score -= 2;
  if (/\.png(\?|$)/.test(lower)) score += 1;
  return score;
}

async function downloadBingImage(url) {
  const { stdout } = await execFileAsync('curl.exe', [
    '-sSL', '--retry', '2', '--retry-delay', '1', '--retry-all-errors',
    '--max-time', '50', '--max-filesize', '12582912',
    '-H', `User-Agent: ${BROWSER_UA}`, '-H', 'Referer: https://www.bing.com/', url
  ], { encoding: 'buffer', maxBuffer: 20 * 1024 * 1024, timeout: 60000 });
  if (!stdout?.length) throw new Error('empty image');
  if (stdout.length < 15000) throw new Error('image too small');
  const ext = imageExtension(stdout);
  if (!ext) throw new Error('not a jpeg/png/webp image');
  const size = imageDimensions(stdout);
  if (size && (size.width < 500 || size.height < 400)) throw new Error(`image too small: ${size.width}x${size.height}`);
  if (size && (size.width / size.height < 0.72 || size.width / size.height > 2.1)) {
    throw new Error(`bad aspect ratio: ${size.width}x${size.height}`);
  }
  return { buffer: stdout, ext };
}

function extension(mime, url) {
  if (mime === 'image/png') return 'png';
  if (mime === 'image/webp') return 'webp';
  const match = /\.(png|webp|jpe?g)$/i.exec(url.split('?')[0]);
  return match ? match[1].toLowerCase().replace('jpeg', 'jpg') : 'jpg';
}

async function writeImage(relativeFile, buffer) {
  const target = path.join(OUT_DIR, relativeFile);
  await fs.mkdir(path.dirname(target), { recursive: true });
  await fs.writeFile(target, buffer);
}

function storeLogoSvg(name, index) {
  const text = (name || '店铺').slice(0, 2);
  const palettes = [
    ['#2563eb', '#38bdf8'], ['#7c3aed', '#c084fc'], ['#db2777', '#fb7185'],
    ['#ea580c', '#fbbf24'], ['#059669', '#34d399'], ['#0891b2', '#22d3ee'],
    ['#4f46e5', '#818cf8'], ['#be123c', '#fb7185'], ['#15803d', '#4ade80']
  ];
  const [from, to] = palettes[index % palettes.length];
  return `<svg xmlns="http://www.w3.org/2000/svg" width="240" height="240" viewBox="0 0 240 240">
  <defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1">
    <stop offset="0%" stop-color="${from}"/><stop offset="100%" stop-color="${to}"/>
  </linearGradient></defs>
  <rect width="240" height="240" rx="48" fill="url(#g)"/>
  <text x="50%" y="54%" text-anchor="middle" dominant-baseline="middle"
        font-family="'Microsoft YaHei', 'PingFang SC', sans-serif"
        font-size="88" font-weight="700" fill="#ffffff">${text}</text>
</svg>`;
}

async function downloadFallbacks(manifest) {
  for (const [topSlug, ids] of Object.entries(FALLBACKS)) {
    for (let i = 0; i < ids.length; i += 1) {
      const file = `_fallback/${topSlug}-${i + 1}.jpg`;
      const url = `https://images.unsplash.com/${ids[i]}?w=900&h=900&fit=crop&q=80&fm=jpg`;
      const target = path.join(OUT_DIR, file);
      manifest.fallbacks[topSlug] ??= [];
      try {
        await fs.access(target);
        manifest.fallbacks[topSlug].push({ file: `demo/${file}`, sourceUrl: url });
        continue;
      } catch {
        // 文件不存在，继续下载
      }
      try {
        const buffer = await curlBuffer(url);
        await writeImage(file, buffer);
        manifest.fallbacks[topSlug].push({ file: `demo/${file}`, sourceUrl: url });
      } catch (error) {
        console.warn(`[fallback] ${topSlug}-${i + 1} failed: ${error.message}`);
      }
      await sleep(120);
    }
  }
}

async function downloadPools(manifest) {
  const entries = Object.entries(CATEGORY_TERMS);
  const selected = POOL_LIMIT > 0 ? entries.slice(0, POOL_LIMIT) : entries;
  for (const [categoryId, term] of selected) {
    let hits = [];
    try {
      hits = await commonsSearch(term, 8);
    } catch (error) {
      console.warn(`[pool] cat ${categoryId} ${term} search failed: ${error.message}`);
    }
    const pool = [];
    for (let i = 0; i < hits.length && pool.length < 5; i += 1) {
      const hit = hits[i];
      try {
        const ext = extension(hit.mime, hit.url);
        const file = `_pool/${categoryId}/${pool.length + 1}.${ext}`;
        const buffer = await curlBuffer(hit.url);
        await writeImage(file, buffer);
        pool.push({ file: `demo/${file}`, sourceUrl: hit.url, title: hit.title });
      } catch (error) {
        console.warn(`[pool] cat ${categoryId} ${hit.title} failed: ${error.message}`);
      }
      await sleep(120);
    }
    if (pool.length) {
      manifest.pools[categoryId] = pool;
      console.log(`[pool] cat ${categoryId} ${term}: ${pool.length}`);
    } else {
      console.warn(`[pool] cat ${categoryId} ${term}: empty`);
    }
    await sleep(150);
  }
}

async function downloadBanners(manifest) {
  const banners = [
    ['banner-1.jpg', 'photo-1441986300917-64674bd600d8', '全场好物 · 品质优选'],
    ['banner-2.jpg', 'photo-1483985988355-763728e1935b', '品牌闪购 · 限时特惠'],
    ['banner-3.jpg', 'photo-1441986300917-64674bd600d8', '焕新季 · 至高满减'],
    ['banner-4.jpg', 'photo-1556742049-0cfed4f6a45d', '会员专享 · 积分好礼']
  ];
  for (const [file, id, title] of banners) {
    const url = `https://images.unsplash.com/${id}?w=1600&h=520&fit=crop&q=80&fm=jpg`;
    const target = path.join(OUT_DIR, `banners/${file}`);
    try {
      await fs.access(target);
      manifest.banners.push({ file: `demo/banners/${file}`, title, sourceUrl: url });
      continue;
    } catch {
      // 文件不存在，继续下载
    }
    try {
      const buffer = await curlBuffer(url);
      await writeImage(`banners/${file}`, buffer);
      manifest.banners.push({ file: `demo/banners/${file}`, title, sourceUrl: url });
    } catch (error) {
      console.warn(`[banner] ${file} failed: ${error.message}`);
    }
    await sleep(150);
  }
}

function exactQuery(product) {
  const brand = BRAND_EN[product.brand] || product.brand;
  let name = product.name;
  if (product.brand) name = name.replace(product.brand, ' ');
  if (brand && brand !== product.brand) name = name.replace(brand, ' ');
  const latin = (name.match(/[A-Za-z0-9][A-Za-z0-9+\-.]*/g) || [])
    .filter((token) => !/^\d+(gb|g|ml|l|cm|mm|kg|w|hz|k)$/i.test(token))
    .slice(0, 4);
  const model = latin.join(' ').trim();
  const query = `${brand} ${model}`.trim();
  return query.length >= 4 ? query : product.name;
}

function categoryTopOf(catalogData) {
  const map = new Map();
  for (const top of catalogData) {
    for (const store of top.stores) {
      for (const product of store.products) map.set(product.categoryId, top.topCategoryId);
    }
  }
  return map;
}

function productKey(index) {
  return `p${String(index + 1).padStart(3, '0')}`;
}

async function main() {
  await fs.mkdir(OUT_DIR, { recursive: true });
  const manifest = {
    generatedAt: new Date().toISOString(),
    products: {},
    stores: {},
    banners: [],
    pools: {},
    fallbacks: {},
    stats: {}
  };
  let previous = null;
  try {
    previous = JSON.parse(await fs.readFile(MANIFEST_PATH, 'utf8'));
  } catch {
    // 首次运行没有旧清单
  }
  const categoryTop = categoryTopOf(catalog);

  console.log('[images] preparing baidu cookie...');
  await ensureBaiduCookie();
  if (SKIP_POOLS) {
    console.log('[images] skip category pools');
  } else {
    console.log('[images] downloading category pools...');
    await downloadPools(manifest);
  }
  console.log('[images] downloading top-category fallbacks...');
  await downloadFallbacks(manifest);
  console.log('[images] downloading banners...');
  await downloadBanners(manifest);

  const tasks = [];
  let index = 0;
  let storeIndex = 0;
  for (const top of catalog) {
    const topSlug = TOP_SLUG[top.topCategoryId] || 'other';
    for (const store of top.stores) {
      storeIndex += 1;
      const storeKey = `store-${String(storeIndex).padStart(2, '0')}`;
      const logoFile = `logos/${storeKey}.svg`;
      await writeImage(logoFile, Buffer.from(storeLogoSvg(store.name, storeIndex), 'utf8'));
      manifest.stores[storeKey] = { name: store.name, file: `demo/${logoFile}` };

      for (const product of store.products) {
        const key = productKey(index);
        const productIndex = index;
        index += 1;
        if (LIMIT > 0 && index > LIMIT) continue;
        tasks.push({ key, productIndex, top, topSlug, product, store, storeKey });
      }
    }
  }

  // 补齐商品（每个三级类目到 12 件）与 catalog 商品共用同一套 key
  const storeBySeq = new Map(storeLayout(catalog).map((item) => [item.seq, item]));
  for (const extra of buildExtras(catalog)) {
    const item = storeBySeq.get(extra.storeSeq);
    const productIndex = index;
    index += 1;
    if (LIMIT > 0 && index > LIMIT) continue;
    tasks.push({
      key: extra.key,
      productIndex,
      top: item.top,
      topSlug: TOP_SLUG[item.top.topCategoryId] || 'other',
      product: extra,
      store: item.store,
      storeKey: `store-${String(item.seq).padStart(2, '0')}`
    });
  }

  console.log(`[images] products to process: ${tasks.length}`);
  let completed = 0;

  async function processOne(task) {
    // 已有图片且文件存在时直接复用（新商品无记录才抓取）
    const previousRecord = previous?.products?.[task.key];
    const forcedRetry = RETRY_CATEGORIES.length > 0
      && RETRY_CATEGORIES.includes(task.product.categoryId);
    if (!forcedRetry && previousRecord?.file) {
      try {
        const relative = previousRecord.file.replace(/^demo\//, '');
        await fs.access(path.join(OUT_DIR, relative));
        manifest.products[task.key] = previousRecord;
        completed += 1;
        if (completed % 50 === 0) console.log(`[images] reuse progress ${completed}/${tasks.length}`);
        return;
      } catch {
        // 文件缺失，重新抓取
      }
    }
    if (RETRY_NON_BAIDU && previous?.products?.[task.key]?.source === 'baidu') {
      manifest.products[task.key] = previous.products[task.key];
      completed += 1;
      return;
    }
    const query = exactQuery(task.product);
    let record = null;
    const isBook = [66, 67].includes(task.product.categoryId);

    // 1) 百度图片搜索：中文商品图命中率最高
    const baiduQueries = isBook
      ? [...new Set([`${task.product.name} 封面`, `${task.product.name} 图书`])]
      : [...new Set([`${task.product.name} 官方图`, `${task.product.name} 商品图`])];
    for (const baiduQuery of baiduQueries) {
      if (record) break;
      try {
        const minRatio = isBook ? 0.6 : 0.72;
        const items = (await baiduSearch(baiduQuery))
          .filter((item) => !item.width || !item.height
            || (item.width >= 400 && item.height >= 400
              && item.width / item.height >= minRatio && item.width / item.height <= 2.1))
          .map((item) => ({ ...item, score: baiduScore(item, task.product) }))
          .sort((a, b) => b.score - a.score)
          .slice(0, 8);
        for (const item of items) {
          try {
            const { buffer, ext } = await downloadBaiduImage(item.url);
            const file = `${task.topSlug}/${task.key}.${ext}`;
            await writeImage(file, buffer);
            record = {
              file: `demo/${file}`,
              source: 'baidu',
              query: baiduQuery,
              sourceUrl: item.url,
              title: item.title
            };
            break;
          } catch (error) {
            // 单张图失败则尝试下一张
          }
          await sleep(120);
        }
      } catch (error) {
        console.warn(`[baidu] ${task.key} ${baiduQuery}: ${error.message}`);
      }
      await sleep(300);
    }

    // 2) Bing 图片搜索兜底
    if (!record) {
      const bingQueries = [...new Set([`${task.product.name} 官方图`, query, task.product.name])];
      for (const bingQuery of bingQueries) {
        if (record) break;
        try {
          const urls = (await bingSearch(bingQuery))
            .map((url) => ({ url, score: bingScore(url) }))
            .sort((a, b) => b.score - a.score)
            .slice(0, 8);
          for (const candidate of urls) {
            try {
              const { buffer, ext } = await downloadBingImage(candidate.url);
              const file = `${task.topSlug}/${task.key}.${ext}`;
              await writeImage(file, buffer);
              record = {
                file: `demo/${file}`,
                source: 'bing',
                query: bingQuery,
                sourceUrl: candidate.url
              };
              break;
            } catch (error) {
              // 单张图失败则尝试下一张
            }
            await sleep(120);
          }
        } catch (error) {
          console.warn(`[bing] ${task.key} ${bingQuery}: ${error.message}`);
        }
        await sleep(200);
      }
    }

    // 2) Commons 精确型号兜底
    if (!record) {
      try {
        const hits = await commonsSearch(query, 4);
        if (hits.length) {
          const hit = hits[0];
          const ext = extension(hit.mime, hit.url);
          const file = `${task.topSlug}/${task.key}.${ext}`;
          const buffer = await curlBuffer(hit.url);
          await writeImage(file, buffer);
          record = {
            file: `demo/${file}`,
            source: 'commons',
            query,
            sourceUrl: hit.url,
            title: hit.title
          };
        }
      } catch (error) {
        console.warn(`[commons] ${task.key} ${query}: ${error.message}`);
      }
      await sleep(150);
    }

    if (!record) {
      const pool = manifest.pools[task.product.categoryId] || [];
      if (pool.length) {
        const pickImage = pool[task.productIndex % pool.length];
        record = {
          file: pickImage.file,
          source: 'category-pool',
          query,
          sourceUrl: pickImage.sourceUrl
        };
      }
    }

    if (!record) {
      const fallbacks = manifest.fallbacks[TOP_SLUG[categoryTop.get(task.product.categoryId)] || task.topSlug] || [];
      if (fallbacks.length) {
        const pickImage = fallbacks[task.productIndex % fallbacks.length];
        record = {
          file: pickImage.file,
          source: 'fallback',
          query,
          sourceUrl: pickImage.sourceUrl
        };
      } else {
        record = {
          file: `demo/${task.topSlug}/${task.key}.jpg`,
          source: 'missing',
          query
        };
        console.warn(`[images] no image for ${task.key} ${query}`);
      }
    }

    manifest.products[task.key] = {
      ...record,
      name: task.product.name,
      brand: task.product.brand,
      categoryId: task.product.categoryId,
      storeKey: task.storeKey
    };
    completed += 1;
    if (completed % 20 === 0) console.log(`[images] progress ${completed}/${tasks.length}`);
  }

  const CONCURRENCY = 4;
  for (let i = 0; i < tasks.length; i += CONCURRENCY) {
    await Promise.all(tasks.slice(i, i + CONCURRENCY).map(processOne));
  }

  const values = Object.values(manifest.products);
  manifest.stats = {
    products: values.length,
    baidu: values.filter((item) => item.source === 'baidu').length,
    bing: values.filter((item) => item.source === 'bing').length,
    commons: values.filter((item) => item.source === 'commons').length,
    categoryPool: values.filter((item) => item.source === 'category-pool').length,
    fallback: values.filter((item) => item.source === 'fallback').length,
    missing: values.filter((item) => item.source === 'missing').length,
    stores: Object.keys(manifest.stores).length,
    banners: manifest.banners.length,
    poolCategories: Object.keys(manifest.pools).length,
    poolImages: Object.values(manifest.pools).reduce((sum, list) => sum + list.length, 0)
  };
  await fs.writeFile(MANIFEST_PATH, JSON.stringify(manifest, null, 2), 'utf8');
  console.log('[images] done', manifest.stats);
}

main().catch((error) => {
  console.error(error);
  process.exit(1);
});
