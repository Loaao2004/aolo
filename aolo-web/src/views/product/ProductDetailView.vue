<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import Icon from '@/components/Icon.vue'
import ProductCard from '@/components/ProductCard.vue'
import { addCartItem } from '@/api/member'
import { getProduct, getProducts } from '@/api/public'
import { getFavoriteStatus, getProductReviews, toggleFavorite, type Review } from '@/api/reviews'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { formatMoney, formatPriceRange, sanitizeHtml, specEntries } from '@/utils/format'
import type { ProductCard as ProductCardType, ProductDetail, ProductSku } from '@/api/types'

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
const reviewLoading = ref(false)
const activeTab = ref<'desc' | 'spec' | 'reviews'>('desc')
const related = ref<ProductCardType[]>([])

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

const stockLeft = computed(() => matchedSku.value?.availableStock ?? 0)
const detailHtml = computed(() => sanitizeHtml(product.value?.detailHtml))
const specRows = computed(() => {
  if (!product.value?.skus?.length) return []
  const sku = product.value.skus[0]
  return [...specEntries(sku.specJson, sku.specText), ['SKU 编码', sku.skuCode] as [string, string]]
})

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
    void loadRelated()
  } finally {
    loading.value = false
  }
}

async function loadRelated() {
  if (!product.value) return
  try {
    const res = await getProducts({ categoryId: product.value.categoryId, pageNum: 1, pageSize: 5 })
    related.value = (res.list || []).filter((p) => p.id !== product.value!.id).slice(0, 4)
  } catch { related.value = [] }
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
  reviewLoading.value = true
  try {
    const res = await getProductReviews(id, { pageNum: 1, pageSize: 5 })
    reviews.value = res.reviews.list
    reviewTotal.value = res.reviewCount
    averageRating.value = res.averageRating
    reviewPage.value = 1
  } catch { /* 评价加载失败不阻塞 */ } finally {
    reviewLoading.value = false
  }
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

function hideBrokenImage(e: Event) {
  ;(e.target as HTMLImageElement).style.display = 'none'
}

function formatTime(v: string) {
  const d = new Date(v)
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

async function moreReviews() {
  const next = reviewPage.value + 1
  reviewLoading.value = true
  try {
    const res = await getProductReviews(product.value!.id, { pageNum: next, pageSize: 5 })
    reviews.value.push(...res.reviews.list)
    reviewPage.value = next
  } finally {
    reviewLoading.value = false
  }
}

async function load() {
  await loadProduct()
  if (product.value) loadExtras(product.value.id)
}

watch(() => route.params.id, load)
onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page detail-page">
    <template v-if="product">
      <nav class="crumbs">
        <router-link to="/">首页</router-link>
        <Icon name="chevron-right" :size="13" />
        <router-link to="/products">全部商品</router-link>
        <Icon name="chevron-right" :size="13" />
        <span class="current">{{ product.name }}</span>
      </nav>

      <div class="detail-layout">
        <section class="gallery">
          <div class="gallery-main">
            <img :src="activeImage || '/logo.svg'" :alt="product.name" />
            <span class="tag-badge">平台审核</span>
          </div>
          <div v-if="gallery.length > 1" class="thumbs">
            <button
              v-for="image in gallery"
              :key="image"
              class="thumb"
              :class="{ active: image === activeImage }"
              type="button"
              @click="activeImage = image"
            >
              <img :src="image" alt="" />
            </button>
          </div>
        </section>

        <section class="info">
          <div class="service-row">
            <span class="pill"><Icon name="badge-check" :size="14" />平台审核</span>
            <span class="metric">满 99 包邮 · 7 天无理由 · 售后无忧</span>
          </div>
          <h1 class="title">{{ product.name }}</h1>
          <p class="subtitle">{{ product.subtitle }}</p>

          <div class="price-box">
            <div class="price-line">
              <span class="price big">{{ displayPrice }}</span>
              <span class="stock" :class="{ empty: stockLeft <= 0 }">{{ stockLeft > 0 ? `库存 ${stockLeft} 件` : '暂时缺货' }}</span>
            </div>
            <div class="price-note"><Icon name="truck" :size="14" />多店直发 · 48 小时发货</div>
          </div>

          <div v-for="[key, values] in specKeys" :key="key" class="spec-row">
            <div class="spec-label">{{ key }}</div>
            <div class="spec-values">
              <button
                v-for="value in values"
                :key="value"
                class="spec-btn"
                :class="{ active: selected[key] === value }"
                type="button"
                @click="selected[key] = value"
              >
                {{ value }}
              </button>
            </div>
          </div>

          <div class="spec-row">
            <div class="spec-label">数量</div>
            <div class="qty-wrap">
              <el-input-number v-model="quantity" :min="1" :max="Math.max(1, stockLeft)" />
              <span class="qty-tip">{{ stockLeft > 0 ? `最多 ${stockLeft} 件` : '该规格缺货' }}</span>
            </div>
          </div>

          <div class="buy-row">
            <button class="btn btn-primary btn-lg" type="button" :disabled="adding || stockLeft <= 0" @click="addToCart(false)">
              <Icon name="bag" :size="16" />加入购物车
            </button>
            <button class="btn btn-ink btn-lg" type="button" :disabled="adding || stockLeft <= 0" @click="addToCart(true)">立即购买</button>
            <button class="fav-btn" :class="{ on: favorited }" type="button" @click="toggleFav">
              <Icon name="heart" :size="16" />{{ favorited ? '已收藏' : '收藏' }}<em v-if="favoriteCount">{{ favoriteCount }}</em>
            </button>
          </div>

          <router-link :to="`/stores/${product.storeId}`" class="store-card">
            <img v-if="product.store?.logo" class="store-logo" :src="product.store.logo" alt="" />
            <div v-else class="store-logo">{{ (product.store?.storeName || product.storeName || 'A').slice(0, 1) }}</div>
            <div class="store-info">
              <div class="store-name">{{ product.store?.storeName || product.storeName }}</div>
              <div class="meta">{{ product.store?.description || '平台认证店铺' }}</div>
            </div>
            <span class="store-link">进店逛逛 <Icon name="arrow-right" :size="14" /></span>
          </router-link>
        </section>
      </div>

      <section class="detail-panel">
        <div class="dt-tabs" role="tablist">
          <button type="button" class="dt-tab" :class="{ active: activeTab === 'desc' }" @click="activeTab = 'desc'">商品详情</button>
          <button type="button" class="dt-tab" :class="{ active: activeTab === 'spec' }" @click="activeTab = 'spec'">规格参数</button>
          <button type="button" class="dt-tab" :class="{ active: activeTab === 'reviews' }" @click="activeTab = 'reviews'">
            用户评价 <em>({{ reviewTotal }})</em>
          </button>
        </div>

        <div v-show="activeTab === 'desc'" class="dt-body">
          <div v-if="detailHtml" class="rich" v-html="detailHtml"></div>
          <div v-else class="empty-inline">商家暂未填写图文详情</div>
        </div>

        <div v-show="activeTab === 'spec'" class="dt-body">
          <table v-if="specRows.length" class="spec-table">
            <tbody>
              <tr v-for="[key, value] in specRows" :key="key">
                <th>{{ key }}</th>
                <td>{{ value }}</td>
              </tr>
            </tbody>
          </table>
          <div v-else class="empty-inline">暂无规格信息</div>
        </div>

        <div v-show="activeTab === 'reviews'" class="dt-body" v-loading="reviewLoading">
          <div v-if="reviewTotal" class="review-summary">
            <div class="score"><b>{{ Number(averageRating || 0).toFixed(1) }}</b><span>综合评分</span></div>
            <div class="review-count">{{ reviewTotal }} 条评价</div>
          </div>
          <div v-if="reviews.length" class="review-list">
            <div v-for="r in reviews" :key="r.id" class="review-item">
              <div class="review-head">
                <span class="avatar">{{ (r.memberName || '匿').slice(0, 1) }}</span>
                <span class="reviewer">{{ r.anonymous ? '匿名用户' : (r.memberName || '买家') }}</span>
                <el-rate :model-value="r.rating" disabled size="small" />
                <span class="meta">{{ formatTime(r.createTime) }}</span>
              </div>
              <p class="review-content">{{ r.content || '（未填写文字评价）' }}</p>
              <div v-if="r.images?.length" class="review-imgs">
                <img v-for="(img, i) in r.images" :key="i" :src="img" alt="评价图片" @error="hideBrokenImage" />
              </div>
              <div v-if="r.merchantReply" class="review-reply">商家回复：{{ r.merchantReply }}</div>
            </div>
            <div v-if="reviews.length < reviewTotal" class="more">
              <button class="btn btn-ghost btn-sm" type="button" @click="moreReviews">查看更多评价</button>
            </div>
          </div>
          <el-empty v-else description="还没有评价，期待你的分享" />
        </div>
      </section>

      <section v-if="related.length" class="related">
        <div class="section-head">
          <div>
            <span class="eyebrow">YOU MAY ALSO LIKE</span>
            <h2 class="section-title">看了又看</h2>
          </div>
          <router-link class="section-link" to="/products">更多商品 <Icon name="arrow-right" :size="15" /></router-link>
        </div>
        <div class="product-grid">
          <ProductCard v-for="item in related" :key="item.id" :product="item" />
        </div>
      </section>

      <div class="mobile-bar">
        <button class="mb-fav" type="button" :class="{ on: favorited }" @click="toggleFav">
          <Icon name="heart" :size="20" />
          <span>{{ favorited ? '已收藏' : '收藏' }}</span>
        </button>
        <button class="btn btn-ghost mb-cart" type="button" :disabled="adding || stockLeft <= 0" @click="addToCart(false)">加入购物车</button>
        <button class="btn btn-primary mb-buy" type="button" :disabled="adding || stockLeft <= 0" @click="addToCart(true)">立即购买</button>
      </div>
    </template>
  </div>
</template>

<style scoped>
.detail-page { padding-bottom: 72px; }
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); max-width: 46%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.detail-layout { display: grid; grid-template-columns: 1.02fr 0.98fr; gap: 40px; align-items: start; padding: 26px 0 8px; }
.gallery { min-width: 0; }
.gallery-main { position: relative; aspect-ratio: 1 / 1; border-radius: var(--radius-lg); background: #fff; border: 1px solid var(--border); overflow: hidden; }
.gallery-main img { width: 100%; height: 100%; object-fit: contain; padding: 28px; }
.tag-badge { position: absolute; left: 16px; top: 16px; background: var(--ink); color: #fff; font-size: 11.5px; padding: 6px 12px; border-radius: 999px; }
.thumbs { display: flex; gap: 10px; margin-top: 12px; overflow-x: auto; padding-bottom: 2px; }
.thumb { flex: none; width: 74px; height: 74px; padding: 0; border: 2px solid transparent; border-radius: 12px; overflow: hidden; background: #fff; cursor: pointer; border-color: var(--border); }
.thumb.active { border-color: var(--accent); }
.thumb img { width: 100%; height: 100%; object-fit: contain; padding: 6px; }

.info { display: flex; flex-direction: column; gap: 16px; min-width: 0; }
.service-row { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.pill { display: inline-flex; align-items: center; gap: 4px; background: var(--primary-soft); color: var(--primary-deep); border: 1px solid #f2d3c4; font-size: 11px; font-weight: 600; padding: 1px 6px; border-radius: 6px; line-height: 1.5; }
.metric { font-size: 12px; color: var(--muted); }
.title { font-family: var(--font-display); font-size: clamp(26px, 2.4vw, 34px); font-weight: 700; line-height: 1.25; letter-spacing: -.012em; margin: 0; color: var(--fg); }
.subtitle { color: var(--muted); font-size: 14px; margin: -8px 0 0; }

.price-box { background: linear-gradient(120deg, #fdf3ec, #fbf7f1); border: 1px solid #f0dfd2; border-radius: var(--radius-lg); padding: 18px 20px; display: flex; flex-direction: column; gap: 8px; }
.price-line { display: flex; align-items: baseline; gap: 14px; flex-wrap: wrap; }
.price.big { font-size: 38px; font-weight: 800; color: var(--price); letter-spacing: -.02em; }
.stock { font-size: 12px; color: var(--muted); }
.stock.empty { color: var(--red, #d14343); }
.price-note { display: inline-flex; align-items: center; gap: 6px; color: var(--accent-dark); font-size: 12.5px; }

.spec-row { display: flex; gap: 16px; align-items: flex-start; }
.spec-label { width: 56px; flex: none; padding-top: 8px; font-size: 13px; color: var(--muted); }
.spec-values { display: flex; flex-wrap: wrap; gap: 8px; }
.spec-btn { padding: 8px 16px; border-radius: 10px; border: 1px solid var(--border); background: var(--surface); font-size: 13px; color: var(--fg); cursor: pointer; transition: all .15s; }
.spec-btn:hover { border-color: var(--border-strong); }
.spec-btn.active { border-color: var(--accent); color: var(--accent-dark); background: var(--accent-soft); font-weight: 600; }
.qty-wrap { display: flex; align-items: center; gap: 12px; }
.qty-tip { font-size: 12px; color: var(--muted); }

.buy-row { display: flex; gap: 12px; margin-top: 4px; flex-wrap: wrap; align-items: center; }
.btn { display: inline-flex; align-items: center; justify-content: center; gap: 6px; height: 42px; padding: 0 18px; border-radius: var(--radius); border: 1px solid transparent; font-size: 14px; font-weight: 600; cursor: pointer; transition: all .16s; }
.btn:disabled { opacity: .55; cursor: not-allowed; }
.btn-lg { height: 48px; padding: 0 26px; }
.btn-primary { background: var(--accent); color: #fff; }
.btn-primary:hover:not(:disabled) { background: var(--accent-dark); }
.btn-ink { background: var(--ink); color: #fff; }
.btn-ink:hover:not(:disabled) { background: #111; }
.btn-ghost { background: var(--surface); color: var(--fg); border-color: var(--border-strong); }
.btn-ghost:hover:not(:disabled) { border-color: var(--accent); color: var(--accent); }
.btn-sm { height: 36px; padding: 0 16px; font-size: 13px; }
.fav-btn { display: inline-flex; align-items: center; gap: 6px; height: 48px; padding: 0 18px; border-radius: var(--radius); border: 1px solid var(--border-strong); background: var(--surface); color: var(--muted); font-size: 13px; cursor: pointer; }
.fav-btn.on { color: var(--accent); border-color: var(--accent); background: var(--accent-soft); }
.fav-btn em { font-style: normal; font-size: 12px; }

.store-card { display: flex; align-items: center; gap: 12px; padding: 14px 16px; border: 1px solid var(--border); border-radius: var(--radius-lg); background: var(--surface); text-decoration: none; color: inherit; transition: border-color .16s, box-shadow .16s; }
.store-card:hover { border-color: var(--border-strong); box-shadow: var(--shadow-sm); }
.store-logo { width: 44px; height: 44px; border-radius: 12px; object-fit: cover; display: grid; place-items: center; background: var(--ink); color: #fff; font-weight: 800; flex: none; }
.store-info { flex: 1; min-width: 0; }
.store-name { font-weight: 700; font-size: 14px; color: var(--fg); }
.store-link { display: inline-flex; align-items: center; gap: 4px; color: var(--accent-dark); font-size: 12.5px; font-weight: 600; white-space: nowrap; }
.meta { font-size: 12px; color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; margin-top: 2px; }

.detail-panel { margin-top: 44px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); padding: 8px 28px 28px; }
.dt-tabs { display: flex; gap: 6px; border-bottom: 1px solid var(--border); margin-bottom: 20px; }
.dt-tab { padding: 14px 16px; border: 0; background: transparent; color: var(--muted); font-size: 14px; font-weight: 600; cursor: pointer; border-bottom: 2px solid transparent; }
.dt-tab em { font-style: normal; font-weight: 400; font-size: 12px; }
.dt-tab.active { color: var(--accent-dark); border-bottom-color: var(--accent); }
.dt-body { min-height: 120px; }
.rich { font-size: 14px; line-height: 1.95; color: var(--fg); }
.rich :deep(img) { max-width: 100%; border-radius: 10px; }
.empty-inline { color: var(--muted); font-size: 13px; padding: 28px 0; text-align: center; }
.spec-table { width: 100%; border-collapse: collapse; font-size: 13.5px; }
.spec-table th { width: 160px; text-align: left; padding: 12px 14px; background: var(--surface-warm); color: var(--muted); font-weight: 600; border-bottom: 1px solid var(--border); }
.spec-table td { padding: 12px 14px; border-bottom: 1px solid var(--border); color: var(--fg); }

.review-summary { display: flex; align-items: baseline; gap: 16px; padding: 6px 0 16px; }
.score b { font-size: 34px; color: var(--accent); margin-right: 6px; }
.score span { font-size: 12px; color: var(--muted); }
.review-count { font-size: 12.5px; color: var(--muted); }
.review-list { display: flex; flex-direction: column; }
.review-item { padding: 16px 0; border-top: 1px dashed var(--border); }
.review-head { display: flex; align-items: center; gap: 10px; }
.avatar { width: 30px; height: 30px; border-radius: 50%; background: var(--accent-soft); color: var(--accent-dark); display: grid; place-items: center; font-size: 13px; font-weight: 700; }
.reviewer { font-size: 13px; font-weight: 600; }
.review-content { margin: 10px 0 0; font-size: 14px; line-height: 1.75; }
.review-imgs { display: flex; gap: 8px; margin-top: 10px; flex-wrap: wrap; }
.review-imgs img { width: 76px; height: 76px; border-radius: 10px; object-fit: cover; border: 1px solid var(--border); }
.review-reply { margin-top: 10px; background: var(--surface-warm); border-radius: 8px; padding: 8px 10px; font-size: 12.5px; color: var(--muted); }
.more { text-align: center; padding-top: 12px; }
.meta { font-size: 12px; color: var(--muted); }

.related { margin-top: 52px; }
.section-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; margin-bottom: 20px; }
.eyebrow { margin: 0; }
.section-title { font-size: clamp(22px, 2.2vw, 30px); font-weight: 900; letter-spacing: -.02em; margin: 6px 0 0; }
.section-link { display: inline-flex; align-items: center; gap: 4px; color: var(--muted); font-size: 13px; text-decoration: none; }
.section-link:hover { color: var(--accent); }

.mobile-bar { display: none; }

@media (max-width: 1023px) {
  .detail-layout { grid-template-columns: 1fr; gap: 24px; padding-top: 18px; }
  .gallery-main { max-width: 560px; margin: 0 auto; }
  .thumbs { justify-content: center; }
  .detail-panel { margin-top: 28px; padding: 6px 16px 18px; }
  .spec-table th { width: 120px; }
}
@media (max-width: 900px) {
  .detail-page { padding-bottom: 132px; }
  .buy-row { display: none; }
  .mobile-bar {
    display: flex; align-items: center; gap: 10px;
    position: fixed; left: 0; right: 0; bottom: 56px; z-index: 60;
    padding: 10px 14px calc(10px + env(safe-area-inset-bottom));
    background: rgba(251, 247, 241, .96); border-top: 1px solid var(--border);
    backdrop-filter: blur(10px);
  }
  .mb-fav { display: flex; flex-direction: column; align-items: center; gap: 2px; border: 0; background: transparent; color: var(--muted); font-size: 11px; cursor: pointer; padding: 0 6px; }
  .mb-fav.on { color: var(--accent); }
  .mb-cart { flex: 1; height: 44px; }
  .mb-buy { flex: 1; height: 44px; }
  .title { font-size: 24px; }
  .price.big { font-size: 30px; }
  .dt-tab { flex: 1; padding: 12px 6px; font-size: 13px; white-space: nowrap; }
  .dt-tab em { font-size: 11px; }
}

/* ---------- T-1218 V4：画廊/价格/规格/购买按钮 ---------- */
.gallery-main { border-radius: var(--radius-feature); box-shadow: var(--shadow-md); background: linear-gradient(180deg, #fffdfb, #fbf5ee); }
.tag-badge { background: var(--grad-sunset); box-shadow: 0 6px 14px rgba(227, 93, 47, .3); }
.thumb { border-radius: 14px; }
.thumb.active { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(227, 93, 47, .15); }
.price-box { background: linear-gradient(120deg, #fff1e6, #fbf7f1); border-color: #f0d3c4; box-shadow: var(--shadow-sm); }
.price.big { font-family: var(--font-display); color: var(--primary-deep); }
.spec-btn.active { background: var(--grad-ink); color: #fff; border-color: transparent; }
.btn-primary { background: var(--grad-sunset); box-shadow: 0 8px 18px rgba(227, 93, 47, .28); }
.btn-primary:hover:not(:disabled) { background: linear-gradient(135deg, #ffab77, #e9683c 52%, #d1552b); }
.btn-ink { background: var(--grad-ink); }
.store-logo { background: var(--grad-ink); }
.dt-tab.active { border-bottom-color: var(--primary); }
.detail-panel { background: linear-gradient(180deg, #fffdfb, #fdf8f2); }
.avatar { background: var(--grad-sunset); color: #fff; }
</style>
