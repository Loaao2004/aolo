<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import Icon from '@/components/Icon.vue'
import ProductCard from '@/components/ProductCard.vue'
import { getBanners, getHome, getProducts, searchStores, type PublicBanner } from '@/api/public'
import type { Category, HomeData, ProductCard as ProductCardType } from '@/api/types'
import { listSeckillActivities, createSeckillOrder, type SeckillActivity, type SeckillItem } from '@/api/seckill'
import { listAddresses } from '@/api/member'
import { formatMoney } from '@/utils/format'
import { useCategories } from '@/composables/useCategories'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const { tree: catTree, covers: catCovers, categoryIcon, loadCategories } = useCategories()

const loading = ref(true)
const home = ref<HomeData>({ banners: [], categoryTree: [], latestProducts: [] })
const banners = ref<PublicBanner[]>([])
const heroActive = ref<number | null>(null)
const heroFlyoutOpen = ref(false)
let heroOpenTimer: ReturnType<typeof setTimeout> | undefined
let heroCloseTimer: ReturnType<typeof setTimeout> | undefined

function clearHeroTimers() {
  if (heroOpenTimer) { clearTimeout(heroOpenTimer); heroOpenTimer = undefined }
  if (heroCloseTimer) { clearTimeout(heroCloseTimer); heroCloseTimer = undefined }
}
function openHeroNow() {
  clearHeroTimers()
  heroFlyoutOpen.value = true
}
function openHeroSoon(id: number) {
  heroActive.value = id
  if (heroCloseTimer) { clearTimeout(heroCloseTimer); heroCloseTimer = undefined }
  if (heroFlyoutOpen.value || heroOpenTimer) return
  heroOpenTimer = setTimeout(() => {
    heroOpenTimer = undefined
    heroFlyoutOpen.value = true
  }, 80)
}
function closeHeroSoon() {
  if (heroOpenTimer) { clearTimeout(heroOpenTimer); heroOpenTimer = undefined }
  if (heroCloseTimer) clearTimeout(heroCloseTimer)
  heroCloseTimer = setTimeout(() => {
    heroCloseTimer = undefined
    heroFlyoutOpen.value = false
  }, 250)
}
onUnmounted(clearHeroTimers)
const storeTotal = ref(0)
const productTotal = ref(0)
const seckill = ref<SeckillActivity | null>(null)
const seckillLeft = ref('')
const products = ref<ProductCardType[]>([])
const prodLoading = ref(false)
const activeCat = ref<number | undefined>(undefined)
const bannerIndex = ref(0)

let timer = 0

const categoryList = computed<Category[]>(() => {
  const source = catTree.value.length ? catTree.value : home.value.categoryTree || []
  return source.slice(0, 12)
})
const heroActiveCat = computed<Category | null>(() => {
  return categoryList.value.find((c) => c.id === heroActive.value) || categoryList.value[0] || null
})
const zones = computed(() => {
  const defs = [
    { key: 'digital', eyebrow: 'DIGITAL PICKS', title: '数码上新', sub: '手机 / 电脑 / 智能穿戴', name: '数码', cls: 'zone-digital' },
    { key: 'home', eyebrow: 'HOME EDIT', title: '家居焕新', sub: '厨房 / 餐具 / 卧室', name: '家居生活', cls: 'zone-home' },
    { key: 'beauty', eyebrow: 'BEAUTY GIFT', title: '美妆礼遇', sub: '护肤 / 彩妆 / 香氛', name: '美妆个护', cls: 'zone-beauty' },
    { key: 'food', eyebrow: 'FRESH DAILY', title: '食品尝鲜', sub: '零食 / 生鲜 / 茶饮', name: '食品生鲜', cls: 'zone-food' },
  ]
  return defs.map((def) => {
    const cat = categoryList.value.find((c) => c.name === def.name)
    return { ...def, id: cat?.id, image: cat ? catCovers.value[cat.id] || '' : '' }
  })
})
const featured = computed(() => home.value.latestProducts?.[0] || products.value[0] || null)
const floatProduct = computed(() => home.value.latestProducts?.[1] || home.value.latestProducts?.[0] || null)
const floatA = computed(() => products.value[2] || home.value.latestProducts?.[2] || null)
const floatB = computed(() => products.value[3] || home.value.latestProducts?.[3] || null)
const heroChip = computed(() => (banners.value.length ? banners.value[bannerIndex.value]?.title || '本期精选' : featured.value?.name || '精选好物'))
const chips = computed(() => [{ id: undefined as number | undefined, name: '全部' }, ...categoryList.value.slice(0, 8).map((c) => ({ id: c.id, name: c.name }))])

const stores = computed(() => {
  const pool = [...(home.value.latestProducts || []), ...products.value]
  const map = new Map<number, { id: number; name: string; images: string[]; count: number }>()
  for (const p of pool) {
    if (!p.storeId) continue
    const entry = map.get(p.storeId) || { id: p.storeId, name: p.storeName, images: [], count: 0 }
    entry.count += 1
    if (p.mainImage && entry.images.length < 2 && !entry.images.includes(p.mainImage)) entry.images.push(p.mainImage)
    map.set(p.storeId, entry)
  }
  return [...map.values()].slice(0, 4)
})


const buyingId = ref<number | null>(null)
let addressCache: Awaited<ReturnType<typeof listAddresses>> | null = null

/** 首页秒杀卡：登录后直接下单并进入收银台 */
async function buySeckill(item: SeckillItem) {
  if (!auth.isLogin) {
    router.push({ path: '/login', query: { redirect: '/' } })
    return
  }
  if (item.remainingStock <= 0) {
    ElMessage.warning('已售罄，看看其他商品吧')
    return
  }
  if (buyingId.value) return
  buyingId.value = item.id
  try {
    if (!addressCache) addressCache = await listAddresses()
    const def = addressCache.find((a) => a.isDefault) || addressCache[0]
    if (!def) {
      ElMessage.warning('请先添加收货地址')
      router.push('/addresses')
      return
    }
    const res = await createSeckillOrder(item.id, {
      addressId: def.id,
      quantity: 1,
      requestId: `sk-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`,
    })
    ElMessage.success('抢购成功，正在前往收银台')
    router.push(`/pay/${res.orderNo}`)
  } catch {
    // 错误提示由请求拦截器统一处理
  } finally {
    buyingId.value = null
  }
}

function goCat(cat?: Category | null) {
  if (!cat) return
  router.push({ path: '/products', query: { categoryId: String(cat.id) } })
}

function goLeaf(cat: Category) {
  router.push({ path: '/products', query: { categoryId: String(cat.id) } })
}

function openBanner(b: PublicBanner) {
  if (!b.linkUrl) return
  if (b.linkUrl.startsWith('/')) router.push(b.linkUrl)
  else window.open(b.linkUrl, '_blank')
}

function tickSeckill() {
  const act = seckill.value
  if (!act) return
  const diff = new Date(act.endTime).getTime() - Date.now()
  if (diff <= 0) {
    seckillLeft.value = ''
    return
  }
  const s = Math.floor(diff / 1000)
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const sec = s % 60
  const mm = `${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`
  seckillLeft.value = h >= 24 ? `${Math.floor(h / 24)} 天 ${String(h % 24).padStart(2, '0')}:${mm}` : `${String(h).padStart(2, '0')}:${mm}`
}

async function loadRecommend(categoryId?: number) {
  activeCat.value = categoryId
  prodLoading.value = true
  try {
    const res = await getProducts({ pageNum: 1, pageSize: 8, categoryId })
    products.value = res.list || []
  } catch {
    products.value = []
  } finally {
    prodLoading.value = false
  }
}

onMounted(async () => {
  try {
    const [h, bs, acts] = await Promise.all([
      getHome().catch(() => ({ banners: [], categoryTree: [], latestProducts: [] } as HomeData)),
      getBanners('HOME_TOP').catch(() => []),
      listSeckillActivities().catch(() => []),
    ])
    home.value = h
    banners.value = bs || []
    await loadCategories()
    if (categoryList.value.length && !heroActive.value) heroActive.value = categoryList.value[0].id
    searchStores(undefined, 100)
      .then((list) => { storeTotal.value = list?.length || 0 })
      .catch(() => { storeTotal.value = 0 })
    getProducts({ pageNum: 1, pageSize: 1 })
      .then((res) => { productTotal.value = res.total || 0 })
      .catch(() => { productTotal.value = 0 })
    seckill.value = (acts || []).find((a) => a.phase === 'ONGOING') || null
    if (seckill.value) {
      tickSeckill()
      timer = window.setInterval(tickSeckill, 1000)
    }
    await loadRecommend()
  } finally {
    loading.value = false
  }
})

onUnmounted(() => { if (timer) window.clearInterval(timer) })
</script>

<template>
  <div class="home">
    <!-- Hero -->
    <section class="hero">
      <div class="container hero-inner">
        <aside
          class="hero-cats"
          :class="{ 'is-open': heroFlyoutOpen }"
          aria-label="全部分类"
          @mouseleave="closeHeroSoon"
          @focusout="closeHeroSoon"
        >
          <div class="hero-cats-head">
            <Icon name="grid" :size="16" />
            <span>全部分类</span>
          </div>
          <div class="hero-cat-list">
            <button
              v-for="cat in categoryList"
              :key="cat.id"
              type="button"
              class="hero-cat"
              :class="{ 'is-active': heroActiveCat?.id === cat.id }"
              @mouseenter="openHeroSoon(cat.id)"
              @focus="openHeroSoon(cat.id)"
              @click="goCat(cat)"
            >
              <Icon :name="categoryIcon(cat.name)" :size="16" />
              <span>{{ cat.name }}</span>
              <Icon name="chevron-right" :size="13" class="hero-cat-arrow" />
            </button>
          </div>
          <div v-if="heroActiveCat" class="hero-cat-flyout" @mouseenter="openHeroNow">
            <div class="flyout-head">
              <div>
                <span class="eyebrow">ALL CATEGORIES</span>
                <b>{{ heroActiveCat.name }}</b>
              </div>
              <button class="flyout-more" type="button" @click="goCat(heroActiveCat)">查看全部 →</button>
            </div>
            <div class="flyout-groups">
              <div v-for="group in heroActiveCat.children || []" :key="group.id" class="flyout-group">
                <b>{{ group.name }}</b>
                <div class="cat-links">
                  <button
                    v-for="leaf in group.children || []"
                    :key="leaf.id"
                    class="cat-leaf"
                    type="button"
                    @click="goLeaf(leaf)"
                  >
                    {{ leaf.name }}
                  </button>
                  <span v-if="!group.children?.length" class="cat-leaf is-muted">进入 {{ group.name }}</span>
                </div>
              </div>
            </div>
          </div>
        </aside>

        <div class="hero-copy">
          <span class="eyebrow">AOLO SELECT</span>
          <h1 class="hero-title">把好物，<br /><em>带回家。</em></h1>
          <p class="hero-sub">12 大品类 · 平台逐件审核。数码、家居、美妆、食品，挑真正值得买的那一件。</p>
          <div class="hero-actions">
            <button class="btn btn-primary" type="button" @click="router.push('/products')">开始逛逛</button>
            <button class="btn btn-ghost" type="button" @click="router.push('/seckill')">今日秒杀</button>
          </div>
          <div class="hero-note">
            <span><Icon name="badge-check" :size="15" />平台审核</span>
            <span><Icon name="refresh-ccw" :size="15" />7 天无理由</span>
            <span><Icon name="truck" :size="15" />满 99 包邮</span>
          </div>
        </div>

        <div class="hero-stage">
          <div class="hero-chip"><Icon name="zap" :size="15" />本期主推 · {{ heroChip }}</div>
          <div class="hero-main-card">
            <el-carousel v-if="banners.length" height="452px" :interval="4500" arrow="never" indicator-position="none" @change="(i: number) => (bannerIndex = i)">
              <el-carousel-item v-for="b in banners" :key="b.id">
                <img class="hero-banner" :src="b.imageUrl" :alt="b.title" @click="openBanner(b)" />
              </el-carousel-item>
            </el-carousel>
            <img
              v-else-if="featured"
              class="hero-product"
              :src="featured.mainImage || '/logo.svg'"
              :alt="featured.name"
              @click="router.push(`/products/${featured.id}`)"
            />
          </div>
          <div v-if="floatA" class="hero-float hf-a">
            <img :src="floatA.mainImage || '/logo.svg'" alt="" />
            <div class="hf-txt"><b>{{ floatA.name }}</b><span>¥{{ floatA.minPrice.toFixed(2) }}</span></div>
          </div>
          <div v-if="floatB" class="hero-float hf-b">
            <img :src="floatB.mainImage || '/logo.svg'" alt="" />
            <div class="hf-txt"><b>{{ floatB.name }}</b><span>¥{{ floatB.minPrice.toFixed(2) }}</span></div>
          </div>
          <div class="hero-stat">
            <b>{{ storeTotal || '—' }}</b>
            <span>家精选店铺</span>
            <em>{{ productTotal || '—' }} 件在售</em>
          </div>
          <div class="hero-rating"><Icon name="star" :size="14" />精选店铺直发 · 售后无忧</div>
        </div>
      </div>
    </section>

    <!-- 分类专区 -->
    <section class="container section">
      <div class="section-head">
        <div>
          <span class="eyebrow">SHOP BY CATEGORY</span>
          <h2 class="section-title">分类专区</h2>
          <p class="section-sub">从 12 个大类出发，找到你的下一件好物。</p>
        </div>
        <router-link class="section-link" to="/products">全部商品 <Icon name="arrow-right" :size="15" /></router-link>
      </div>
      <div class="category-zone">
        <router-link
          v-for="zone in zones"
          :key="zone.key"
          class="zone-card"
          :class="zone.cls"
          :to="{ path: '/products', query: { categoryId: zone.id } }"
        >
          <div class="zone-copy">
            <span class="eyebrow">{{ zone.eyebrow }}</span>
            <b>{{ zone.title }}</b>
            <span>{{ zone.sub }}</span>
          </div>
          <img v-if="zone.image" :src="zone.image" :alt="zone.title" loading="lazy" />
        </router-link>
      </div>
    </section>

    <!-- 秒杀 -->
    <section v-if="seckill" class="container">
      <div class="seckill-block">
        <div class="seckill-head">
          <div class="seckill-title">
            <span class="seckill-badge"><Icon name="zap" :size="14" />限时秒杀</span>
            <h2>{{ seckill.name }}</h2>
            <span class="seckill-sub">{{ seckill.description || '限时低价，售完即止' }}</span>
          </div>
          <div class="countdown">
            <span v-if="seckillLeft">距结束 <b>{{ seckillLeft }}</b></span>
            <router-link class="section-link" to="/seckill">全部秒杀 <Icon name="arrow-right" :size="15" /></router-link>
          </div>
        </div>
        <div class="seckill-grid">
          <router-link
            v-for="item in seckill.items.slice(0, 4)"
            :key="item.id"
            class="seckill-card"
            :to="`/products/${item.productId}`"
          >
            <div class="seckill-media"><img :src="item.productImage || '/logo.svg'" :alt="item.productName" /></div>
            <div class="seckill-body">
              <div class="product-name">{{ item.productName }}</div>
              <div class="seckill-price"><b>{{ formatMoney(item.seckillPrice) }}</b><s>{{ formatMoney(item.originalPrice) }}</s></div>
              <div class="progress"><span :style="{ width: `${item.seckillStock ? Math.min(100, Math.round((item.soldCount / item.seckillStock) * 100)) : 0}%` }" /></div>
              <div class="seckill-meta"><span>已抢 {{ item.soldCount }} 件</span><span>剩 {{ item.remainingStock }} 件</span></div>
              <button
                class="btn btn-primary btn-sm"
                type="button"
                :disabled="buyingId === item.id || item.remainingStock <= 0"
                @click.prevent.stop="buySeckill(item)"
              >
                {{ item.remainingStock <= 0 ? '已售罄' : buyingId === item.id ? '抢购中…' : '立即抢购' }}
              </button>
            </div>
          </router-link>
        </div>
      </div>
    </section>

    <!-- 为你推荐 -->
    <section class="container section" v-loading="prodLoading">
      <div class="section-head">
        <div>
          <span class="eyebrow">FOR YOU</span>
          <h2 class="section-title">为你推荐</h2>
          <p class="section-sub">平台审核好物，挑真正值得买的。</p>
        </div>
        <div class="chips">
          <button
            v-for="chip in chips"
            :key="String(chip.id || 'all')"
            type="button"
            class="chip"
            :class="{ 'is-active': activeCat === chip.id }"
            @click="loadRecommend(chip.id)"
          >
            {{ chip.name }}
          </button>
        </div>
      </div>
      <div v-if="products.length" class="product-grid">
        <ProductCard v-for="item in products" :key="item.id" :product="item" />
      </div>
      <div v-else-if="!prodLoading" class="empty-box">
        <div class="big">⌁</div>
        <div>这个分类还没有上架商品，换个分类逛逛</div>
      </div>
    </section>

    <!-- 精选店铺 -->
    <section v-if="stores.length" class="container section">
      <div class="section-head">
        <div>
          <span class="eyebrow">CURATED STORES</span>
          <h2 class="section-title">精选店铺</h2>
          <p class="section-sub">平台审核店铺，各有所长。</p>
        </div>
        <router-link class="section-link" to="/products">逛逛全部 <Icon name="arrow-right" :size="15" /></router-link>
      </div>
      <div class="store-grid">
        <router-link v-for="store in stores" :key="store.id" class="store-card" :to="`/stores/${store.id}`">
          <div class="store-covers" :class="{ single: store.images.length < 2 }">
            <img v-for="img in store.images.slice(0, 2)" :key="img" :src="img" :alt="store.name" />
          </div>
          <div class="store-body">
            <span class="eyebrow">CURATED STORE</span>
            <h3>{{ store.name }}</h3>
            <p class="sub">近期上新 {{ store.count }} 件</p>
            <span class="text-link">进店逛逛 <Icon name="arrow-right" :size="14" /></span>
          </div>
        </router-link>
      </div>
    </section>

    <!-- 编辑横幅 -->
    <section class="container">
      <div class="editorial">
        <div class="editorial-copy">
          <span class="eyebrow">WEEKLY EDIT</span>
          <h2>每周上新，<br />慢慢挑，不着急。</h2>
          <p>从数码到家居，从美妆到食品，平台每周替你筛一遍。只留下经得起复购的那几件。</p>
          <button class="btn btn-primary" type="button" @click="router.push('/products')">查看全部商品</button>
        </div>
        <div class="editorial-media" aria-hidden="true">
          <img v-if="featured" :src="featured.mainImage || '/logo.svg'" alt="" />
          <img v-if="floatProduct" :src="floatProduct.mainImage || '/logo.svg'" alt="" />
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.home { padding-bottom: 72px; }
.eyebrow { display: inline-block; }

/* ---------- Hero ---------- */
.hero { position: relative; overflow: hidden; }
.hero::before {
  content: ""; position: absolute; inset: 0;
  background-image:
    linear-gradient(rgba(34, 31, 27, .035) 1px, transparent 1px),
    linear-gradient(90deg, rgba(34, 31, 27, .035) 1px, transparent 1px);
  background-size: 64px 64px;
  mask-image: radial-gradient(900px 480px at 60% 30%, #000 20%, transparent 75%);
  pointer-events: none;
}
.hero-inner { position: relative; display: grid; grid-template-columns: 208px minmax(0, 1fr) minmax(0, 1fr); gap: 32px; align-items: center; padding: 48px 0 40px; }
.hero-copy { max-width: 560px; }
.hero-title { margin: 14px 0 18px; font-size: clamp(40px, 4.6vw, 62px); line-height: 1.06; letter-spacing: -.03em; font-weight: 900; color: var(--fg); }
.hero-title em { font-style: normal; color: var(--accent); }
.hero-sub { max-width: 460px; color: var(--muted); font-size: 15px; line-height: 1.9; }
.hero-actions { display: flex; align-items: center; gap: 12px; margin-top: 28px; }
.hero-note { margin-top: 20px; display: flex; align-items: center; gap: 14px; color: var(--muted); font-size: 12.5px; flex-wrap: wrap; }
.hero-note span { display: inline-flex; align-items: center; gap: 5px; }
.hero-note :deep(svg) { color: var(--gold); }
.hero-stage { position: relative; height: 452px; }
.hero-stage::before {
  content: ""; position: absolute; inset: 8% 2% 4% 8%;
  background: radial-gradient(circle at 30% 30%, rgba(227, 93, 47, .22), transparent 62%),
              radial-gradient(circle at 75% 75%, rgba(200, 162, 74, .2), transparent 60%);
  filter: blur(18px); border-radius: 50%;
}
.hero-main-card {
  position: absolute; right: 0; top: 0; width: 78%; height: 100%;
  border-radius: var(--radius-feature); background: var(--surface); border: 1px solid var(--border);
  box-shadow: var(--shadow-lg); overflow: hidden; transform: rotate(-2deg);
}
.hero-main-card :deep(.el-carousel), .hero-main-card :deep(.el-carousel__container) { height: 100% !important; }
.hero-banner, .hero-product { width: 100%; height: 100%; object-fit: cover; display: block; cursor: pointer; }
.hero-product { object-fit: contain; padding: 40px; }
.hero-main-card::after { content: ""; position: absolute; inset: auto 0 0 0; height: 30%; background: linear-gradient(180deg, transparent, rgba(251, 247, 241, .9)); pointer-events: none; }
.hero-cats { position: relative; z-index: 6; align-self: stretch; display: flex; flex-direction: column; padding: 12px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-card); box-shadow: var(--shadow-sm); }
.hero-cats-head { display: flex; align-items: center; gap: 8px; padding: 2px 6px 10px; color: var(--muted); font-size: 11.5px; letter-spacing: .08em; }
.hero-cats-head :deep(svg) { color: var(--accent); }
.hero-cat-list { display: flex; flex-direction: column; gap: 2px; }
.hero-cat { display: flex; align-items: center; gap: 10px; padding: 8px 10px; border: 0; border-radius: 10px; background: transparent; color: var(--fg); font-size: 13px; cursor: pointer; text-align: left; transition: background .16s, color .16s; }
.hero-cat span { flex: 1; }
.hero-cat :deep(svg) { color: var(--muted); transition: color .16s; }
.hero-cat-arrow { opacity: 0; transition: opacity .16s; }
.hero-cat:hover, .hero-cat.is-active { background: var(--accent-soft); color: var(--accent-dark); }
.hero-cat:hover :deep(svg), .hero-cat.is-active :deep(svg) { color: var(--accent); }
.hero-cat:hover .hero-cat-arrow, .hero-cat.is-active .hero-cat-arrow { opacity: 1; }
.hero-cat-flyout { position: absolute; left: calc(100% + 10px); top: 0; width: 480px; padding: 20px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-card); box-shadow: var(--shadow-lg); z-index: 40; visibility: hidden; opacity: 0; transform: translateX(6px); pointer-events: none; transition: opacity .16s, transform .16s, visibility .16s; }
.hero-cats.is-open .hero-cat-flyout { visibility: visible; opacity: 1; transform: none; pointer-events: auto; }
.hero-cat-flyout::before { content: ''; position: absolute; left: -12px; top: 0; bottom: 0; width: 12px; }
/* 侧栏与抽屉之间的无缝悬停走廊：避免鼠标移向抽屉途中触发 mouseleave */
.hero-cats::after { content: ''; position: absolute; top: 0; bottom: 0; right: -12px; width: 12px; }
.flyout-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 12px; border-bottom: 1px solid var(--border); padding-bottom: 12px; margin-bottom: 14px; }
.flyout-head b { display: block; font-size: 17px; margin-top: 2px; color: var(--fg); }
.flyout-more { border: 0; background: transparent; color: var(--accent); font-size: 12px; cursor: pointer; padding: 0; }
.flyout-groups { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px 18px; }
.flyout-group b { font-size: 13px; color: var(--fg); }
.cat-links { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 6px; }
.cat-leaf { border: 0; background: transparent; color: var(--muted); font-size: 12px; padding: 2px 4px; border-radius: 6px; cursor: pointer; transition: all .14s; }
.cat-leaf:hover { color: var(--accent); background: var(--accent-soft); }
.cat-leaf.is-muted { cursor: default; }
.hero-stat { position: absolute; left: 0; bottom: 40px; z-index: 2; display: flex; flex-direction: column; gap: 2px; padding: 14px 18px; background: var(--surface); border: 1px solid var(--border); border-radius: 18px; box-shadow: var(--shadow-md); }
.hero-stat b { font-size: 30px; font-weight: 900; letter-spacing: -.02em; color: var(--fg); line-height: 1.05; }
.hero-stat span { font-size: 12px; color: var(--muted); }
.hero-stat em { font-style: normal; font-size: 11.5px; color: var(--accent-dark); margin-top: 4px; }
.hero-chip {
  position: absolute; top: 28px; left: 8%; z-index: 2;
  display: flex; align-items: center; gap: 8px; padding: 10px 14px;
  background: var(--ink); color: #fff; border-radius: 999px; font-size: 12.5px; box-shadow: var(--shadow-md);
  max-width: 60%; white-space: nowrap; overflow: hidden; text-overflow: ellipsis;
}
.hero-chip :deep(svg) { color: var(--gold); flex: none; }
.hero-rating {
  position: absolute; right: 2%; bottom: 20px; z-index: 2; display: flex; align-items: center; gap: 6px;
  padding: 8px 12px; background: var(--surface); border: 1px solid var(--border); border-radius: 999px;
  font-size: 12px; box-shadow: var(--shadow-sm);
}
.hero-rating :deep(svg) { color: var(--gold); fill: var(--gold); }

/* ---------- 按钮 ---------- */
.btn { display: inline-flex; align-items: center; justify-content: center; gap: 6px; height: 44px; padding: 0 22px; border-radius: var(--radius); font-size: 14px; font-weight: 600; border: 1px solid transparent; cursor: pointer; transition: all .16s; }
.btn-primary { background: var(--accent); color: #fff; }
.btn-primary:hover { background: var(--accent-dark); }
.btn-ghost { background: var(--surface); color: var(--fg); border-color: var(--border-strong); }
.btn-ghost:hover { border-color: var(--accent); color: var(--accent); }
.btn-sm { height: 34px; padding: 0 12px; font-size: 12.5px; width: 100%; margin-top: 4px; }

/* ---------- 价值条 ---------- */
.value-strip { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; padding: 18px 0; border-top: 1px solid var(--border); border-bottom: 1px solid var(--border); }
.value-item { display: flex; align-items: center; gap: 12px; padding: 4px 8px; }
.value-item + .value-item { border-left: 1px solid var(--border); }
.value-icon { width: 40px; height: 40px; display: grid; place-items: center; border-radius: 12px; background: var(--surface); border: 1px solid var(--border); color: var(--accent); flex: none; }
.value-item b { display: block; font-size: 13.5px; color: var(--fg); }
.value-item span { font-size: 12px; color: var(--muted); }

/* ---------- 通用区块 ---------- */
.section { padding: 56px 0 0; }
.section-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 24px; margin-bottom: 22px; flex-wrap: wrap; }
.section-title { font-size: clamp(24px, 2.4vw, 32px); font-weight: 900; letter-spacing: -.02em; line-height: 1.2; margin: 6px 0 0; color: var(--fg); }
.section-sub { margin-top: 6px; color: var(--muted); font-size: 13.5px; }
.section-link { display: inline-flex; align-items: center; gap: 4px; color: var(--muted); font-size: 13px; white-space: nowrap; text-decoration: none; }
.section-link:hover { color: var(--accent); }

/* ---------- 分类专区 ---------- */
.category-zone { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.zone-card { position: relative; display: flex; align-items: center; justify-content: space-between; min-height: 132px; padding: 22px 24px; border-radius: var(--radius-card); overflow: hidden; text-decoration: none; border: 1px solid var(--border); transition: transform .18s, box-shadow .18s; }
.zone-card:hover { transform: translateY(-2px); box-shadow: var(--shadow-md); }
.zone-copy { position: relative; z-index: 2; display: flex; flex-direction: column; gap: 3px; max-width: 62%; }
.zone-copy b { font-size: 22px; font-weight: 900; color: var(--fg); letter-spacing: -.02em; line-height: 1.2; }
.zone-copy span:last-child { font-size: 12.5px; color: var(--muted); }
.zone-card img { position: absolute; right: 0; top: 0; width: 45%; height: 100%; object-fit: cover; z-index: 1; -webkit-mask-image: linear-gradient(to left, #000 52%, transparent 100%); mask-image: linear-gradient(to left, #000 52%, transparent 100%); }
.zone-digital { background: linear-gradient(120deg, #f2f5fb 0%, #faf5ef 100%); }
.zone-home { background: linear-gradient(120deg, #f6f0e5 0%, #fcf8f1 100%); }
.zone-beauty { background: linear-gradient(120deg, #f9eef0 0%, #fdf7f2 100%); }
.zone-food { background: linear-gradient(120deg, #eef4e9 0%, #faf6ee 100%); }

/* ---------- 秒杀 ---------- */
.seckill-block { margin-top: 56px; padding: 28px 28px 30px; background: linear-gradient(135deg, #fdf3ec 0%, #fbf7f1 55%, #f7efe2 100%); border: 1px solid #f0dfd2; border-radius: var(--radius-feature); position: relative; overflow: hidden; }
.seckill-block::before { content: ""; position: absolute; right: -60px; top: -80px; width: 260px; height: 260px; border-radius: 50%; background: radial-gradient(circle, rgba(227, 93, 47, .18), transparent 65%); }
.seckill-head { display: flex; align-items: center; justify-content: space-between; gap: 20px; margin-bottom: 20px; position: relative; flex-wrap: wrap; }
.seckill-title { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.seckill-title h2 { font-size: clamp(22px, 2.2vw, 28px); font-weight: 900; letter-spacing: -.02em; margin: 0; color: var(--fg); }
.seckill-badge { display: inline-flex; align-items: center; gap: 5px; height: 28px; padding: 0 12px; border-radius: 999px; background: var(--accent); color: #fff; font-size: 12px; font-weight: 600; }
.seckill-sub { font-size: 12.5px; color: var(--muted); }
.countdown { display: flex; align-items: center; gap: 8px; font-size: 13px; color: var(--muted); }
.countdown b { font-family: var(--font-mono, ui-monospace, monospace); font-size: 15px; color: var(--accent-dark); background: #fff; border: 1px solid #f0dfd2; border-radius: 8px; padding: 3px 8px; }
.seckill-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 16px; position: relative; }
.seckill-card { display: block; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius); overflow: hidden; transition: transform .18s, box-shadow .18s; text-decoration: none; color: inherit; }
.seckill-card:hover { transform: translateY(-3px); box-shadow: var(--shadow-md); }
.seckill-media { display: block; height: 150px; background: #fff; }
.seckill-media img { width: 100%; height: 100%; object-fit: contain; padding: 16px; }
.seckill-body { padding: 12px 14px 14px; }
.product-name { font-size: 13px; font-weight: 600; color: var(--fg); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.seckill-price { display: flex; align-items: baseline; gap: 8px; margin: 6px 0 10px; }
.seckill-price b { color: var(--accent); font-size: 19px; letter-spacing: -.01em; }
.seckill-price s { color: var(--muted); font-size: 12px; }
.progress { height: 6px; border-radius: 999px; background: var(--accent-soft); overflow: hidden; }
.progress span { display: block; height: 100%; border-radius: inherit; background: linear-gradient(90deg, var(--accent), #f19a6f); }
.seckill-meta { display: flex; justify-content: space-between; font-size: 11.5px; color: var(--muted); margin: 6px 0 10px; }

/* ---------- 推荐 chips ---------- */
.chips { display: flex; flex-wrap: wrap; gap: 8px; }
.chip { height: 34px; padding: 0 14px; border-radius: 999px; border: 1px solid var(--border); background: var(--surface); color: var(--fg); font-size: 12.5px; cursor: pointer; transition: all .16s; }
.chip:hover { border-color: var(--accent); color: var(--accent); }
.chip.is-active { background: var(--accent); border-color: var(--accent); color: #fff; }

/* ---------- 店铺 ---------- */
.store-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 20px; }
.store-card { display: block; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-card); overflow: hidden; text-decoration: none; color: inherit; transition: transform .18s, box-shadow .18s; }
.store-card:hover { transform: translateY(-3px); box-shadow: var(--shadow-md); }
.store-covers { display: grid; grid-template-columns: 1fr 1fr; gap: 1px; background: var(--border); height: 132px; overflow: hidden; border-bottom: 1px solid var(--border); }
.store-covers.single { grid-template-columns: 1fr; }
.store-covers img { min-height: 0; }
.store-covers.single img { object-fit: contain; padding: 12px; }
.store-covers img { width: 100%; height: 100%; object-fit: contain; background: #fff; padding: 10px; }
.store-body { padding: 16px; }
.store-body h3 { margin: 4px 0 0; font-size: 16px; font-weight: 700; color: var(--fg); }
.store-body .sub { margin: 6px 0 12px; font-size: 12px; color: var(--muted); }
.text-link { display: inline-flex; align-items: center; gap: 4px; font-size: 12.5px; color: var(--accent-dark); }

/* ---------- 编辑横幅 ---------- */
.editorial { margin-top: 64px; display: grid; grid-template-columns: 1.1fr .9fr; background: var(--ink); color: #f6f2eb; border-radius: var(--radius-feature); overflow: hidden; }
.editorial-copy { padding: 56px 52px; display: flex; flex-direction: column; justify-content: center; align-items: flex-start; }
/* 墨色反白面：保留金色小标（与 V3.2 金色品牌辅色一致） */
.editorial-copy .eyebrow { color: var(--gold); }
.editorial-copy h2 { margin: 12px 0 14px; font-size: clamp(28px, 3.2vw, 44px); line-height: 1.14; font-weight: 900; letter-spacing: -.02em; color: #f6f2eb; }
.editorial-copy p { color: #c9c1b5; font-size: 14px; max-width: 420px; line-height: 1.8; }
.editorial-copy .btn { margin-top: 26px; }
.editorial-media { position: relative; min-height: 320px; background: #2e2924; }
.editorial-media img { position: absolute; width: 62%; border-radius: 18px; border: 1px solid rgba(255, 255, 255, .08); }
.editorial-media img:first-child { right: 8%; top: 12%; transform: rotate(4deg); }
.editorial-media img:last-child { left: 8%; bottom: 12%; transform: rotate(-5deg); }

/* ---------- 响应式 ---------- */
@media (max-width: 1023px) {
  .hero-inner { grid-template-columns: 1fr; padding: 44px 0 36px; }
  .hero-stage { display: none; }
  .hero-cats { display: none; }
  .value-strip { grid-template-columns: repeat(2, 1fr); }
  .value-item:nth-child(3) { border-left: 0; }
  .category-zone { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .seckill-grid { grid-template-columns: repeat(2, 1fr); }
  .store-grid { grid-template-columns: repeat(2, 1fr); }
  .editorial { grid-template-columns: 1fr; }
  .editorial-media { display: none; }
}
@media (min-width: 768px) and (max-width: 1023px) {
  .hero-inner { grid-template-columns: 1fr 1fr; gap: 24px; align-items: center; padding: 40px 0 34px; }
  .hero-stage { display: block; height: 360px; }
  .hero-main-card { width: 88%; }
  .hero-float { display: none; }
  .hero-chip { font-size: 11.5px; padding: 8px 12px; top: 16px; }
  .hero-rating { display: none; }
  .hero-title { font-size: 40px; }
}
@media (max-width: 720px) {
  .hero-inner { padding: 32px 0 28px; }
  .hero-title { font-size: 40px; }
  .hero-note { font-size: 12px; gap: 10px; }
  .section { padding-top: 40px; }
  .section-head { align-items: flex-start; }
  .value-strip { border-bottom: 0; }
  .value-item { padding: 10px 4px; gap: 10px; align-items: flex-start; }
  .value-icon { width: 34px; height: 34px; }
  .value-item b { font-size: 12.5px; }
  .value-item span { font-size: 11.5px; }
  .value-item + .value-item { border-left: 0; }
  .category-zone { grid-template-columns: 1fr; gap: 12px; }
  .zone-card { min-height: 112px; padding: 16px 18px; }
  .zone-copy b { font-size: 19px; }
  .zone-card img { width: 38%; }
  .hero-stat { display: none; }
  .seckill-block { padding: 18px 16px 20px; border-radius: var(--radius-card); }
  .seckill-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
  .seckill-media { height: 110px; }
  .seckill-media img { padding: 10px; }
  .seckill-price { flex-wrap: wrap; row-gap: 0; }
  .seckill-price b { font-size: 17px; }
  .seckill-price s { width: 100%; }
  .seckill-title h2 { font-size: 20px; }
  .seckill-sub { display: none; }
  .store-grid { grid-template-columns: 1fr; }
  .editorial { border-radius: var(--radius-feature); margin-top: 40px; }
  .editorial-copy { padding: 32px 24px; }
}

/* ===================== V4 视觉焕新层（design/buyer-v4） ===================== */
/* Hero 光晕网格 */
.hero::before {
  background-image:
    radial-gradient(620px 420px at 78% 18%, rgba(255, 138, 76, .20), transparent 62%),
    radial-gradient(520px 420px at 96% 88%, rgba(200, 162, 74, .18), transparent 60%),
    radial-gradient(460px 360px at 8% 96%, rgba(227, 93, 47, .10), transparent 60%),
    radial-gradient(rgba(28, 25, 23, .06) 1px, transparent 1px);
  background-size: auto, auto, auto, 26px 26px;
  mask-image: linear-gradient(180deg, #000, transparent 88%);
}
.hero-copy .eyebrow {
  display: inline-flex; align-items: center; gap: 9px;
  padding: 6px 14px; border-radius: 999px;
  background: var(--primary-soft); border: 1px solid rgba(227, 93, 47, .2);
  color: var(--primary-deep); letter-spacing: .2em;
}
.hero-copy .eyebrow::before {
  content: ""; width: 7px; height: 7px; border-radius: 50%;
  background: var(--primary); animation: v4-pulse 2s infinite;
}
.hero-title { color: var(--ink); }
.hero-title em {
  background: var(--grad-sunset);
  -webkit-background-clip: text; background-clip: text; color: transparent;
}
.hero-sub { color: var(--sub); }
.btn-primary { background: var(--grad-sunset); box-shadow: var(--glow); }
.btn-primary:hover { background: linear-gradient(135deg, #ffab77, #e9683c 52%, #d1552b); transform: translateY(-2px); box-shadow: 0 16px 40px rgba(227, 93, 47, .38); }
.btn-ghost:hover { transform: translateY(-2px); border-color: var(--primary); color: var(--primary-deep); }

/* Hero 视觉：暖色卡 + 旋转光环 + 玻璃浮签 */
.hero-main-card {
  background: radial-gradient(120% 120% at 20% 0%, #fff4ec 0%, #ffe6d6 40%, #f7d9c4 100%);
  border-color: rgba(227, 93, 47, .16);
}
.hero-main-card::before {
  content: ""; position: absolute; left: 50%; top: 50%; width: 320px; height: 320px;
  margin: -160px 0 0 -160px; border-radius: 50%;
  border: 1.5px dashed rgba(227, 93, 47, .28); animation: v4-spin 40s linear infinite; pointer-events: none; z-index: 1;
}
.hero-product { position: relative; z-index: 2; animation: v4-float 6s ease-in-out infinite; }
.hero-chip {
  background: rgba(255, 253, 250, .9); backdrop-filter: blur(10px);
  color: var(--ink); border: 1px solid var(--border); box-shadow: var(--shadow-md);
  animation: v4-float 7s ease-in-out infinite;
}
.hero-chip :deep(svg) { color: var(--primary); }
.hero-stat { background: rgba(255, 253, 250, .9); backdrop-filter: blur(10px); }
.hero-stat b { font-family: var(--font-display); color: var(--ink); }
.hero-rating { background: rgba(255, 253, 250, .9); backdrop-filter: blur(10px); }

/* 区块标题衬线化 */
.section-title { font-family: var(--font-display); font-weight: 700; }
.section-link { padding: 8px 14px; border-radius: 10px; color: var(--primary-deep); font-weight: 600; }
.section-link:hover { background: var(--primary-soft); color: var(--primary-deep); }

/* 分类专区：V4 渐变 + 悬停 */
.zone-card { border-radius: var(--radius-card); }
.zone-card:hover { transform: translateY(-5px); box-shadow: var(--shadow-md); }
.zone-card img { transition: transform .3s var(--ease); }
.zone-card:hover img { transform: scale(1.07); }
.zone-digital { background: linear-gradient(150deg, #eef3fb, #dfe9f7); }
.zone-home { background: linear-gradient(150deg, #f3efe6, #e9e2d2); }
.zone-beauty { background: linear-gradient(150deg, #fbeef0, #f6dde2); }
.zone-food { background: linear-gradient(150deg, #eef5ee, #dcebdd); }
.zone-copy b { font-family: var(--font-display); }

/* 秒杀：墨色大面板 + 白色商品卡 + 倒计时盒 */
.seckill-block {
  background: var(--grad-ink); color: #efe8dd; border: 0;
  border-radius: var(--radius-lg); box-shadow: var(--shadow-lg);
}
.seckill-block::before {
  right: auto; top: auto; inset: 0; width: auto; height: auto; border-radius: 0;
  background:
    radial-gradient(560px 300px at 90% -20%, rgba(227, 93, 47, .4), transparent 60%),
    radial-gradient(420px 260px at 0% 120%, rgba(200, 162, 74, .22), transparent 60%);
}
.seckill-title h2 { color: #fff; font-family: var(--font-display); }
.seckill-sub { color: rgba(239, 232, 221, .6); }
.seckill-badge { background: var(--grad-sunset); box-shadow: var(--glow); border-radius: 11px; height: 34px; }
.countdown { color: rgba(239, 232, 221, .7); }
.countdown b {
  font-family: var(--font-display); font-size: 18px; color: #fff;
  background: rgba(255, 255, 255, .08); border: 1px solid rgba(255, 255, 255, .14);
  border-radius: 11px; padding: 6px 10px; backdrop-filter: blur(4px);
}
.countdown .section-link { color: var(--coral); }
.countdown .section-link:hover { background: rgba(255, 255, 255, .08); color: #fff; }
.seckill-card { background: rgba(255, 253, 250, .96); border: 0; border-radius: 18px; color: var(--ink); }
.seckill-card:hover { transform: translateY(-5px); box-shadow: 0 20px 44px rgba(0, 0, 0, .34); }
.seckill-media { background: var(--surface-warm); }
.product-name { color: var(--ink); }
.seckill-price b { font-family: var(--font-display); font-size: 21px; color: var(--primary-deep); }
.seckill-price s { color: var(--muted); }
.progress { background: var(--primary-soft); }
.progress span { background: var(--grad-sunset); }
.seckill-meta { color: var(--sub); }
.seckill-card .btn-primary { background: var(--grad-sunset); box-shadow: var(--glow); }

/* 推荐 chips：选中墨色 */
.chip.is-active { background: var(--grad-ink); border-color: var(--ink); color: #fff; }

/* 店铺卡 */
.store-card { border-radius: var(--radius-card); }
.store-card:hover { transform: translateY(-4px); box-shadow: var(--shadow-md); }
.store-body h3 { font-family: var(--font-display); }

/* 编辑横幅 → V4 日落渐变会员横幅 */
.editorial { background: var(--grad-sunset); color: #fff; box-shadow: var(--glow); position: relative; }
.editorial::before {
  content: ""; position: absolute; inset: 0; pointer-events: none;
  background: radial-gradient(500px 300px at 92% 10%, rgba(255, 255, 255, .28), transparent 60%);
}
.editorial-copy { position: relative; }
.editorial-copy .eyebrow { color: rgba(255, 255, 255, .85); }
.editorial-copy h2 { color: #fff; font-family: var(--font-display); }
.editorial-copy p { color: rgba(255, 255, 255, .92); }
.editorial-copy .btn-primary { background: #fff; color: var(--primary-deep); box-shadow: 0 12px 30px rgba(0, 0, 0, .18); }
.editorial-copy .btn-primary:hover { background: #fff; transform: translateY(-2px); }
.editorial-media { background: rgba(0, 0, 0, .12); }

/* ---------- 强表现力：Hero 浮动商品卡 + 旋转光环 ---------- */
.hero-stage::after {
  content: ""; position: absolute; left: 50%; top: 50%; width: 420px; height: 420px; margin: -210px 0 0 -210px;
  border-radius: 50%; pointer-events: none; z-index: 0;
  background: conic-gradient(from 0deg, rgba(227, 93, 47, .30), rgba(200, 162, 74, .16), rgba(227, 93, 47, 0) 62%, rgba(227, 93, 47, .30));
  -webkit-mask: radial-gradient(circle, transparent 58%, #000 60%, #000 66%, transparent 68%);
  mask: radial-gradient(circle, transparent 58%, #000 60%, #000 66%, transparent 68%);
  animation: v4-spin 26s linear infinite;
}
.hero-float {
  position: absolute; z-index: 3; display: flex; align-items: center; gap: 10px;
  width: 190px; padding: 10px 12px; border-radius: 16px;
  background: rgba(255, 253, 250, .92); backdrop-filter: blur(12px);
  border: 1px solid var(--border); box-shadow: var(--shadow-md);
}
.hero-float img { width: 44px; height: 44px; border-radius: 10px; object-fit: cover; background: #fff; flex: none; }
.hf-txt { min-width: 0; display: flex; flex-direction: column; gap: 2px; }
.hf-txt b { font-size: 12px; color: var(--ink); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.hf-txt span { font-family: var(--font-display); font-size: 14px; font-weight: 700; color: var(--primary-deep); }
.hf-a { left: -3%; bottom: 16%; animation: v4-float 6.5s ease-in-out infinite; }
.hf-b { right: -2%; top: 4%; animation: v4-float 7.5s ease-in-out .8s infinite; }
/* 专区加高 + 悬停箭头 */
.zone-card { min-height: 168px; }
.zone-card::after {
  content: "→"; position: absolute; left: 24px; bottom: 16px; z-index: 2;
  width: 30px; height: 30px; display: grid; place-items: center; border-radius: 50%;
  background: var(--grad-sunset); color: #fff; font-size: 15px;
  opacity: 0; transform: translateY(6px); transition: opacity .2s, transform .2s;
}
.zone-card:hover::after { opacity: 1; transform: none; }
@media (max-width: 1023px) { .hero-float { display: none; } .hero-stage::after { display: none; } }
@media (prefers-reduced-motion: reduce) { .hero-float, .hero-stage::after { animation: none; } }
</style>
