import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';

const __dirname = path.dirname(fileURLToPath(import.meta.url));
const taxonomy = JSON.parse(fs.readFileSync(path.join(__dirname, 'categories.json'), 'utf8'));
const templates = JSON.parse(fs.readFileSync(path.join(__dirname, 'leaf-products.json'), 'utf8'));

const categoryById = new Map(taxonomy.categories.map((c) => [c.id, c]));

export const TARGET_PER_LEAF = 12;

export function topIdOf(categoryId) {
  let node = categoryById.get(categoryId);
  while (node && node.level > 1) node = categoryById.get(node.parentId);
  return node ? node.id : 0;
}

/** 顶层店铺序号：按 catalog 顺序累计，storeId / storeSeq 均从 1 开始 */
export function storeLayout(catalog) {
  const stores = [];
  let seq = 0;
  for (const top of catalog) {
    for (const store of top.stores) {
      seq += 1;
      stores.push({ seq, store, top });
    }
  }
  return stores;
}

/**
 * 为每个三级分类补齐商品：
 * 1) 第一轮补足总件数到 target（保持既有 key 顺序稳定）；
 * 2) 第二轮为“在售不足 target”的分类追加补位商品（追加在末尾，不移动已有 key）。
 * 审核/下架样本只存在于原始目录商品（id<=432），扩充商品默认全部在售。
 */
export function buildExtras(catalog, target = TARGET_PER_LEAF) {
  const totalByLeaf = new Map();
  let catalogSeq = 0;
  const offShelfByLeaf = new Map();
  for (const top of catalog) {
    for (const store of top.stores) {
      for (const product of store.products) {
        catalogSeq += 1;
        totalByLeaf.set(product.categoryId, (totalByLeaf.get(product.categoryId) || 0) + 1);
        const offShelf = catalogSeq > 20 && catalogSeq <= 432 && (catalogSeq % 43) <= 2;
        if (offShelf) {
          offShelfByLeaf.set(product.categoryId, (offShelfByLeaf.get(product.categoryId) || 0) + 1);
        }
      }
    }
  }

  const storesByTop = new Map();
  for (const item of storeLayout(catalog)) {
    if (!storesByTop.has(item.top.topCategoryId)) storesByTop.set(item.top.topCategoryId, []);
    storesByTop.get(item.top.topCategoryId).push(item);
  }

  const leaves = taxonomy.categories
    .filter((c) => c.level === 3)
    .sort((a, b) => a.id - b.id);

  const extras = [];
  let nextId = 432;

  function makeProducts(leaf, template, topId, pool, leafIndex, start, count) {
    const created = [];
    for (let i = 0; i < count; i += 1) {
      const idx = start + i;
      const brands = template.brands;
      const variants = template.variants;
      const brand = brands[idx % brands.length];
      const variant = variants[Math.floor(idx / brands.length) % variants.length];
      const [min, max] = template.price;
      const ratio = ((idx * 37 + leaf.id) % 12) / 12;
      const price = Math.round((min + (max - min) * ratio) * 100) / 100;
      const storeItem = pool[(leafIndex + idx) % pool.length];
      const id = nextId + 1;
      nextId = id;
      const product = {
        id,
        key: `p${String(id).padStart(3, '0')}`,
        storeId: storeItem.seq,
        storeSeq: storeItem.seq,
        merchantId: storeItem.seq,
        topId,
        categoryId: leaf.id,
        name: `${brand} ${template.item} ${variant}`,
        brand,
        subtitle: `${variant}${template.item}，品质好物之选`,
        price,
      };
      extras.push(product);
      created.push(product);
    }
    return created;
  }

  // 第一轮：补足总件数
  const leafCursor = new Map();
  const firstRound = new Map();
  for (const leaf of leaves) {
    const template = templates[leaf.id];
    if (!template) throw new Error(`leaf-products.json 缺少分类 ${leaf.id} ${leaf.name}`);
    const existingTotal = totalByLeaf.get(leaf.id) || 0;
    const need = target - existingTotal;
    const topId = topIdOf(leaf.id);
    const pool = storesByTop.get(topId) || [];
    if (!pool.length) throw new Error(`分类 ${leaf.id} 找不到所属顶层店铺`);
    const leafIndex = (leafCursor.get(topId) || 0);
    leafCursor.set(topId, leafIndex + 1);
    const created = need > 0 ? makeProducts(leaf, template, topId, pool, leafIndex, 0, need) : [];
    firstRound.set(leaf.id, { template, topId, pool, leafIndex, created: created.length });
  }

  // 第二轮：在售不足 target 的分类追加补位（只追加在末尾）
  for (const leaf of leaves) {
    const state = firstRound.get(leaf.id);
    const existingTotal = totalByLeaf.get(leaf.id) || 0;
    const onSale = existingTotal - (offShelfByLeaf.get(leaf.id) || 0) + state.created;
    const shortfall = target - onSale;
    if (shortfall <= 0) continue;
    makeProducts(leaf, state.template, state.topId, state.pool, state.leafIndex, state.created, shortfall);
  }
  return extras;
}
