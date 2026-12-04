<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Search } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const cart = useCartStore()

const keyword = ref('')
const activePath = computed(() => (route.path.startsWith('/products') ? '/products' : route.path))

watch(
  () => route.query.keyword,
  (value) => {
    keyword.value = typeof value === 'string' ? value : ''
  },
  { immediate: true },
)

function search() {
  const value = keyword.value.trim()
  router.push(value ? { path: '/products', query: { keyword: value } } : { path: '/products' })
}

function onCommand(command: string) {
  if (command === 'logout') {
    auth.logout().then(() => {
      cart.count = 0
      router.push('/')
    })
    return
  }
  router.push(command)
}

onMounted(() => {
  if (auth.isLogin) {
    auth.loadProfile()
    cart.refresh()
  }
})
</script>

<template>
  <header class="site-head">
    <div class="container head-inner">
      <router-link to="/" class="brand">
        <img src="/logo.svg" alt="Aolo" />
        <span>Aolo</span>
      </router-link>

      <nav class="main-nav">
        <router-link to="/" :class="{ active: activePath === '/' }">首页</router-link>
        <router-link to="/products" :class="{ active: activePath === '/products' }">全部商品</router-link>
      </nav>

      <div class="head-search">
        <el-input v-model="keyword" placeholder="搜索商品、店铺" clearable @keyup.enter="search">
          <template #prefix><el-icon><Search /></el-icon></template>
        </el-input>
      </div>

      <div class="head-actions">
        <router-link to="/cart" class="head-link">
          购物车
          <span v-if="cart.count" class="count">{{ cart.count > 99 ? '99+' : cart.count }}</span>
        </router-link>

        <el-dropdown v-if="auth.isLogin" trigger="click" @command="onCommand">
          <div class="user-chip">
            <span class="avatar">{{ (auth.user?.nickname || auth.user?.username || 'U').slice(0, 1).toUpperCase() }}</span>
            <span>{{ auth.user?.nickname || auth.user?.username || '我的' }}</span>
          </div>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item command="/orders">我的订单</el-dropdown-item>
              <el-dropdown-item command="/addresses">收货地址</el-dropdown-item>
              <el-dropdown-item command="/profile">个人资料</el-dropdown-item>
              <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>

        <router-link v-else class="head-link" :to="{ path: '/login', query: { redirect: route.fullPath } }">登录 / 注册</router-link>
      </div>
    </div>
  </header>

  <main>
    <router-view />
  </main>

  <footer class="site-foot">
    <div class="container foot-inner">
      <div>
        <div class="foot-brand">Aolo 商城</div>
        <div>好物精选 · 平台直营 · 售后无忧</div>
      </div>
      <div class="foot-links">
        <router-link to="/products">全部商品</router-link>
        <router-link to="/orders">我的订单</router-link>
        <router-link to="/addresses">收货地址</router-link>
      </div>
      <div>© 2026 Aolo</div>
    </div>
  </footer>
</template>
