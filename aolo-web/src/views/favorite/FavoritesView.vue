<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listFavorites, toggleFavorite, type FavoriteItem } from '@/api/reviews'
import { addCartItem } from '@/api/member'
import { getProduct } from '@/api/public'
import { useCartStore } from '@/stores/cart'
import { formatDateTime, formatPriceRange } from '@/utils/format'

const items = ref<FavoriteItem[]>([])
const loading = ref(false)
const cartStore = useCartStore()
const adding = ref<number | null>(null)

function onImgError(e: Event) {
  const img = e.target as HTMLImageElement
  if (!img.src.endsWith('/logo.svg')) img.src = '/logo.svg'
}

async function load() {
  loading.value = true
  try {
    items.value = await listFavorites()
  } finally {
    loading.value = false
  }
}

async function addToCart(item: FavoriteItem) {
  if (adding.value) return
  adding.value = item.productId
  try {
    const product = await getProduct(item.productId)
    const sku = product.skus?.find((s) => s.availableStock > 0) || product.skus?.[0]
    if (!sku) {
      ElMessage.warning('该商品暂无可售规格')
      return
    }
    await addCartItem({ productId: item.productId, skuId: sku.id, quantity: 1 })
    cartStore.refresh()
    ElMessage.success('已加入购物车')
  } finally {
    adding.value = null
  }
}

async function remove(item: FavoriteItem) {
  await toggleFavorite(item.productId)
  ElMessage.success('已取消收藏')
  await load()
}

function formatTime(v: string) {
  return formatDateTime(v).slice(0, 10)
}

onMounted(load)
</script>

<template>
  <div class="container page">
    <div class="page-head">
      <div>
        <div class="eyebrow">FAVORITES</div>
        <h1>我的收藏</h1>
        <p class="page-sub">收藏的商品会在这里，价格变动不另行提醒。</p>
      </div>
    </div>

    <div v-loading="loading" class="grid">
      <router-link v-for="item in items" :key="item.productId" :to="`/products/${item.productId}`" class="card">
        <img :src="item.mainImage || '/logo.svg'" :alt="item.productName" @error="onImgError" />
        <div class="body">
          <div class="name">{{ item.productName }}</div>
          <div class="price">{{ formatPriceRange(item.minPrice, null) }}</div>
          <div class="meta">
            <span>{{ item.saleStatus === 'ON_SALE' ? '在售' : '已下架' }}</span>
            <span>{{ formatTime(item.createTime) }}</span>
          </div>
        </div>
        <div class="actions">
          <button type="button" class="cart-btn" :disabled="item.saleStatus !== 'ON_SALE' || adding === item.productId" @click.prevent.stop="addToCart(item)">
            {{ adding === item.productId ? '加入中…' : '加入购物车' }}
          </button>
          <button type="button" class="remove-btn" @click.prevent.stop="remove(item)">取消收藏</button>
        </div>
      </router-link>
      <el-empty v-if="!loading && !items.length" description="还没有收藏的商品" />
    </div>
  </div>
</template>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: flex-start; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 14px; margin-top: 16px; }
.card { position: relative; background: #fff; border: 1px solid var(--border); border-radius: 12px; overflow: hidden; color: inherit; }
.card img { display: block; width: 100%; aspect-ratio: 1; object-fit: cover; background: #f4f2ee; }
.body { padding: 10px 12px 12px; }
.name { font-size: 13.5px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.price { margin-top: 4px; color: var(--accent); font-weight: 700; }
.meta { margin-top: 6px; display: flex; justify-content: space-between; font-size: 11.5px; color: var(--meta); }
.actions { display: flex; gap: 8px; padding: 0 12px 12px; }
.cart-btn { flex: 1; border: 0; border-radius: 8px; background: var(--accent); color: #fff; font-size: 12.5px; font-weight: 600; padding: 8px 0; cursor: pointer; }
.cart-btn:disabled { background: var(--surface-2); color: var(--meta); cursor: not-allowed; }
.remove-btn { border: 1px solid var(--border); border-radius: 8px; background: var(--surface); color: var(--muted); font-size: 12.5px; padding: 8px 10px; cursor: pointer; }
.remove-btn:hover { color: #b94a3f; border-color: #e8c4c0; }

@media (max-width: 960px) {
  .grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
}
@media (max-width: 640px) {
  .grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .body { padding: 9px 10px 10px; }
  .name { font-size: 13px; }
  .price { font-size: 14px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
  .meta { flex-direction: column; gap: 2px; }
}
</style>
