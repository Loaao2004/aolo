<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowRight, ChatDotSquare, Goods, HomeFilled, Location, Menu, RefreshLeft, Search, ShoppingCart, Star, Ticket, Tickets, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { getCategoryTree } from '@/api/public'
import type { Category } from '@/api/types'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const cart = useCartStore()

const keyword = ref('')
const categories = ref<Category[]>([])
const drawer = ref(false)
const activePath = computed(() => {
  if (route.path.startsWith('/products')) return '/products'
  if (route.path.startsWith('/stores')) return '/products'
  if (route.path.startsWith('/after-sales')) return '/after-sales'
  return route.path
})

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

function goCategory(item: Category) {
  drawer.value = false
  router.push({ path: '/products', query: { categoryId: String(item.id) } })
}

function logout() {
  auth.logout().then(() => {
    cart.count = 0
    router.push('/')
  })
}

function onCommand(command: string) {
  if (command === 'logout') {
    logout()
    return
  }
  router.push(command)
}

function go(path: string) {
  drawer.value = false
  router.push(path)
}

onMounted(async () => {
  if (auth.isLogin) {
    auth.loadProfile()
    cart.refresh()
  }
  try {
    categories.value = (await getCategoryTree()).slice(0, 12)
  } catch {
    categories.value = []
  }
})
</script>

<template>
  <div class="shop-shell">
    <aside class="shop-side">
      <router-link to="/" class="side-brand">
        <img src="/logo.svg" alt="Aolo" />
        <span>Aolo<em>商城</em></span>
      </router-link>

      <nav class="side-nav">
        <router-link to="/" class="side-item" :class="{ active: activePath === '/' }">
          <el-icon><HomeFilled /></el-icon><span>首页</span>
        </router-link>
        <router-link to="/products" class="side-item" :class="{ active: activePath === '/products' }">
          <el-icon><Goods /></el-icon><span>全部商品</span>
        </router-link>
        <router-link to="/cart" class="side-item" :class="{ active: activePath === '/cart' }">
          <el-icon><ShoppingCart /></el-icon><span>购物车</span>
          <span v-if="cart.count" class="side-count">{{ cart.count > 99 ? '99+' : cart.count }}</span>
        </router-link>
        <router-link to="/orders" class="side-item" :class="{ active: activePath === '/orders' }">
          <el-icon><Tickets /></el-icon><span>我的订单</span>
        </router-link>
        <router-link to="/coupons" class="side-item" :class="{ active: activePath === '/coupons' }">
          <el-icon><Ticket /></el-icon><span>优惠券</span>
        </router-link>
        <router-link to="/after-sales" class="side-item" :class="{ active: activePath === '/after-sales' }">
          <el-icon><RefreshLeft /></el-icon><span>退款/售后</span>
        </router-link>
        <router-link to="/reviews" class="side-item" :class="{ active: activePath === '/reviews' }">
          <el-icon><ChatDotSquare /></el-icon><span>我的评价</span>
        </router-link>
        <router-link to="/favorites" class="side-item" :class="{ active: activePath === '/favorites' }">
          <el-icon><Star /></el-icon><span>我的收藏</span>
        </router-link>
        <router-link to="/addresses" class="side-item" :class="{ active: activePath === '/addresses' }">
          <el-icon><Location /></el-icon><span>收货地址</span>
        </router-link>
        <router-link to="/profile" class="side-item" :class="{ active: activePath === '/profile' }">
          <el-icon><User /></el-icon><span>个人中心</span>
        </router-link>
      </nav>

      <div class="side-cats">
        <div class="side-cats-head">
          <span>分类逛</span>
          <router-link to="/products" class="side-cats-all">全部 <el-icon><ArrowRight /></el-icon></router-link>
        </div>
        <button v-for="item in categories" :key="item.id" class="side-cat" @click="goCategory(item)">
          <span class="side-dot"></span>
          <span>{{ item.name }}</span>
        </button>
      </div>

      <div class="side-user">
        <template v-if="auth.isLogin">
          <span class="avatar">{{ (auth.user?.nickname || auth.user?.username || 'U').slice(0, 1).toUpperCase() }}</span>
          <div class="side-user-meta">
            <div class="side-user-name">{{ auth.user?.nickname || auth.user?.username }}</div>
            <div class="side-user-sub">买家账号</div>
          </div>
          <el-dropdown trigger="click" @command="onCommand">
            <button class="side-more" aria-label="账号菜单">···</button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="/profile">个人资料</el-dropdown-item>
                <el-dropdown-item command="/orders">我的订单</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
        </template>
        <router-link v-else class="side-login" :to="{ path: '/login', query: { redirect: route.fullPath } }">登录 / 注册</router-link>
      </div>
    </aside>

    <div class="shop-main">
      <header class="shop-top">
        <button class="menu-btn" aria-label="打开菜单" @click="drawer = true">
          <el-icon><Menu /></el-icon>
        </button>
        <div class="shop-search">
          <el-input v-model="keyword" placeholder="搜索商品、店铺" clearable @keyup.enter="search">
            <template #prefix><el-icon><Search /></el-icon></template>
          </el-input>
        </div>
        <router-link to="/cart" class="top-cart" aria-label="购物车">
          <el-icon><ShoppingCart /></el-icon>
          <span v-if="cart.count" class="count">{{ cart.count > 99 ? '99+' : cart.count }}</span>
        </router-link>
      </header>

      <main class="shop-content">
        <router-view />
      </main>

      <footer class="shop-foot">
        <div class="foot-inner">
          <div class="foot-brand">Aolo 商城</div>
          <div class="foot-note">好物精选 · 平台直营 · 售后无忧</div>
          <div class="foot-copy">© 2026 Aolo</div>
        </div>
      </footer>
    </div>

    <el-drawer v-model="drawer" direction="ltr" size="260px" :with-header="false" class="side-drawer">
      <div class="drawer-inner">
        <router-link to="/" class="side-brand" @click="drawer = false">
          <img src="/logo.svg" alt="Aolo" />
          <span>Aolo<em>商城</em></span>
        </router-link>
        <nav class="side-nav">
          <button class="side-item" :class="{ active: activePath === '/' }" @click="go('/')"><el-icon><HomeFilled /></el-icon><span>首页</span></button>
          <button class="side-item" :class="{ active: activePath === '/products' }" @click="go('/products')"><el-icon><Goods /></el-icon><span>全部商品</span></button>
          <button class="side-item" :class="{ active: activePath === '/cart' }" @click="go('/cart')"><el-icon><ShoppingCart /></el-icon><span>购物车</span></button>
          <button class="side-item" :class="{ active: activePath === '/orders' }" @click="go('/orders')"><el-icon><Tickets /></el-icon><span>我的订单</span></button>
          <button class="side-item" :class="{ active: activePath === '/coupons' }" @click="go('/coupons')"><el-icon><Ticket /></el-icon><span>优惠券</span></button>
          <button class="side-item" :class="{ active: activePath === '/after-sales' }" @click="go('/after-sales')"><el-icon><RefreshLeft /></el-icon><span>退款/售后</span></button>
          <button class="side-item" :class="{ active: activePath === '/reviews' }" @click="go('/reviews')"><el-icon><ChatDotSquare /></el-icon><span>我的评价</span></button>
          <button class="side-item" :class="{ active: activePath === '/favorites' }" @click="go('/favorites')"><el-icon><Star /></el-icon><span>我的收藏</span></button>
          <button class="side-item" :class="{ active: activePath === '/addresses' }" @click="go('/addresses')"><el-icon><Location /></el-icon><span>收货地址</span></button>
          <button class="side-item" :class="{ active: activePath === '/profile' }" @click="go('/profile')"><el-icon><User /></el-icon><span>个人中心</span></button>
        </nav>
        <div class="side-cats">
          <div class="side-cats-head"><span>分类逛</span></div>
          <button v-for="item in categories" :key="item.id" class="side-cat" @click="goCategory(item)">
            <span class="side-dot"></span><span>{{ item.name }}</span>
          </button>
        </div>
        <div class="side-user">
          <template v-if="auth.isLogin">
            <span class="avatar">{{ (auth.user?.nickname || auth.user?.username || 'U').slice(0, 1).toUpperCase() }}</span>
            <div class="side-user-meta">
              <div class="side-user-name">{{ auth.user?.nickname || auth.user?.username }}</div>
              <div class="side-user-sub">买家账号</div>
            </div>
            <button class="side-more" @click="logout">退出</button>
          </template>
          <router-link v-else class="side-login" :to="{ path: '/login', query: { redirect: route.fullPath } }" @click="drawer = false">登录 / 注册</router-link>
        </div>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.shop-shell {
  display: flex;
  min-height: 100vh;
  background: var(--bg);
}

/* ---------- 左侧栏 ---------- */
.shop-side {
  width: 236px;
  flex: none;
  position: sticky;
  top: 0;
  height: 100vh;
  display: flex;
  flex-direction: column;
  gap: 18px;
  padding: 20px 14px 16px;
  overflow-y: auto;
  background: var(--surface);
  border-right: 1px solid var(--border);
}
.side-brand {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 2px 10px 10px;
  font-weight: 800;
  font-size: 19px;
  letter-spacing: -0.02em;
}
.side-brand img { width: 28px; height: 28px; border-radius: 8px; }
.side-brand em { font-style: normal; font-size: 11px; font-weight: 600; color: var(--meta); margin-left: 3px; letter-spacing: 0.08em; }
.side-nav { display: flex; flex-direction: column; gap: 2px; }
.side-item {
  display: flex;
  align-items: center;
  gap: 10px;
  width: 100%;
  padding: 9px 12px;
  border: 0;
  border-radius: 10px;
  background: none;
  color: var(--muted);
  font-size: 13.5px;
  font-weight: 500;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}
.side-item .el-icon { font-size: 16px; }
.side-item:hover { background: var(--surface-2); color: var(--fg); }
.side-item.active { background: var(--accent-soft); color: var(--accent-dark); font-weight: 700; }
.side-count {
  margin-left: auto;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--accent);
  color: #fff;
  font-size: 11px;
  line-height: 18px;
  text-align: center;
  font-weight: 700;
}
.side-cats { display: flex; flex-direction: column; gap: 1px; }
.side-cats-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 12px 6px;
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.14em;
  color: var(--meta);
}
.side-cats-all { display: inline-flex; align-items: center; gap: 2px; color: var(--meta); font-size: 11px; letter-spacing: 0; }
.side-cats-all:hover { color: var(--accent); }
.side-cat {
  display: flex;
  align-items: center;
  gap: 9px;
  width: 100%;
  padding: 7px 12px;
  border: 0;
  border-radius: 8px;
  background: none;
  color: var(--muted);
  font-size: 13px;
  font-family: inherit;
  text-align: left;
  cursor: pointer;
}
.side-cat:hover { background: var(--surface-2); color: var(--fg); }
.side-dot { width: 6px; height: 6px; border-radius: 2px; background: var(--accent); opacity: 0.45; }
.side-user {
  margin-top: auto;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 10px 4px;
  border-top: 1px solid var(--border);
}
.side-user .avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 13px;
  flex: none;
}
.side-user-meta { min-width: 0; flex: 1; }
.side-user-name { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.side-user-sub { font-size: 11px; color: var(--meta); }
.side-more {
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--muted);
  border-radius: 999px;
  width: 28px;
  height: 28px;
  cursor: pointer;
  font-size: 14px;
  line-height: 1;
}
.side-more:hover { color: var(--accent); border-color: var(--accent); }
.side-login {
  display: block;
  width: 100%;
  padding: 9px 12px;
  border-radius: 9px;
  background: var(--accent);
  color: #fff;
  text-align: center;
  font-size: 13px;
  font-weight: 700;
}

/* ---------- 右侧主区 ---------- */
.shop-main { flex: 1; min-width: 0; display: flex; flex-direction: column; }
.shop-top {
  position: sticky;
  top: 0;
  z-index: 30;
  display: flex;
  align-items: center;
  gap: 14px;
  height: 64px;
  padding: 0 28px;
  background: rgba(255, 255, 255, 0.9);
  backdrop-filter: blur(10px);
  border-bottom: 1px solid var(--border);
}
.shop-search { flex: 1; max-width: 560px; }
.shop-search :deep(.el-input__wrapper) {
  border-radius: 999px;
  background: var(--surface-2);
  box-shadow: none;
  border: 1px solid var(--border);
  padding: 2px 16px;
}
.shop-search :deep(.el-input__wrapper.is-focus) { border-color: var(--accent); }
.top-cart {
  position: relative;
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--muted);
  font-size: 18px;
}
.top-cart:hover { color: var(--accent); border-color: var(--accent); }
.top-cart .count {
  position: absolute;
  top: -5px;
  right: -5px;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--accent);
  color: #fff;
  font-size: 11px;
  line-height: 18px;
  text-align: center;
  font-weight: 700;
}
.menu-btn {
  display: none;
  border: 1px solid var(--border);
  background: var(--surface);
  width: 38px;
  height: 38px;
  border-radius: 10px;
  color: var(--muted);
  cursor: pointer;
}
.shop-content { flex: 1; }
.shop-foot { margin-top: 56px; border-top: 1px solid var(--border); background: var(--surface); }
.foot-inner {
  display: flex;
  align-items: center;
  gap: 18px;
  padding: 26px 28px;
  font-size: 12px;
  color: var(--meta);
}
.foot-brand { font-weight: 700; color: var(--fg); font-size: 13px; }
.foot-note { color: var(--muted); }
.foot-copy { margin-left: auto; }

/* ---------- 抽屉 ---------- */
.drawer-inner { display: flex; flex-direction: column; gap: 16px; padding: 4px; }

@media (max-width: 960px) {
  .shop-side { display: none; }
  .menu-btn { display: grid; place-items: center; }
  .shop-top { padding: 0 16px; }
  .foot-inner { flex-wrap: wrap; padding: 22px 16px; }
  .foot-copy { margin-left: 0; }
}
</style>
