<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import ProductCard from '@/components/ProductCard.vue'
import { getBanners, getHome, type PublicBanner } from '@/api/public'
import type { HomeData } from '@/api/types'
import { listSeckillActivities, type SeckillActivity } from '@/api/seckill'

const router = useRouter()
const loading = ref(true)
const home = ref<HomeData>({ banners: [], categoryTree: [], latestProducts: [] })

const latest = computed(() => (home.value.latestProducts || []).slice(0, 8))
const banners = ref<PublicBanner[]>([])
const seckill = ref<SeckillActivity | null>(null)
const seckillLeft = ref('')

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
  seckillLeft.value = `${String(h).padStart(2, '0')}:${String(m).padStart(2, '0')}:${String(sec).padStart(2, '0')}`
}

onMounted(async () => {
  try {
    const [h, bs, acts] = await Promise.all([
      getHome(),
      getBanners('HOME_TOP').catch(() => []),
      listSeckillActivities().catch(() => []),
    ])
    home.value = h
    banners.value = bs || []
    seckill.value = (acts || []).find((a) => a.phase === 'ONGOING') || null
    if (seckill.value) {
      tickSeckill()
      window.setInterval(tickSeckill, 1000)
    }
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="container page">
    <section v-if="banners.length" class="banner-strip">
      <el-carousel height="300px" :interval="4500" arrow="hover" indicator-position="outside">
        <el-carousel-item v-for="b in banners" :key="b.id">
          <div class="slide" @click="openBanner(b)">
            <img :src="b.imageUrl" :alt="b.title" />
            <div class="slide-title">{{ b.title }}</div>
          </div>
        </el-carousel-item>
      </el-carousel>
    </section>

    <section class="hero">
      <div class="hero-copy">
        <div class="eyebrow">AOLO SELECT</div>
        <h1>把好物，<br />带回家。</h1>
        <p>数码、家居、美妆、食品，精选好店直发，平台审核每一件商品。</p>
        <div class="hero-actions">
          <el-button type="primary" size="large" @click="router.push('/products')">开始逛逛</el-button>
          <el-button size="large" @click="router.push('/orders')">我的订单</el-button>
        </div>
      </div>
      <div class="hero-art" aria-hidden="true">
        <div class="tile t1"></div>
        <div class="tile t2"></div>
        <div class="tile t3"></div>
        <div class="hero-badge">今日上新</div>
      </div>
    </section>

    <section v-if="seckill" class="seckill-strip">
      <div class="strip-head">
        <div class="strip-title"><span class="bolt">⚡</span> 限时秒杀 <em class="strip-sub">{{ seckill.name }}</em></div>
        <div class="strip-side">
          <span class="strip-left">距结束 {{ seckillLeft }}</span>
          <router-link to="/seckill" class="strip-more">全部秒杀 →</router-link>
        </div>
      </div>
      <div class="strip-items">
        <div v-for="item in seckill.items.slice(0, 4)" :key="item.id" class="strip-item" @click="router.push(`/products/${item.productId}`)">
          <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
          <div class="strip-name">{{ item.productName }}</div>
          <div class="strip-price"><b>¥{{ item.seckillPrice }}</b><s>¥{{ item.originalPrice }}</s></div>
          <el-button type="primary" size="small" @click.stop="router.push('/seckill')">立即抢</el-button>
        </div>
      </div>
    </section>

    <section v-loading="loading">
      <div class="section-head">
        <h2 class="section-title">最新上架</h2>
        <router-link to="/products" class="section-more">查看全部 →</router-link>
      </div>

      <div v-if="latest.length" class="product-grid">
        <ProductCard v-for="item in latest" :key="item.id" :product="item" />
      </div>
      <div v-else-if="!loading" class="empty-box">
        <div class="big">⌁</div>
        <div>还没有上架商品，店主正在补货</div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.hero {
  display: grid;
  grid-template-columns: 1.1fr 0.9fr;
  gap: 24px;
  align-items: center;
  background: linear-gradient(120deg, #fff4ee 0%, #ffe7db 48%, #f7e9df 100%);
  border: 1px solid #f3ddd2;
  border-radius: 22px;
  padding: 52px 56px;
  overflow: hidden;
}
.eyebrow {
  font-size: 12px;
  font-weight: 800;
  letter-spacing: 0.18em;
  color: var(--accent);
  margin-bottom: 14px;
}
.hero h1 {
  font-size: 54px;
  line-height: 1.08;
  letter-spacing: -0.03em;
  margin: 0 0 16px;
}
.hero p { max-width: 420px; color: #6b5a52; font-size: 15px; line-height: 1.7; margin: 0 0 26px; }
.hero-actions { display: flex; gap: 12px; }
.hero-art { position: relative; height: 260px; }
.tile {
  position: absolute;
  border-radius: 20px;
  box-shadow: 0 20px 40px -24px rgba(160, 70, 35, 0.5);
}
.t1 { width: 150px; height: 190px; background: #e8552f; right: 96px; top: 24px; transform: rotate(-8deg); }
.t2 { width: 130px; height: 160px; background: #262b31; right: 8px; top: 52px; transform: rotate(7deg); }
.t3 { width: 108px; height: 130px; background: #f0b429; left: 8px; bottom: 6px; transform: rotate(-14deg); }
.hero-badge {
  position: absolute;
  left: 42%;
  bottom: 6px;
  background: #fff;
  border: 1px solid #f3ddd2;
  border-radius: 999px;
  padding: 8px 16px;
  font-size: 13px;
  font-weight: 700;
  color: var(--accent);
  box-shadow: var(--shadow-sm);
}
@media (max-width: 1100px) {
  .hero { grid-template-columns: 1fr; padding: 36px; }
  .hero-art { display: none; }
}

.banner-strip { margin-bottom: 18px; }
.slide { position: relative; width: 100%; height: 100%; overflow: hidden; border-radius: 18px; cursor: pointer; background: #1b1512; }
.slide img { width: 100%; height: 100%; object-fit: cover; display: block; }
.slide-title { position: absolute; left: 26px; bottom: 22px; color: #fff; font-size: 20px; font-weight: 600; letter-spacing: .02em; text-shadow: 0 2px 12px rgba(0,0,0,.35); }
.seckill-strip { background: linear-gradient(115deg, #fff4ee, #ffe9df); border: 1px solid #ffd9c8; border-radius: 18px; padding: 18px 22px; margin: 18px 0 26px; }
.strip-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.strip-title { font-size: 18px; font-weight: 800; color: #b23a16; display: flex; align-items: center; gap: 6px; }
.strip-sub { font-size: 12px; font-weight: 500; color: #b23a16; opacity: .75; font-style: normal; }
.strip-side { display: flex; align-items: center; gap: 14px; }
.strip-left { font-size: 12px; color: #b23a16; background: rgba(255,255,255,.7); border-radius: 999px; padding: 4px 10px; font-family: ui-monospace, Menlo, monospace; }
.strip-more { font-size: 12.5px; color: #d93f21; text-decoration: none; }
.strip-items { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; }
.strip-item { background: #fff; border-radius: 12px; padding: 12px; display: flex; flex-direction: column; gap: 6px; cursor: pointer; border: 1px solid #ffe2d6; }
.strip-item img { width: 100%; height: 96px; object-fit: cover; border-radius: 8px; background: #faf7f2; }
.strip-name { font-size: 13px; color: #14171a; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.strip-price { display: flex; align-items: baseline; gap: 6px; }
.strip-price b { color: #d93f21; font-size: 17px; }
.strip-price s { color: #9a9a9a; font-size: 12px; }

/* ---------- 移动端 ---------- */
@media (max-width: 720px) {
  .hero { padding: 28px 22px; border-radius: 18px; gap: 0; }
  .hero h1 { font-size: 34px; }
  .hero p { font-size: 14px; margin-bottom: 20px; }
  .hero-actions { flex-wrap: wrap; }
  .banner-strip :deep(.el-carousel__container) { height: 200px !important; }
  .slide-title { left: 16px; bottom: 14px; font-size: 17px; }
  .strip-head { flex-wrap: wrap; gap: 8px; }
  .strip-title { font-size: 16px; }
  .strip-items { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .strip-item { padding: 10px; min-width: 0; overflow: hidden; }
  .strip-name { min-width: 0; }
  .strip-item img { height: 84px; }
}
</style>
