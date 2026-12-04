<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import ProductCard from '@/components/ProductCard.vue'
import { getHome } from '@/api/public'
import type { Category, HomeData } from '@/api/types'

const router = useRouter()
const loading = ref(true)
const home = ref<HomeData>({ banners: [], categoryTree: [], latestProducts: [] })

const topCategories = computed<Category[]>(() => (home.value.categoryTree || []).slice(0, 12))
const latest = computed(() => (home.value.latestProducts || []).slice(0, 8))

function goCategory(item: Category) {
  router.push({ path: '/products', query: { categoryId: String(item.id) } })
}

onMounted(async () => {
  try {
    home.value = await getHome()
  } finally {
    loading.value = false
  }
})
</script>

<template>
  <div class="container page">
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
        <h2 class="section-title">分类逛</h2>
      </div>
      <div class="cat-rail">
        <button v-for="item in topCategories" :key="item.id" class="cat-chip" @click="goCategory(item)">
          <span class="cat-icon">{{ item.name.slice(0, 1) }}</span>
          <span class="cat-name">{{ item.name }}</span>
        </button>
      </div>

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
.cat-rail { display: grid; grid-template-columns: repeat(12, 1fr); gap: 12px; }
.cat-chip {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
  padding: 14px 6px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 14px;
  cursor: pointer;
  transition: border-color 0.15s ease, transform 0.15s ease;
}
.cat-chip:hover { border-color: var(--accent); transform: translateY(-2px); }
.cat-icon {
  width: 40px; height: 40px; border-radius: 12px;
  display: grid; place-items: center;
  background: var(--accent-soft); color: var(--accent-dark);
  font-weight: 800; font-size: 16px;
}
.cat-name { font-size: 12px; color: var(--fg); white-space: nowrap; }
@media (max-width: 1100px) {
  .cat-rail { grid-template-columns: repeat(6, 1fr); }
  .hero { grid-template-columns: 1fr; padding: 36px; }
  .hero-art { display: none; }
}
</style>
