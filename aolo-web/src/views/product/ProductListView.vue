<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import ProductCard from '@/components/ProductCard.vue'
import { getProduct, getProducts } from '@/api/public'
import { useCategories } from '@/composables/useCategories'
import type { Category, ProductCard as ProductCardType } from '@/api/types'

const route = useRoute()
const router = useRouter()

const { tree: catTree, counts: catCounts, categoryIcon, loadCategories } = useCategories()
const categories = computed<Category[]>(() => catTree.value)
const list = ref<ProductCardType[]>([])
const total = ref(0)
const loading = ref(false)
const sort = ref('latest')
const minPrice = ref<string>('')
const maxPrice = ref<string>('')
const pageNum = ref(1)
const pageSize = 12
const filtersOpen = ref(false)

const activeCategory = computed(() => {
  const value = route.query.categoryId
  return value ? Number(value) : 0
})
const keyword = computed(() => (typeof route.query.keyword === 'string' ? route.query.keyword : ''))
const activeCategoryName = computed(() => categories.value.find((c) => c.id === activeCategory.value)?.name || '')
const freeShipping = ref(false)
const inStock = ref(false)
const activeCount = computed(() => {
  let n = 1
  if (minPrice.value || maxPrice.value) n++
  if (freeShipping.value) n++
  if (inStock.value) n++
  return n
})

const sortOptions = [
  { label: '最新上架', value: 'latest' },
  { label: '价格从低到高', value: 'priceAsc' },
  { label: '价格从高到低', value: 'priceDesc' },
]

async function load() {
  loading.value = true
  try {
    const res = await getProducts({
      keyword: keyword.value || undefined,
      categoryId: activeCategory.value || undefined,
      minPrice: minPrice.value ? Number(minPrice.value) : undefined,
      maxPrice: maxPrice.value ? Number(maxPrice.value) : undefined,
      sort: sort.value,
      pageNum: pageNum.value,
      pageSize,
    })
    let rows = res.list
    if (freeShipping.value) rows = rows.filter((p) => p.minPrice >= 99)
    if (inStock.value) {
      const details = await Promise.all(rows.map((p) => getProduct(p.id).catch(() => null)))
      rows = rows.filter((_, i) => {
        const detail = details[i]
        if (!detail) return false
        const stock = (detail.skus || []).reduce((sum, sku) => sum + (sku.stock || 0), 0)
        return stock > 0
      })
    }
    list.value = rows
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function selectCategory(id: number) {
  router.push({ path: '/products', query: { ...route.query, categoryId: id || undefined, pageNum: undefined } })
}

function applyPrice() {
  pageNum.value = 1
  load()
}

function resetFilters() {
  minPrice.value = ''
  maxPrice.value = ''
  freeShipping.value = false
  inStock.value = false
  router.push({ path: '/products', query: keyword.value ? { keyword: keyword.value } : {} })
}

function changePage(page: number) {
  pageNum.value = page
  load()
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

watch(
  () => route.query,
  () => {
    pageNum.value = 1
    load()
  },
)

onMounted(async () => {
  await Promise.all([loadCategories(), load()])
})
</script>

<template>
  <div class="container page list-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <Icon name="chevron-right" :size="13" />
      <span v-if="keyword">搜索“{{ keyword }}”</span>
      <span v-else-if="activeCategoryName">{{ activeCategoryName }}</span>
      <span v-else class="current">全部商品</span>
    </nav>

    <div class="page-head">
      <div>
        <h1 class="page-title">{{ keyword ? `“${keyword}” 的搜索结果` : activeCategoryName || '全部商品' }}</h1>
        <p class="page-desc">平台审核后上架 · 满 99 包邮</p>
      </div>
      <div class="head-side">
        <button class="filter-toggle" type="button" @click="filtersOpen = !filtersOpen">
          <Icon name="filter" :size="16" /> 筛选<span v-if="activeCount > 1" class="dot">{{ activeCount }}</span>
        </button>
      </div>
    </div>

    <div class="list-toolbar">
      <span class="result-count">共 {{ total }} 件</span>
      <el-select v-model="sort" class="sort-select" @change="applyPrice">
        <el-option v-for="item in sortOptions" :key="item.value" :label="item.label" :value="item.value" />
      </el-select>
    </div>

    <div class="products-layout">
      <aside class="filter-panel" :class="{ open: filtersOpen }">
        <div class="filter-block">
          <div class="filter-label">分类</div>
          <div class="cat-list">
            <button class="cat-item" :class="{ active: !activeCategory }" type="button" @click="selectCategory(0)">
              <Icon name="grid" :size="16" />
              <span class="cat-name">全部商品</span>
            </button>
            <button
              v-for="item in categories"
              :key="item.id"
              class="cat-item"
              :class="{ active: activeCategory === item.id }"
              type="button"
              @click="selectCategory(item.id)"
            >
              <Icon :name="categoryIcon(item.name)" :size="16" />
              <span class="cat-name">{{ item.name }}</span>
              <em v-if="catCounts[item.id]">{{ catCounts[item.id] }}</em>
            </button>
          </div>
        </div>

        <div class="filter-block">
          <div class="filter-label">服务</div>
          <div class="toggle-list">
            <button class="toggle-item" :class="{ active: freeShipping }" type="button" @click="freeShipping = !freeShipping; applyPrice()">
              <span class="toggle-box"><Icon name="check" :size="12" /></span>
              仅看包邮
            </button>
            <button class="toggle-item" :class="{ active: inStock }" type="button" @click="inStock = !inStock; applyPrice()">
              <span class="toggle-box"><Icon name="check" :size="12" /></span>
              仅看有货
            </button>
          </div>
        </div>

        <div class="filter-block">
          <div class="filter-label">价格区间</div>
          <div class="price-filter">
            <el-input v-model="minPrice" placeholder="最低" inputmode="numeric" class="price-input" />
            <span class="dash">—</span>
            <el-input v-model="maxPrice" placeholder="最高" inputmode="numeric" class="price-input" />
          </div>
          <div class="filter-actions">
            <button class="btn btn-primary btn-sm" type="button" @click="applyPrice">应用筛选</button>
            <button class="btn btn-ghost btn-sm" type="button" @click="resetFilters">重置</button>
          </div>
        </div>
      </aside>

      <section class="list-main">
        <div v-loading="loading" class="list-scroll">
          <div v-if="list.length" class="product-grid">
            <ProductCard v-for="item in list" :key="item.id" :product="item" />
          </div>
          <div v-else-if="!loading" class="empty-box">
            <div class="big">⌁</div>
            <div>没有找到符合条件的商品</div>
            <button class="btn btn-ghost btn-sm" style="margin-top: 14px" type="button" @click="resetFilters">清空筛选</button>
          </div>
        </div>

        <div v-if="total > pageSize" class="pager">
          <el-pagination
            background
            layout="prev, pager, next"
            :total="total"
            :page-size="pageSize"
            :current-page="pageNum"
            @current-change="changePage"
          />
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.list-page { padding-bottom: 72px; }
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 24px; padding: 14px 0 22px; flex-wrap: wrap; }
.page-title { font-family: var(--font-display); font-size: var(--fs-page); font-weight: 700; letter-spacing: -0.012em; line-height: 1.25; margin: 0; color: var(--fg); }
.page-desc { margin-top: 6px; color: var(--muted); font-size: 13.5px; }
.head-side { display: flex; align-items: center; gap: 10px; }
.list-toolbar { display: flex; align-items: center; justify-content: space-between; gap: 16px; margin: 2px 0 16px; }
.result-count { font-size: 12.5px; color: var(--muted); }
.toolbar-sort { width: 150px; }

.filter-toggle { display: none; align-items: center; gap: 6px; height: 38px; padding: 0 14px; border-radius: var(--radius); border: 1px solid var(--border); background: var(--surface); color: var(--fg); font-size: 13px; cursor: pointer; }
.filter-toggle .dot { width: 16px; height: 16px; border-radius: 50%; background: var(--accent); color: #fff; font-size: 10px; display: grid; place-items: center; }
.sort-select { width: 168px; }

.products-layout { display: grid; grid-template-columns: 232px 1fr; gap: 24px; align-items: start; }
.filter-panel { position: sticky; top: 92px; max-height: calc(100vh - 116px); overflow-y: auto; display: flex; flex-direction: column; gap: 18px; padding: 16px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); }
.filter-block + .filter-block { border-top: 1px dashed var(--border); padding-top: 16px; }
.filter-label { font-size: 12px; font-weight: 700; letter-spacing: .08em; color: var(--muted); margin-bottom: 10px; }
.cat-list { display: flex; flex-direction: column; gap: 2px; }
.cat-item { display: flex; align-items: center; gap: 10px; padding: 9px 10px; border-radius: 10px; border: 0; background: transparent; color: var(--fg); font-size: 13px; text-align: left; cursor: pointer; }
.cat-item :deep(svg) { color: var(--muted); }
.cat-item .cat-name { flex: 1; }
.cat-item em { font-style: normal; font-size: 11px; color: var(--muted); }
.cat-item:hover { background: var(--surface-warm); }
.cat-item.active { background: var(--accent); color: #fff; }
.cat-item.active :deep(svg), .cat-item.active em { color: rgba(255, 255, 255, .85); }
.toggle-list { display: flex; flex-direction: column; gap: 8px; }
.toggle-item { display: flex; align-items: center; gap: 8px; padding: 6px 2px; border: 0; background: transparent; color: var(--fg); font-size: 13px; cursor: pointer; }
.toggle-box { width: 18px; height: 18px; border-radius: 5px; border: 1px solid var(--border-strong); display: grid; place-items: center; color: transparent; transition: all .14s; }
.toggle-item.active .toggle-box { background: var(--accent); border-color: var(--accent); color: #fff; }
.sort-tabs { display: flex; flex-direction: column; gap: 2px; }
.sort-tab { text-align: left; padding: 8px 10px; border-radius: 9px; border: 0; background: transparent; color: var(--fg); font-size: 13px; cursor: pointer; }
.sort-tab:hover { background: var(--surface-warm); color: var(--accent-dark); }
.sort-tab.active { background: var(--accent-soft); color: var(--accent-dark); font-weight: 700; }
.price-filter { display: flex; align-items: center; gap: 6px; }
.price-input { min-width: 0; }
.price-input :deep(.el-input__wrapper) { padding: 2px 8px; }
.price-input :deep(.el-input__inner) { font-size: 12.5px; }
.dash { color: var(--muted); }
.filter-actions { display: flex; gap: 8px; margin-top: 10px; }
.btn { display: inline-flex; align-items: center; justify-content: center; height: 38px; padding: 0 16px; border-radius: var(--radius); border: 1px solid transparent; font-size: 13px; font-weight: 600; cursor: pointer; white-space: nowrap; }
.btn-primary { background: var(--accent); color: #fff; }
.btn-primary:hover { background: var(--accent-dark); }
.btn-ghost { background: var(--surface); color: var(--fg); border-color: var(--border-strong); }
.btn-ghost:hover { border-color: var(--accent); color: var(--accent); }
.btn-sm { height: 34px; padding: 0 12px; font-size: 12.5px; flex: 1; }

.list-main { min-width: 0; }
.list-scroll { min-height: 320px; }
.pager { display: flex; justify-content: flex-end; padding: 24px 0 0; }

@media (max-width: 1023px) {
  .products-layout { grid-template-columns: 1fr; }
  .filter-panel { position: static; display: none; }
  .filter-panel.open { display: flex; }
  .filter-toggle { display: inline-flex; }
}
@media (max-width: 720px) {
  .page-head { align-items: flex-start; }
  .head-side { width: 100%; justify-content: space-between; }
  .sort-select { width: auto; flex: 1; max-width: 200px; }
  .filter-panel { padding: 14px; }
  .cat-list { flex-direction: row; flex-wrap: wrap; gap: 6px; }
  .cat-item { border: 1px solid var(--border); border-radius: 999px; padding: 6px 12px; font-size: 12px; }
  .sort-tabs { flex-direction: row; flex-wrap: wrap; gap: 6px; }
  .sort-tab { border: 1px solid var(--border); border-radius: 999px; padding: 6px 12px; font-size: 12px; }
  .pager { justify-content: center; }
}

/* ===== T-1218 批次4 · 买家列表筛选 V4（仅视觉） ===== */
.filter-panel { background: linear-gradient(170deg, #fffdfa, #fbf6ee); border-radius: 20px; }
.filter-label { color: var(--accent-dark); }
.cat-item.active { background: var(--grad-sunset); box-shadow: 0 4px 12px rgba(227, 93, 47, .28); }
.sort-tab.active { background: var(--grad-ink); color: #fff; }
.sort-tab.active:hover { color: #fff; }
.toggle-item.active .toggle-box { background: var(--grad-sunset); border-color: transparent; }
.btn-primary { background: var(--grad-sunset); box-shadow: var(--glow); }
.btn-primary:hover { background: var(--grad-sunset); filter: brightness(1.05); }
</style>
