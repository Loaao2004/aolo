<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import ProductCard from '@/components/ProductCard.vue'
import { getBanners, getHome, type PublicBanner } from '@/api/public'
import type { HomeData } from '@/api/types'

const router = useRouter()
const loading = ref(true)
const home = ref<HomeData>({ banners: [], categoryTree: [], latestProducts: [] })

const latest = computed(() => (home.value.latestProducts || []).slice(0, 8))
const banners = ref<PublicBanner[]>([])

function openBanner(b: PublicBanner) {
  if (!b.linkUrl) return
  if (b.linkUrl.startsWith('/')) router.push(b.linkUrl)
  else window.open(b.linkUrl, '_blank')
}

onMounted(async () => {
  try {
    const [h, bs] = await Promise.all([getHome(), getBanners('HOME_TOP').catch(() => [])])
    home.value = h
    banners.value = bs || []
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
</style>
