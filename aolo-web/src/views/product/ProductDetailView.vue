<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { addCartItem } from '@/api/member'
import { getProduct } from '@/api/public'
import { getFavoriteStatus, getProductReviews, toggleFavorite, type Review } from '@/api/reviews'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { formatMoney, formatPriceRange, sanitizeHtml, specEntries } from '@/utils/format'
import type { ProductDetail, ProductSku } from '@/api/types'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()

const product = ref<ProductDetail | null>(null)
const loading = ref(true)
const activeImage = ref('')
const quantity = ref(1)
const selected = ref<Record<string, string>>({})
const adding = ref(false)
const favorited = ref(false)
const favoriteCount = ref(0)
const reviews = ref<Review[]>([])
const reviewTotal = ref(0)
const averageRating = ref(0)
const reviewPage = ref(1)

const gallery = computed(() => {
  if (!product.value) return []
  const list = [product.value.mainImage || '', ...(product.value.images || []).map((item) => item.url)]
  return Array.from(new Set(list.filter(Boolean)))
})

const specKeys = computed<[string, string[]][]>(() => {
  if (!product.value) return []
  const map = new Map<string, Set<string>>()
  for (const sku of product.value.skus || []) {
    for (const [key, value] of specEntries(sku.specJson, sku.specText)) {
      if (!map.has(key)) map.set(key, new Set())
      map.get(key)?.add(value)
    }
  }
  return Array.from(map.entries()).map(([key, values]) => [key, Array.from(values)])
})

const matchedSku = computed<ProductSku | null>(() => {
  if (!product.value?.skus?.length) return null
  const keys = Object.keys(selected.value)
  if (!keys.length) return product.value.skus[0]
  return (
    product.value.skus.find((sku) => {
      const entries = specEntries(sku.specJson, sku.specText)
      return entries.every(([key, value]) => !selected.value[key] || selected.value[key] === value)
    }) || null
  )
})

const displayPrice = computed(() => {
  if (matchedSku.value) return formatMoney(matchedSku.value.price)
  if (!product.value) return ''
  return formatPriceRange(product.value.minPrice, product.value.maxPrice)
})

const detailHtml = computed(() => sanitizeHtml(product.value?.detailHtml))

async function loadProduct() {
  loading.value = true
  try {
    product.value = await getProduct(route.params.id as string)
    activeImage.value = gallery.value[0] || ''
    selected.value = {}
    const firstSku = product.value.skus?.find((sku) => sku.availableStock > 0) || product.value.skus?.[0]
    if (firstSku) {
      for (const [key, value] of specEntries(firstSku.specJson, firstSku.specText)) selected.value[key] = value
    }
  } finally {
    loading.value = false
  }
}

async function addToCart(goCart = false) {
  if (!auth.isLogin) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  if (!matchedSku.value) {
    ElMessage.warning('请选择完整的商品规格')
    return
  }
  if (matchedSku.value.availableStock <= 0) {
    ElMessage.warning('该规格暂时缺货')
    return
  }
  adding.value = true
  try {
    await addCartItem({ productId: product.value!.id, skuId: matchedSku.value.id, quantity: quantity.value })
    cart.refresh()
    ElMessage.success('已加入购物车')
    if (goCart) router.push('/cart')
  } finally {
    adding.value = false
  }
}

async function loadExtras(id: number) {
  if (auth.token) {
    try {
      const st = await getFavoriteStatus(id)
      favorited.value = st.favorited
      favoriteCount.value = st.favoriteCount
    } catch { /* 未登录时忽略 */ }
  }
  try {
    const res = await getProductReviews(id, { pageNum: 1, pageSize: 5 })
    reviews.value = res.reviews.list
    reviewTotal.value = res.reviewCount
    averageRating.value = res.averageRating
    reviewPage.value = 1
  } catch { /* 评价加载失败不阻塞 */ }
}

async function toggleFav() {
  if (!auth.token) {
    ElMessage.warning('登录后才能收藏')
    return
  }
  const res = await toggleFavorite(product.value!.id)
  favorited.value = res.favorited
  favoriteCount.value = res.favoriteCount
  ElMessage.success(res.favorited ? '已收藏' : '已取消收藏')
}

function formatTime(v: string) {
  const d = new Date(v)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function moreReviews() {
  const next = reviewPage.value + 1
  const res = await getProductReviews(product.value!.id, { pageNum: next, pageSize: 5 })
  reviews.value.push(...res.reviews.list)
  reviewPage.value = next
}

async function load() {
  await loadProduct()
  if (product.value) loadExtras(product.value.id)
}

watch(() => route.params.id, load)
onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page">
    <template v-if="product">
      <nav class="crumbs">
        <router-link to="/">首页</router-link>
        <span>/</span>
        <router-link to="/products">全部商品</router-link>
        <span>/</span>
        <span class="current">{{ product.name }}</span>
      </nav>

      <div class="detail">
        <div class="gallery card">
          <div class="main-image">
            <img :src="activeImage || '/logo.svg'" :alt="product.name" />
          </div>
          <div v-if="gallery.length > 1" class="thumbs">
            <button
              v-for="image in gallery"
              :key="image"
              class="thumb"
              :class="{ active: image === activeImage }"
              @click="activeImage = image"
            >
              <img :src="image" alt="" />
            </button>
          </div>
        </div>

        <div class="info">
          <div class="meter">
            <span class="pill gray">{{ product.categoryId ? '平台审核' : '自营' }}</span>
            <span class="metric">限时直降 · 满 99 包邮</span>
          </div>
          <h1 class="title">{{ product.name }}</h1>
          <p class="subtitle">{{ product.subtitle }}</p>

          <div class="price-box">
            <span class="price big">{{ displayPrice }}</span>
            <span class="stock">库存 {{ matchedSku?.availableStock ?? 0 }} 件</span>
          </div>

          <div v-for="[key, values] in specKeys" :key="key" class="spec-row">
            <div class="spec-label">{{ key }}</div>
            <div class="spec-values">
              <button
                v-for="value in values"
                :key="value"
                class="spec-btn"
                :class="{ active: selected[key] === value }"
                @click="selected[key] = value"
              >
                {{ value }}
              </button>
            </div>
          </div>

          <div class="spec-row">
            <div class="spec-label">数量</div>
            <el-input-number v-model="quantity" :min="1" :max="Math.max(1, matchedSku?.availableStock || 1)" />
          </div>

          <div class="buy-row">
            <el-button size="large" type="primary" :loading="adding" @click="addToCart(false)">加入购物车</el-button>
            <el-button size="large" class="buy-now" :loading="adding" @click="addToCart(true)">立即购买</el-button>
            <button class="fav-btn" :class="{ on: favorited }" @click="toggleFav">
              <span>{{ favorited ? '♥' : '♡' }}</span> {{ favorited ? '已收藏' : '收藏' }}
              <em v-if="favoriteCount">{{ favoriteCount }}</em>
            </button>
          </div>

          <router-link :to="`/stores/${product.storeId}`" class="store-card card">
            <div class="store-logo">{{ product.store?.storeName?.slice(0, 1) || 'A' }}</div>
            <div class="store-info">
              <div class="store-name">{{ product.store?.storeName || product.storeName }}</div>
              <div class="meta">{{ product.store?.description || '平台认证店铺' }}</div>
            </div>
            <span class="store-link">进店逛逛 →</span>
          </router-link>
        </div>
      </div>

      <section class="detail-html card">
        <div class="section-head"><h2 class="section-title">商品详情</h2></div>
        <div v-if="detailHtml" class="rich" v-html="detailHtml"></div>
        <div v-else class="muted">商家暂未填写图文详情</div>
      </section>

      <section class="reviews card">
        <div class="section-head">
          <h2 class="section-title">商品评价 <span class="review-total">({{ reviewTotal }})</span></h2>
          <div v-if="reviewTotal" class="avg"><b>{{ Number(averageRating || 0).toFixed(1) }}</b> 分</div>
        </div>
        <div v-if="reviews.length" class="review-list">
          <div v-for="r in reviews" :key="r.id" class="review-item">
            <div class="review-head">
              <span class="reviewer">{{ r.anonymous ? '匿名用户' : (r.memberName || '买家') }}</span>
              <el-rate :model-value="r.rating" disabled />
              <span class="meta">{{ formatTime(r.createTime) }}</span>
            </div>
            <p class="review-content">{{ r.content || '（未填写文字评价）' }}</p>
            <div v-if="r.images?.length" class="review-imgs">
              <img v-for="(img, i) in r.images" :key="i" :src="img" alt="评价图片" />
            </div>
            <div v-if="r.merchantReply" class="review-reply">商家回复：{{ r.merchantReply }}</div>
          </div>
          <div v-if="reviews.length < reviewTotal" class="more">
            <el-button text @click="moreReviews">查看更多评价</el-button>
          </div>
        </div>
        <el-empty v-else description="还没有评价，期待你的分享" />
      </section>
    </template>
  </div>
</template>

<style scoped>
.crumbs { display: flex; gap: 8px; font-size: 12px; color: var(--muted); margin-bottom: 18px; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); max-width: 40%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.detail { display: grid; grid-template-columns: 480px 1fr; gap: 32px; align-items: start; }
.gallery { padding: 16px; }
.main-image { aspect-ratio: 1 / 1; border-radius: 10px; overflow: hidden; background: var(--surface-2); }
.main-image img { width: 100%; height: 100%; object-fit: cover; }
.thumbs { display: flex; gap: 8px; margin-top: 12px; }
.thumb { width: 64px; height: 64px; padding: 0; border: 2px solid transparent; border-radius: 8px; overflow: hidden; background: var(--surface-2); cursor: pointer; }
.thumb.active { border-color: var(--accent); }
.thumb img { width: 100%; height: 100%; object-fit: cover; }
.info { display: flex; flex-direction: column; gap: 16px; }
.meter { display: flex; align-items: center; gap: 10px; }
.metric { font-size: 12px; color: var(--muted); }
.title { font-size: 30px; line-height: 1.3; letter-spacing: -0.02em; margin: 0; }
.subtitle { color: var(--muted); font-size: 14px; margin: -6px 0 0; }
.price-box { display: flex; align-items: baseline; gap: 14px; background: #fff6f1; border: 1px solid #f8dccd; border-radius: var(--radius); padding: 16px 18px; }
.price.big { font-size: 34px; }
.stock { font-size: 12px; color: var(--meta); }
.spec-row { display: flex; gap: 16px; align-items: flex-start; }
.spec-label { width: 52px; flex: none; padding-top: 8px; font-size: 13px; color: var(--muted); }
.spec-values { display: flex; flex-wrap: wrap; gap: 8px; }
.spec-btn { padding: 7px 14px; border-radius: 9px; border: 1px solid var(--border); background: var(--surface); font-size: 13px; cursor: pointer; }
.spec-btn:hover { border-color: var(--border-strong); }
.spec-btn.active { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); font-weight: 600; }
.buy-row { display: flex; gap: 12px; margin-top: 4px; }
.buy-now { --el-button-bg-color: #1f2937; --el-button-border-color: #1f2937; --el-button-text-color: #fff; --el-button-hover-bg-color: #111827; --el-button-hover-border-color: #111827; }
.store-card { display: flex; align-items: center; gap: 12px; padding: 14px 16px; margin-top: 6px; }
.store-logo { width: 40px; height: 40px; border-radius: 12px; display: grid; place-items: center; background: #1f2937; color: #fff; font-weight: 800; }
.store-info { flex: 1; min-width: 0; }
.store-name { font-weight: 700; font-size: 14px; }
.store-link { color: var(--accent); font-size: 13px; font-weight: 600; }
.detail-html { margin-top: 40px; padding: 8px 28px 28px; }
.rich { font-size: 14px; line-height: 1.9; color: #333; }
.rich :deep(img) { max-width: 100%; border-radius: 10px; }
@media (max-width: 900px) {
  .detail { grid-template-columns: 1fr; }
}

.fav-btn { border: 1px solid var(--border); background: #fff; color: var(--muted); border-radius: 999px; padding: 0 14px; height: 40px; cursor: pointer; font-size: 13px; }
.fav-btn.on { color: var(--accent); border-color: var(--accent); background: #fff4ef; }
.fav-btn em { font-style: normal; margin-left: 4px; font-size: 12px; }
.reviews { margin-top: 16px; padding: 18px 20px; }
.review-total { font-size: 13px; color: var(--meta); font-weight: 400; }
.avg { font-size: 12px; color: var(--muted); }
.avg b { font-size: 22px; color: var(--accent); margin-right: 2px; }
.review-list { display: flex; flex-direction: column; }
.review-item { padding: 14px 0; border-top: 1px dashed var(--border); }
.review-item:first-child { border-top: 0; }
.review-head { display: flex; align-items: center; gap: 10px; }
.reviewer { font-size: 13px; font-weight: 600; }
.review-content { margin: 8px 0 0; font-size: 14px; line-height: 1.7; }
.review-imgs { display: flex; gap: 8px; margin-top: 10px; }
.review-imgs img { width: 72px; height: 72px; border-radius: 8px; object-fit: cover; border: 1px solid var(--border); }
.review-reply { margin-top: 10px; background: #faf9f7; border-radius: 8px; padding: 8px 10px; font-size: 12.5px; color: var(--muted); }
.more { text-align: center; padding-top: 8px; }
.meta { font-size: 12px; color: var(--meta); }
</style>
