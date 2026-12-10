<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
import ProductCard from '@/components/ProductCard.vue'
import { getBanners, getHome, getProducts, type PublicBanner } from '@/api/public'
import type { Category, HomeData, ProductCard as ProductCardType } from '@/api/types'
import { listSeckillActivities, type SeckillActivity } from '@/api/seckill'
import { formatMoney } from '@/utils/format'

const router = useRouter()

const loading = ref(true)
const home = ref<HomeData>({ banners: [], categoryTree: [], latestProducts: [] })
const banners = ref<PublicBanner[]>([])
const seckill = ref<SeckillActivity | null>(null)
const seckillLeft = ref('')
const products = ref<ProductCardType[]>([])
const prodLoading = ref(false)
const activeCat = ref<number | undefined>(undefined)
const bannerIndex = ref(0)

let timer = 0

const categoryList = computed<Category[]>(() => (home.value.categoryTree || []).slice(0, 12))
const featured = computed(() => home.value.latestProducts?.[0] || products.value[0] || null)
const floatProduct = computed(() => home.value.latestProducts?.[1] || home.value.latestProducts?.[0] || null)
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

const categoryIcons: Record<string, string> = {
  数码: 'smartphone',
  家用电器: 'laptop',
  服饰: 'shirt',
  美妆个护: 'sparkles',
  食品生鲜: 'apple',
  家居生活: 'sofa',
  运动户外: 'dumbbell',
  母婴玩具: 'baby',
  图书文具: 'book-open',
  汽车用品: 'car',
  宠物用品: 'paw-print',
  珠宝配饰: 'gem',
}
const catIcon = (name: string) => categoryIcons[name] || 'grid'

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
          <div v-if="floatProduct" class="hero-float" @click="router.push(`/products/${floatProduct.id}`)">
            <img :src="floatProduct.mainImage || '/logo.svg'" :alt="floatProduct.name" />
            <b>{{ floatProduct.name }}</b>
            <div class="price">{{ formatMoney(floatProduct.minPrice) }}</div>
          </div>
          <div class="hero-rating"><Icon name="star" :size="14" />精选店铺直发 · 售后无忧</div>
        </div>
      </div>
    </section>

    <!-- 价值条 -->
    <div class="container">
      <section class="value-strip" aria-label="平台保障">
        <div class="value-item">
          <span class="value-icon"><Icon name="badge-check" :size="20" /></span>
          <div><b>平台逐件审核</b><span>商品上架前人工审核</span></div>
        </div>
        <div class="value-item">
          <span class="value-icon"><Icon name="shield-check" :size="20" /></span>
          <div><b>正品保障</b><span>假一赔十，品牌直供</span></div>
        </div>
        <div class="value-item">
          <span class="value-icon"><Icon name="zap" :size="20" /></span>
          <div><b>极速退款</b><span>售后审核后原路退回</span></div>
        </div>
        <div class="value-item">
          <span class="value-icon"><Icon name="truck" :size="20" /></span>
          <div><b>多店直发</b><span>满 99 包邮，48 小时发货</span></div>
        </div>
      </section>
    </div>

    <!-- 分类 -->
    <section class="container section">
      <div class="section-head">
        <div>
          <span class="eyebrow">SHOP BY CATEGORY</span>
          <h2 class="section-title">按分类逛</h2>
          <p class="section-sub">从 12 个大类出发，找到你的下一件好物。</p>
        </div>
        <router-link class="section-link" to="/products">全部商品 <Icon name="arrow-right" :size="15" /></router-link>
      </div>
      <div class="category-rail">
        <button
          v-for="cat in categoryList"
          :key="cat.id"
          type="button"
          class="cat-item"
          @click="router.push({ path: '/products', query: { categoryId: cat.id } })"
        >
          <span class="cat-icon"><Icon :name="catIcon(cat.name)" :size="21" /></span>
          {{ cat.name }}
        </button>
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
              <button class="btn btn-primary btn-sm" type="button" @click.prevent="router.push('/seckill')">立即抢购</button>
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
.eyebrow { display: inline-block; font-size: 11.5px; font-weight: 700; letter-spacing: .18em; text-transform: uppercase; color: var(--gold); }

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
.hero-inner { position: relative; display: grid; grid-template-columns: 1.05fr .95fr; gap: 40px; align-items: center; padding: 58px 0 46px; }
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
  border-radius: 32px; background: var(--surface); border: 1px solid var(--border);
  box-shadow: var(--shadow-lg); overflow: hidden; transform: rotate(-2deg);
}
.hero-main-card :deep(.el-carousel), .hero-main-card :deep(.el-carousel__container) { height: 100% !important; }
.hero-banner, .hero-product { width: 100%; height: 100%; object-fit: cover; display: block; cursor: pointer; }
.hero-product { object-fit: contain; padding: 40px; }
.hero-main-card::after { content: ""; position: absolute; inset: auto 0 0 0; height: 30%; background: linear-gradient(180deg, transparent, rgba(251, 247, 241, .9)); pointer-events: none; }
.hero-float {
  position: absolute; left: 0; bottom: 42px; width: 210px; padding: 14px;
  background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius);
  box-shadow: var(--shadow-md); transform: rotate(2deg); cursor: pointer;
}
.hero-float img { width: 100%; height: 110px; object-fit: contain; }
.hero-float b { display: block; font-size: 13px; margin-top: 6px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.hero-float .price { font-size: 15px; font-weight: 700; color: var(--price); margin-top: 2px; }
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

/* ---------- 分类 ---------- */
.category-rail { display: grid; grid-template-columns: repeat(12, minmax(0, 1fr)); gap: 4px; padding: 18px 12px; background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-lg); box-shadow: var(--shadow-sm); }
.cat-item { display: flex; flex-direction: column; align-items: center; gap: 8px; padding: 10px 4px; border-radius: var(--radius); font-size: 12.5px; color: var(--fg); background: transparent; border: 0; cursor: pointer; transition: background .16s, color .16s, transform .16s; }
.cat-item:hover { background: var(--surface-warm); color: var(--accent-dark); transform: translateY(-2px); }
.cat-icon { width: 46px; height: 46px; display: grid; place-items: center; border-radius: 50%; background: var(--surface-warm); color: var(--fg); transition: background .16s, color .16s; }
.cat-item:hover .cat-icon { background: var(--accent-soft); color: var(--accent); }

/* ---------- 秒杀 ---------- */
.seckill-block { margin-top: 56px; padding: 28px 28px 30px; background: linear-gradient(135deg, #fdf3ec 0%, #fbf7f1 55%, #f7efe2 100%); border: 1px solid #f0dfd2; border-radius: 28px; position: relative; overflow: hidden; }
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
.store-card { display: block; background: var(--surface); border: 1px solid var(--border); border-radius: 20px; overflow: hidden; text-decoration: none; color: inherit; transition: transform .18s, box-shadow .18s; }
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
.editorial { margin-top: 64px; display: grid; grid-template-columns: 1.1fr .9fr; background: var(--ink); color: #f6f2eb; border-radius: 32px; overflow: hidden; }
.editorial-copy { padding: 56px 52px; display: flex; flex-direction: column; justify-content: center; align-items: flex-start; }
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
  .value-strip { grid-template-columns: repeat(2, 1fr); }
  .value-item:nth-child(3) { border-left: 0; }
  .category-rail { grid-template-columns: repeat(6, minmax(0, 1fr)); }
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
  .category-rail { grid-template-columns: repeat(4, minmax(0, 1fr)); padding: 14px 8px; }
  .cat-item { font-size: 11.5px; }
  .cat-icon { width: 40px; height: 40px; }
  .seckill-block { padding: 18px 16px 20px; border-radius: 22px; }
  .seckill-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 12px; }
  .seckill-media { height: 110px; }
  .seckill-media img { padding: 10px; }
  .seckill-price { flex-wrap: wrap; row-gap: 0; }
  .seckill-price b { font-size: 17px; }
  .seckill-price s { width: 100%; }
  .seckill-title h2 { font-size: 20px; }
  .seckill-sub { display: none; }
  .store-grid { grid-template-columns: 1fr; }
  .editorial { border-radius: 24px; margin-top: 40px; }
  .editorial-copy { padding: 32px 24px; }
}
</style>
