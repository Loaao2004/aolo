<script setup lang="ts">
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import Icon from '@/components/Icon.vue'
import ProductCard from '@/components/ProductCard.vue'
import { getStore, getStoreProducts } from '@/api/public'
import type { ProductCard as ProductCardType, StoreInfo } from '@/api/types'

const route = useRoute()
const store = ref<StoreInfo | null>(null)
const list = ref<ProductCardType[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 12
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const id = route.params.id as string
    const [info, products] = await Promise.all([
      getStore(id),
      getStoreProducts(id, { pageNum: pageNum.value, pageSize }),
    ])
    store.value = info
    list.value = products.list
    total.value = products.total
  } finally {
    loading.value = false
  }
}

function changePage(page: number) {
  pageNum.value = page
  load()
}

watch(() => route.params.id, () => {
  pageNum.value = 1
  load()
})
onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page">
    <section v-if="store" class="store-head card">
      <div class="store-logo">{{ store.storeName?.slice(0, 1) || 'A' }}</div>
      <div class="store-copy">
        <h1 class="store-name">{{ store.storeName }}</h1>
        <p class="muted">{{ store.description || '平台认证店铺' }}</p>
      </div>
      <div class="store-meta">
        <div class="num">{{ total }}</div>
        <div class="meta">在售商品</div>
      </div>
    </section>

    <div class="section-head"><h2 class="section-title">店内商品</h2></div>
    <div v-if="list.length" class="product-grid">
      <ProductCard v-for="item in list" :key="item.id" :product="item" />
    </div>
    <div v-else-if="!loading" class="empty-box">
      <div class="big"><Icon name="store" :size="36" /></div>
      <div>店铺暂时没有上架商品</div>
    </div>

    <div v-if="total > pageSize" class="pager">
      <el-pagination background layout="prev, pager, next" :total="total" :page-size="pageSize" :current-page="pageNum" @current-change="changePage" />
    </div>
  </div>
</template>

<style scoped>
.store-head { display: flex; align-items: center; gap: 18px; padding: 26px 28px; margin-bottom: 6px; }
.store-logo { width: 64px; height: 64px; border-radius: 18px; display: grid; place-items: center; background: #1f2937; color: #fff; font-size: 26px; font-weight: 800; }
.store-copy { flex: 1; }
.store-name { font-size: 24px; margin: 0 0 4px; letter-spacing: -0.02em; }
.store-meta { text-align: right; }
.store-meta .num { font-size: 26px; font-weight: 800; }
.pager { display: flex; justify-content: flex-end; padding: 24px 0 8px; }
</style>
