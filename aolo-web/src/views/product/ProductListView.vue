<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import ProductCard from '@/components/ProductCard.vue'
import { getCategoryTree, getProducts } from '@/api/public'
import type { Category, ProductCard as ProductCardType } from '@/api/types'

const route = useRoute()
const router = useRouter()

const categories = ref<Category[]>([])
const list = ref<ProductCardType[]>([])
const total = ref(0)
const loading = ref(false)
const sort = ref('latest')
const minPrice = ref<string>('')
const maxPrice = ref<string>('')
const pageNum = ref(1)
const pageSize = 12

const activeCategory = computed(() => {
  const value = route.query.categoryId
  return value ? Number(value) : 0
})
const keyword = computed(() => (typeof route.query.keyword === 'string' ? route.query.keyword : ''))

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
    list.value = res.list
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

function changePage(page: number) {
  pageNum.value = page
  load()
}

watch(
  () => route.query,
  () => {
    pageNum.value = 1
    load()
  },
)

onMounted(async () => {
  const [tree] = await Promise.all([getCategoryTree(), load()])
  categories.value = tree
})
</script>

<template>
  <div class="container page">
    <div class="list-head">
      <div>
        <h1 class="page-title">{{ keyword ? `“${keyword}” 的搜索结果` : '全部商品' }}</h1>
        <p class="page-sub">共 {{ total }} 件商品，平台审核后上架</p>
      </div>
      <div class="filters">
        <el-select v-model="sort" class="sort-select" @change="applyPrice">
          <el-option v-for="item in sortOptions" :key="item.value" :label="item.label" :value="item.value" />
        </el-select>
        <div class="price-filter">
          <el-input v-model="minPrice" placeholder="最低价" class="price-input" />
          <span class="dash">—</span>
          <el-input v-model="maxPrice" placeholder="最高价" class="price-input" />
          <el-button @click="applyPrice">筛选</el-button>
        </div>
      </div>
    </div>

    <div class="cat-row">
      <button class="cat-tab" :class="{ active: !activeCategory }" @click="selectCategory(0)">全部</button>
      <button
        v-for="item in categories"
        :key="item.id"
        class="cat-tab"
        :class="{ active: activeCategory === item.id }"
        @click="selectCategory(item.id)"
      >
        {{ item.name }}
      </button>
    </div>

    <div v-loading="loading">
      <div v-if="list.length" class="product-grid">
        <ProductCard v-for="item in list" :key="item.id" :product="item" />
      </div>
      <div v-else-if="!loading" class="empty-box">
        <div class="big">⌁</div>
        <div>没有找到符合条件的商品，换个关键词试试</div>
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
  </div>
</template>

<style scoped>
.list-head { display: flex; justify-content: space-between; align-items: flex-end; gap: 24px; flex-wrap: wrap; }
.filters { display: flex; gap: 12px; align-items: center; flex-wrap: wrap; }
.sort-select { width: 150px; }
.price-filter { display: flex; align-items: center; gap: 8px; }
.price-input { width: 92px; }
.dash { color: var(--meta); }
.cat-row { display: flex; flex-wrap: wrap; gap: 8px; margin: 6px 0 20px; }

@media (max-width: 720px) {
  .list-head { gap: 14px; }
  .filters { width: 100%; row-gap: 10px; }
  .sort-select { width: 150px; }
  .price-filter { flex-wrap: wrap; }
  .price-input { width: 84px; }
}
.cat-tab {
  padding: 7px 14px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--surface);
  font-size: 13px;
  color: var(--muted);
  cursor: pointer;
}
.cat-tab:hover { color: var(--fg); border-color: var(--border-strong); }
.cat-tab.active { background: var(--accent); border-color: var(--accent); color: #fff; font-weight: 600; }
.pager { display: flex; justify-content: flex-end; padding: 24px 0 8px; }
</style>
