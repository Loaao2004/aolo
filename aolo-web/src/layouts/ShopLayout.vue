<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'
import { useNotificationStore } from '@/stores/notifications'
import { getCart, removeCartItem, updateCartItem } from '@/api/member'
import { useCategories } from '@/composables/useCategories'
import { formatMoney } from '@/utils/format'
import type { Cart, CartItem, Category } from '@/api/types'
import Icon from '@/components/Icon.vue'

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()
const cart = useCartStore()
const notice = useNotificationStore()
const { tree: categories, counts: catCounts, loadCategories, categoryIcon } = useCategories()

const noticeBadge = computed(() => (notice.unread > 99 ? '99+' : String(notice.unread)))

const keyword = ref('')
const menuOpen = ref(false)
const searchOpen = ref(false)
const cartOpen = ref(false)
const cartLoading = ref(false)
const cartData = ref<Cart | null>(null)
const scrolled = ref(false)
const isMobile = ref(false)

const navs = [
  { to: '/', label: '首页' },
  { to: '/products', label: '全部商品' },
  { to: '/seckill', label: '限时秒杀' },
  { to: '/orders', label: '我的订单' },
  { to: '/after-sales', label: '退款售后' },
]
const tabs = [
  { to: '/', label: '首页', icon: 'home' },
  { to: '/products', label: '全部商品', icon: 'grid' },
  { to: '/cart', label: '购物车', icon: 'bag' },
  { to: '/orders', label: '我的订单', icon: 'package' },
  { to: '/profile', label: '我的', icon: 'user' },
]

const catOpen = ref(false)
const catLocked = ref(false)
const activeTop = ref<number | null>(null)
let catOpenTimer: ReturnType<typeof setTimeout> | undefined
let catCloseTimer: ReturnType<typeof setTimeout> | undefined
const topCats = computed(() => categories.value)
const activeTopCat = computed<Category | null>(() => {
  return categories.value.find((c) => c.id === activeTop.value) || categories.value[0] || null
})
const activeGroups = computed<Category[]>(() => activeTopCat.value?.children || [])

function clearCatTimers() {
  if (catOpenTimer) { clearTimeout(catOpenTimer); catOpenTimer = undefined }
  if (catCloseTimer) { clearTimeout(catCloseTimer); catCloseTimer = undefined }
}

function ensureActiveTop() {
  if (!activeTop.value && categories.value[0]) activeTop.value = categories.value[0].id
}

function openCatNow() {
  clearCatTimers()
  ensureActiveTop()
  catOpen.value = true
}

function openCatSoon() {
  if (catCloseTimer) { clearTimeout(catCloseTimer); catCloseTimer = undefined }
  if (catLocked.value || catOpen.value) return
  if (catOpenTimer) return
  catOpenTimer = setTimeout(() => {
    catOpenTimer = undefined
    ensureActiveTop()
    catOpen.value = true
  }, 80)
}

function closeCatSoon() {
  if (catLocked.value) return
  if (catOpenTimer) { clearTimeout(catOpenTimer); catOpenTimer = undefined }
  if (catCloseTimer) clearTimeout(catCloseTimer)
  catCloseTimer = setTimeout(() => {
    catCloseTimer = undefined
    catOpen.value = false
  }, 250)
}

function toggleCat() {
  clearCatTimers()
  catLocked.value = !catLocked.value
  catOpen.value = catLocked.value
  if (catLocked.value) ensureActiveTop()
}

function closeCat() {
  clearCatTimers()
  catLocked.value = false
  catOpen.value = false
}

function goCat(cat: Category) {
  closeCat()
  router.push({ path: '/products', query: { categoryId: String(cat.id) } })
}

function goLeaf(cat: Category) {
  closeCat()
  router.push({ path: '/products', query: { categoryId: String(cat.id) } })
}

function onDocumentClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  if (!target || !target.closest('.cat-wrap')) closeCat()
}

function onEscape(event: KeyboardEvent) {
  if (event.key === 'Escape') closeCat()
}

watch(
  () => route.fullPath,
  () => closeCat(),
)

const activePath = computed(() => {
  const path = route.path
  if (path === '/') return '/'
  if (path.startsWith('/products') || path.startsWith('/stores')) return '/products'
  if (path.startsWith('/seckill')) return '/seckill'
  if (path.startsWith('/orders') || path.startsWith('/checkout') || path.startsWith('/pay')) return '/orders'
  if (path.startsWith('/after-sales')) return '/after-sales'
  if (path.startsWith('/cart')) return '/cart'
  return path
})

const memberNavPaths = ['/profile', '/addresses', '/coupons', '/favorites', '/reviews']
const tabActive = computed(() => {
  if (route.path.startsWith('/cart')) return '/cart'
  if (route.path.startsWith('/orders') || route.path.startsWith('/after-sales') || route.path.startsWith('/checkout')) return '/orders'
  if (route.path.startsWith('/profile') || memberNavPaths.includes(route.path)) return '/profile'
  if (route.path.startsWith('/products') || route.path.startsWith('/stores') || route.path.startsWith('/seckill')) return '/products'
  return '/'
})

const initial = computed(() => (auth.user?.nickname || auth.user?.username || 'U').slice(0, 1).toUpperCase())
const flatItems = computed<CartItem[]>(() => cartData.value?.stores.flatMap((store) => store.items) ?? [])
const cartTotal = computed(() => cartData.value?.checkedAmount ?? 0)
const drawerSize = computed(() => (isMobile.value ? 'min(92vw, 420px)' : '420px'))

watch(
  () => route.query.keyword,
  (value) => {
    keyword.value = typeof value === 'string' ? value : ''
  },
  { immediate: true },
)

function onScroll() {
  scrolled.value = window.scrollY > 8
}

function isActive(to: string) {
  return activePath.value === to
}

function go(path: string) {
  menuOpen.value = false
  router.push(path)
}

function search() {
  const value = keyword.value.trim()
  router.push(value ? { path: '/products', query: { keyword: value } } : { path: '/products' })
}

function submitSearch() {
  searchOpen.value = false
  search()
}

function goNotice() {
  menuOpen.value = false
  router.push('/notifications')
}

function goCategory(item: Category) {
  menuOpen.value = false
  router.push({ path: '/products', query: { categoryId: String(item.id) } })
}

function onCommand(command: string) {
  if (command === 'logout') {
    logout()
    return
  }
  router.push(command)
}

function logout() {
  menuOpen.value = false
  auth.logout().then(() => {
    notice.reset()
    cart.count = 0
    router.push('/')
  })
}

async function loadCart(silent = false) {
  if (!auth.isLogin) return
  const showLoading = !silent && !cartData.value
  if (showLoading) cartLoading.value = true
  try {
    cartData.value = await getCart()
  } catch {
    if (!silent) cartData.value = null
  } finally {
    if (showLoading) cartLoading.value = false
  }
}

async function openCart() {
  if (!auth.isLogin) {
    router.push({ path: '/login', query: { redirect: '/cart' } })
    return
  }
  cartOpen.value = true
  await loadCart()
}

async function changeQty(item: CartItem, delta: number) {
  const next = Math.max(1, Math.min(item.availableStock || 99, item.quantity + delta))
  if (next === item.quantity) return
  try {
    await updateCartItem(item.id, { quantity: next })
    await loadCart(true)
    cart.refresh()
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '更新数量失败')
  }
}

async function removeItem(item: CartItem) {
  try {
    await removeCartItem(item.id)
    await loadCart(true)
    cart.refresh()
    ElMessage.success('已移出购物车')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '删除失败')
  }
}

function toCheckout() {
  cartOpen.value = false
  router.push('/checkout')
}

function toCart() {
  cartOpen.value = false
  router.push('/cart')
}

onMounted(async () => {
  window.addEventListener('scroll', onScroll, { passive: true })
  const media = window.matchMedia('(max-width: 1023px)')
  isMobile.value = media.matches
  media.addEventListener('change', (event) => {
    isMobile.value = event.matches
  })
  if (auth.isLogin) {
    auth.loadProfile()
    cart.refresh()
    notice.startPolling()
  }
  document.addEventListener('click', onDocumentClick)
  document.addEventListener('keydown', onEscape)
  loadCategories()
})

onUnmounted(() => {
  notice.stopPolling()
  window.removeEventListener('scroll', onScroll)
  document.removeEventListener('click', onDocumentClick)
  document.removeEventListener('keydown', onEscape)
})
</script>

<template>
  <div class="shop-shell">
    <!-- 顶部公告 -->
    <div class="notice">
      <div class="container notice-inner">
        <div class="notice-values">
          <span><Icon name="badge-check" :size="14" />平台逐件审核</span>
          <span><Icon name="shield-check" :size="14" />正品保障</span>
          <span><Icon name="truck" :size="14" />48 小时发货</span>
          <span><Icon name="refresh-ccw" :size="14" />7 天无理由</span>
        </div>
        <a class="notice-link" href="javascript:void(0)">
          <Icon name="headphones" :size="14" />
          客服中心
        </a>
      </div>
    </div>

    <!-- 顶部商城导航 -->
    <header class="site-header" :class="{ 'is-scrolled': scrolled }">
      <div class="container header-inner">
        <button class="icon-btn menu-btn" aria-label="打开导航" @click="menuOpen = true">
          <Icon name="menu" :size="20" />
        </button>

        <router-link to="/" class="logo" aria-label="Aolo 商城首页">
          <span class="logo-mark">A</span>
          <span class="logo-word">Aolo<em>商城</em></span>
        </router-link>

        <div
          class="cat-menu cat-wrap"
          :class="{ open: catOpen || catLocked, locked: catLocked }"
          @mouseenter="openCatSoon"
          @mouseleave="closeCatSoon"
          @focusin="openCatNow"
          @focusout="closeCatSoon"
        >
          <button
            class="cat-trigger"
            type="button"
            aria-haspopup="true"
            :aria-expanded="catLocked"
            @click.stop="toggleCat"
            @mouseenter="activeTop = activeTop ?? categories[0]?.id ?? null"
          >
            <Icon name="grid" :size="15" />
            <span>全部分类</span>
            <Icon name="chevron-down" :size="14" class="cat-caret" />
          </button>
          <div v-if="activeTopCat" class="cat-panel">
            <div class="cat-panel-side">
              <button
                v-for="cat in topCats"
                :key="cat.id"
                class="cat-panel-item"
                :class="{ 'is-active': cat.id === activeTopCat.id }"
                type="button"
                @mouseenter="activeTop = cat.id"
                @click="goCat(cat)"
              >
                <Icon :name="categoryIcon(cat.name)" :size="17" />
                <span>{{ cat.name }}</span>
                <em>{{ catCounts[cat.id] ?? '—' }}</em>
              </button>
            </div>
            <div class="cat-panel-main">
              <div class="cat-panel-head">
                <div>
                  <span class="eyebrow">ALL CATEGORIES</span>
                  <h4>{{ activeTopCat.name }}</h4>
                </div>
                <button class="cat-viewall" type="button" @click="goCat(activeTopCat)">
                  查看全部 <Icon name="arrow-right" :size="14" />
                </button>
              </div>
              <div class="cat-panel-groups">
                <div v-for="group in activeGroups" :key="group.id" class="cat-panel-group">
                  <b><button class="cat-group-link" type="button" @click="goLeaf(group)">{{ group.name }}</button></b>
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
          </div>
        </div>

        <nav class="main-nav" aria-label="商城主导航">
          <router-link
            v-for="item in navs"
            :key="item.to"
            :to="item.to"
            class="nav-link"
            :class="{ 'is-active': isActive(item.to) }"
          >
            {{ item.label }}
          </router-link>
        </nav>

        <div class="header-search">
          <el-input
            v-model="keyword"
            placeholder="搜索商品、店铺"
            clearable
            @keyup.enter="search"
          >
            <template #prefix>
              <Icon name="search" :size="16" class="search-prefix" />
            </template>
            <template #suffix>
              <button class="search-go" aria-label="搜索" @click="search">搜索</button>
            </template>
          </el-input>
        </div>

        <div class="header-actions">
          <button class="icon-btn head-search-btn" aria-label="搜索" @click="searchOpen = true">
            <Icon name="search" :size="19" />
          </button>
          <button class="head-cart" aria-label="购物车" @click="openCart">
            <Icon name="bag" :size="20" />
            <span v-if="cart.count" class="badge">{{ cart.count > 99 ? '99+' : cart.count }}</span>
          </button>
          <button v-if="auth.isLogin" class="icon-btn head-notice" aria-label="通知中心" @click="goNotice">
            <Icon name="bell" :size="19" />
            <span v-if="notice.unread" class="notice-badge">{{ noticeBadge }}</span>
          </button>

          <el-dropdown v-if="auth.isLogin" trigger="click" @command="onCommand">
            <button class="head-user">
              <span class="avatar">
                <img v-if="auth.user?.avatar" :src="auth.user.avatar" alt="头像" />
                <template v-else>{{ initial }}</template>
              </span>
              <span class="name">{{ auth.user?.nickname || auth.user?.username }}</span>
              <Icon name="chevron-down" :size="14" class="chev" />
            </button>
            <template #dropdown>
              <el-dropdown-menu>
                <el-dropdown-item command="/profile">个人中心</el-dropdown-item>
                <el-dropdown-item command="/orders">我的订单</el-dropdown-item>
                <el-dropdown-item command="/after-sales">退款售后</el-dropdown-item>
                <el-dropdown-item command="/coupons">优惠券</el-dropdown-item>
                <el-dropdown-item command="logout" divided>退出登录</el-dropdown-item>
              </el-dropdown-menu>
            </template>
          </el-dropdown>
          <router-link v-else class="btn-login" :to="{ path: '/login', query: { redirect: route.fullPath } }">
            登录 / 注册
          </router-link>
        </div>
      </div>
    </header>

    <main class="shop-content">
      <router-view />
    </main>

    <footer class="site-footer">
      <div class="container footer-inner">
        <div class="footer-brand">
          <span class="logo-mark small">A</span>
          <div>
            <b>Aolo 商城</b>
            <span>好物精选 · 平台直营 · 售后无忧</span>
          </div>
        </div>
        <div class="footer-links">
          <a href="javascript:void(0)">关于 Aolo</a>
          <a href="javascript:void(0)">帮助中心</a>
          <a href="javascript:void(0)">配送与退货</a>
          <a href="javascript:void(0)">联系客服</a>
        </div>
        <div class="footer-copy">© 2026 Aolo · 平台审核制商城</div>
      </div>
    </footer>

    <!-- 移动端搜索抽屉 -->
    <el-drawer v-model="searchOpen" direction="ttb" size="auto" :with-header="false" class="search-drawer">
      <div class="search-drawer-inner">
        <el-input
          v-model="keyword"
          size="large"
          placeholder="搜索商品、店铺"
          clearable
          autofocus
          @keyup.enter="submitSearch"
        >
          <template #prefix>
            <Icon name="search" :size="16" class="search-prefix" />
          </template>
        </el-input>
        <button class="search-submit" type="button" @click="submitSearch">搜索</button>
      </div>
    </el-drawer>

    <!-- 移动端导航抽屉 -->
    <el-drawer v-model="menuOpen" direction="ltr" size="300px" :with-header="false" class="shell-drawer">
      <div class="drawer-head">
        <router-link to="/" class="logo" @click="menuOpen = false">
          <span class="logo-mark">A</span>
          <span class="logo-word">Aolo<em>商城</em></span>
        </router-link>
        <button class="icon-btn" aria-label="关闭" @click="menuOpen = false">
          <Icon name="x" :size="18" />
        </button>
      </div>

      <nav class="drawer-nav">
        <button
          v-for="item in navs"
          :key="item.to"
          class="drawer-link"
          :class="{ 'is-active': isActive(item.to) }"
          @click="go(item.to)"
        >
          {{ item.label }}
        </button>
      </nav>

      <button v-if="auth.isLogin" class="drawer-link drawer-link-notice" @click="goNotice">
        <span>通知中心</span>
        <span v-if="notice.unread" class="drawer-notice-badge">{{ noticeBadge }}</span>
      </button>

      <div class="drawer-cats">
        <div class="drawer-cats-head">
          <span>分类逛</span>
          <button class="link-muted" @click="go('/products')">全部</button>
        </div>
        <div class="cat-grid">
          <button v-for="item in categories" :key="item.id" class="cat-chip" @click="goCategory(item)">
            {{ item.name }}
          </button>
        </div>
      </div>

      <div class="drawer-user">
        <template v-if="auth.isLogin">
          <span class="avatar">
            <img v-if="auth.user?.avatar" :src="auth.user.avatar" alt="头像" />
            <template v-else>{{ initial }}</template>
          </span>
          <div class="drawer-user-meta">
            <b>{{ auth.user?.nickname || auth.user?.username }}</b>
            <span>买家账号</span>
          </div>
          <button class="link-muted" @click="logout">退出</button>
        </template>
        <router-link
          v-else
          class="btn-login wide"
          :to="{ path: '/login', query: { redirect: route.fullPath } }"
          @click="menuOpen = false"
        >
          登录 / 注册
        </router-link>
      </div>
    </el-drawer>

    <!-- 购物车抽屉 -->
    <el-drawer
      v-model="cartOpen"
      direction="rtl"
      :size="drawerSize"
      :with-header="false"
      class="cart-drawer"
    >
      <div class="cart-head">
        <div>
          <b>购物车</b>
          <span v-if="cartData" class="meta">共 {{ cartData.totalQuantity }} 件</span>
        </div>
        <button class="icon-btn" aria-label="关闭" @click="cartOpen = false">
          <Icon name="x" :size="18" />
        </button>
      </div>

      <div v-if="!auth.isLogin" class="cart-empty">
        <Icon name="bag" :size="40" />
        <p>登录后查看购物车</p>
        <router-link class="btn-primary" :to="{ path: '/login', query: { redirect: '/cart' } }" @click="cartOpen = false">
          去登录
        </router-link>
      </div>
      <div v-else-if="cartLoading" class="cart-loading">加载中…</div>
      <div v-else-if="!flatItems.length" class="cart-empty">
        <Icon name="bag" :size="40" />
        <p>购物车还是空的</p>
        <button class="btn-primary" @click="go('/products')">去逛逛</button>
      </div>
      <div v-else class="cart-list">
        <div v-for="item in flatItems" :key="item.id" class="cart-item">
          <router-link
            class="cart-thumb"
            :to="{ name: 'product-detail', params: { id: item.productId } }"
            @click="cartOpen = false"
          >
            <img v-if="item.mainImage" :src="item.mainImage" :alt="item.productName" />
            <span v-else class="thumb-fallback">{{ item.productName.slice(0, 2) }}</span>
          </router-link>
          <div class="cart-item-main">
            <div class="cart-item-name">{{ item.productName }}</div>
            <div class="cart-item-spec">{{ item.specText || item.skuCode }}</div>
            <div class="cart-item-bottom">
              <span class="price">{{ formatMoney(item.price) }}</span>
              <div class="qty">
                <button aria-label="减少数量" @click="changeQty(item, -1)"><Icon name="minus" :size="12" /></button>
                <span>{{ item.quantity }}</span>
                <button aria-label="增加数量" @click="changeQty(item, 1)"><Icon name="plus" :size="12" /></button>
              </div>
            </div>
          </div>
          <button class="cart-remove" aria-label="移出购物车" @click="removeItem(item)">
            <Icon name="trash" :size="15" />
          </button>
        </div>
      </div>

      <div v-if="flatItems.length" class="cart-foot">
        <div class="cart-total">
          <span>合计（已选）</span>
          <b>{{ formatMoney(cartTotal) }}</b>
        </div>
        <div class="cart-actions">
          <button class="btn-secondary" @click="toCart">查看购物车</button>
          <button class="btn-primary" @click="toCheckout">去结算</button>
        </div>
      </div>
    </el-drawer>

    <!-- 移动端底部 Tabbar -->
    <nav class="tabbar" aria-label="底部导航">
      <button
        v-for="item in tabs"
        :key="item.to"
        class="tab"
        :class="{ 'is-active': tabActive === item.to }"
        @click="go(item.to)"
      >
        <span class="tab-icon">
          <Icon :name="item.icon" :size="20" />
          <span v-if="item.to === '/cart' && cart.count" class="tab-badge">
            {{ cart.count > 99 ? '99+' : cart.count }}
          </span>
        </span>
        <span>{{ item.label }}</span>
      </button>
    </nav>
  </div>
</template>

<style scoped>
.shop-shell {
  display: flex;
  flex-direction: column;
  min-height: 100vh;
}

/* ---------- 公告 ---------- */
.notice {
  background: var(--ink);
  color: #f4efe7;
  font-size: 12.5px;
}
.notice-inner {
  height: 36px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 16px;
}
.notice-values { display: flex; align-items: center; gap: 22px; }
.notice-values span { display: inline-flex; align-items: center; gap: 6px; color: #d8d0c4; }
.notice-values :deep(.aolo-icon) { color: var(--gold); }
.notice-link { display: inline-flex; align-items: center; gap: 5px; color: #f4efe7; opacity: 0.9; }
.notice-link:hover { opacity: 1; color: var(--gold); }

/* ---------- 顶栏 ---------- */
.site-header {
  position: sticky;
  top: 0;
  z-index: 60;
  background: rgba(246, 242, 235, 0.9);
  backdrop-filter: blur(14px);
  border-bottom: 1px solid transparent;
  transition: box-shadow 0.2s var(--ease), border-color 0.2s var(--ease);
}
.site-header.is-scrolled { border-color: var(--border); box-shadow: var(--shadow-sm); }
.header-inner { height: var(--header-h); display: flex; align-items: center; gap: 20px; }
.logo { display: inline-flex; align-items: center; gap: 10px; flex: none; }
.logo-mark {
  width: 34px;
  height: 34px;
  display: grid;
  place-items: center;
  border-radius: 11px;
  background: var(--primary);
  color: #fff;
  font-weight: 900;
  font-size: 18px;
  box-shadow: 0 6px 14px rgba(227, 93, 47, 0.26);
}
.logo-mark.small { width: 30px; height: 30px; font-size: 15px; border-radius: 9px; }
.logo-word { font-size: 19px; font-weight: 800; letter-spacing: -0.02em; color: var(--ink); }
.logo-word em { font-style: normal; font-size: 12px; font-weight: 500; color: var(--sub); margin-left: 4px; letter-spacing: 0.08em; }
.main-nav { display: flex; align-items: center; gap: 2px; }

/* ---------- 全部分类大菜单 ---------- */
.cat-menu { position: relative; flex: none; }
.cat-trigger {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 40px;
  padding: 0 14px;
  border: 1px solid var(--ink);
  border-radius: 999px;
  background: var(--ink);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  cursor: pointer;
  transition: background 0.16s, border-color 0.16s;
}
.cat-trigger:hover,
.cat-menu.open .cat-trigger { background: var(--primary); border-color: var(--primary); }
.cat-caret { transition: transform 0.16s; }
.cat-menu.open .cat-caret { transform: rotate(180deg); }
.cat-panel {
  position: absolute;
  left: 0;
  top: calc(100% + 14px);
  width: min(1040px, calc(100vw - 48px));
  max-height: calc(100vh - 120px);
  min-height: 360px;
  display: grid;
  grid-template-columns: 236px minmax(0, 1fr);
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-lg);
  overflow: hidden;
  opacity: 0;
  visibility: hidden;
  transform: translateY(-6px);
  transition: opacity 0.18s, transform 0.18s, visibility 0.18s;
  z-index: 70;
}
.cat-menu.open .cat-panel { opacity: 1; visibility: visible; transform: translateY(0); }
.cat-panel::before { content: ''; position: absolute; left: 0; right: 0; top: -16px; height: 16px; }
.cat-panel-side { padding: 10px; background: var(--surface-warm); border-right: 1px solid var(--border); display: flex; flex-direction: column; gap: 2px; overflow-y: auto; }
.cat-panel-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 12px;
  border: 0;
  border-radius: 12px;
  background: transparent;
  color: var(--ink-soft);
  font-size: 13px;
  text-align: left;
  cursor: pointer;
  transition: background 0.14s, color 0.14s, box-shadow 0.14s;
}
.cat-panel-item em { margin-left: auto; font-style: normal; font-size: 11px; color: var(--muted); }
.cat-panel-item:hover,
.cat-panel-item.is-active { background: var(--surface); color: var(--primary-deep, var(--primary)); box-shadow: var(--shadow-sm); }
.cat-panel-main { padding: 24px 28px; display: flex; flex-direction: column; min-width: 0; overflow: hidden; }
.cat-panel-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; padding-bottom: 16px; border-bottom: 1px solid var(--border); margin-bottom: 18px; }
.cat-panel-head .eyebrow { letter-spacing: var(--tracking-label); color: var(--gold); }
.cat-panel-head h4 { margin-top: 4px; font-size: 20px; font-weight: 800; letter-spacing: -0.01em; }
.cat-viewall { display: inline-flex; align-items: center; gap: 4px; border: 0; background: transparent; color: var(--muted); font-size: 12.5px; cursor: pointer; white-space: nowrap; }
.cat-viewall:hover { color: var(--primary); }
.cat-panel-groups { display: grid; grid-template-columns: repeat(auto-fill, minmax(208px, 1fr)); gap: 18px 24px; align-content: start; overflow-y: auto; max-height: calc(100vh - 250px); padding-right: 4px; }
.cat-panel-group b { display: block; font-size: 13.5px; margin-bottom: 8px; }
.cat-group-link { border: 0; background: transparent; padding: 0; color: var(--ink); font-weight: 700; font-size: 13.5px; cursor: pointer; }
.cat-group-link:hover { color: var(--primary); }
.cat-links { display: flex; flex-wrap: wrap; gap: 8px 14px; }
.cat-leaf { border: 0; background: transparent; padding: 0; font-size: 12.5px; color: var(--sub); cursor: pointer; }
.cat-leaf:hover { color: var(--primary); }
.cat-leaf.is-muted { color: var(--muted); cursor: default; }
@media (max-width: 1320px) {
  .cat-panel {
    position: fixed;
    top: 108px;
    left: 50%;
    transform: translate(-50%, -6px);
    width: min(1040px, calc(100vw - 32px));
    max-height: calc(100vh - 128px);
  }
  .cat-menu.open .cat-panel { transform: translate(-50%, 0); }
}
@media (max-width: 1023px) {
  .cat-menu { display: none; }
}
.nav-link {
  position: relative;
  padding: 8px 12px;
  border-radius: 999px;
  font-size: 14px;
  color: var(--ink-soft);
  transition: color 0.16s, background 0.16s;
  white-space: nowrap;
}
.nav-link:hover { color: var(--primary); background: rgba(227, 93, 47, 0.06); }
.nav-link.is-active { color: var(--primary-deep); font-weight: 600; }
.nav-link.is-active::after {
  content: '';
  position: absolute;
  left: 12px;
  right: 12px;
  bottom: 2px;
  height: 2px;
  border-radius: 2px;
  background: var(--primary);
}
.header-search { flex: 1; max-width: 380px; margin-left: auto; }
.header-search :deep(.el-input__wrapper) {
  border-radius: 999px;
  background: rgba(255, 255, 255, 0.72);
  box-shadow: none;
  border: 1px solid var(--border);
  padding: 2px 6px 2px 14px;
  height: 40px;
}
.header-search :deep(.el-input__wrapper.is-focus) { border-color: var(--primary); background: #fff; }
.search-prefix { color: var(--muted-c); }
.search-go {
  border: 0;
  background: none;
  color: var(--sub);
  font-size: 13px;
  padding: 0 6px;
  cursor: pointer;
}
.search-go:hover { color: var(--primary); }
.header-actions { display: flex; align-items: center; gap: 10px; flex: none; }
.head-notice { position: relative; }
.notice-badge {
  position: absolute;
  top: -3px;
  right: -3px;
  min-width: 17px;
  height: 17px;
  padding: 0 4px;
  border-radius: 999px;
  background: var(--accent);
  color: #fff;
  font-size: 10px;
  font-weight: 700;
  line-height: 17px;
  text-align: center;
  box-shadow: 0 0 0 2px var(--bg);
  white-space: nowrap;
  pointer-events: none;
}
.header-actions .head-search-btn { display: none; }
@media (max-width: 1023px) {
  .header-actions .head-search-btn { display: grid; place-items: center; }
}
.search-drawer-inner { display: flex; align-items: center; gap: 10px; padding: 18px 16px; }
.search-drawer-inner :deep(.el-input) { flex: 1; }
.search-submit {
  flex: none;
  height: 40px;
  padding: 0 20px;
  border: 0;
  border-radius: 999px;
  background: var(--primary);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}
.search-submit:hover { background: var(--primary-hover); }

.icon-btn {
  display: grid;
  place-items: center;
  width: 40px;
  height: 40px;
  border-radius: 50%;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--ink-soft);
  cursor: pointer;
}
.icon-btn:hover { color: var(--primary); border-color: var(--primary); }
.head-cart {
  position: relative;
  display: grid;
  place-items: center;
  width: 42px;
  height: 42px;
  border-radius: 50%;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--ink-soft);
  cursor: pointer;
}
.head-cart:hover { color: var(--primary); border-color: var(--primary); }
.badge {
  position: absolute;
  top: -4px;
  right: -4px;
  min-width: 18px;
  height: 18px;
  padding: 0 5px;
  border-radius: 999px;
  background: var(--primary);
  color: #fff;
  font-size: 11px;
  line-height: 18px;
  text-align: center;
  font-weight: 700;
}
.head-user {
  display: inline-flex;
  align-items: center;
  gap: 8px;
  padding: 5px 12px 5px 6px;
  border-radius: 999px;
  border: 1px solid var(--border);
  background: var(--surface);
  cursor: pointer;
  font-size: 13px;
  color: var(--ink-soft);
}
.head-user:hover { border-color: var(--primary); color: var(--primary-deep); }
.head-user .avatar img, .drawer-user .avatar img { width: 100%; height: 100%; object-fit: cover; border-radius: 50%; }
.head-user .avatar {
  width: 30px;
  height: 30px;
  border-radius: 50%;
  background: var(--primary-soft);
  color: var(--primary-deep);
  display: grid;
  place-items: center;
  font-weight: 700;
  font-size: 13px;
  flex: none;
}
.head-user .name { max-width: 92px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.head-user .chev { color: var(--muted-c); }
.btn-login {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 40px;
  padding: 0 18px;
  border-radius: 999px;
  background: var(--primary);
  color: #fff;
  font-size: 13px;
  font-weight: 600;
  box-shadow: 0 6px 14px rgba(227, 93, 47, 0.2);
}
.btn-login:hover { background: var(--primary-hover); }
.btn-login.wide { width: 100%; height: 44px; }

/* ---------- 内容 / 页脚 ---------- */
.shop-content { flex: 1; min-height: 60vh; }
.site-footer { margin-top: 64px; border-top: 1px solid var(--border); background: rgba(255, 255, 255, 0.6); }
.footer-inner { display: flex; align-items: center; gap: 28px; padding: 30px 0; font-size: 12.5px; color: var(--muted-c); }
.footer-brand { display: flex; align-items: center; gap: 10px; }
.footer-brand b { display: block; color: var(--ink); font-size: 14px; }
.footer-brand span { color: var(--sub); }
.footer-links { display: flex; gap: 18px; margin-left: auto; }
.footer-links a:hover { color: var(--primary); }
.footer-copy { color: var(--muted-c); }

/* ---------- 抽屉共用 ---------- */
.drawer-head { display: flex; align-items: center; justify-content: space-between; padding: 4px 0 16px; }
.drawer-nav { display: flex; flex-direction: column; gap: 2px; border-top: 1px solid var(--border); border-bottom: 1px solid var(--border); padding: 10px 0; }
.drawer-link {
  display: block;
  width: 100%;
  padding: 11px 12px;
  border: 0;
  border-radius: 10px;
  background: none;
  text-align: left;
  font-size: 15px;
  color: var(--ink-soft);
  cursor: pointer;
}
.drawer-link:hover, .drawer-link.is-active { background: var(--primary-soft); color: var(--primary-deep); font-weight: 600; }
.drawer-link-notice { display: flex; align-items: center; justify-content: space-between; margin-top: 2px; }
.drawer-notice-badge { min-width: 20px; height: 20px; padding: 0 6px; border-radius: 999px; background: var(--accent); color: #fff; font-size: 11px; font-weight: 700; line-height: 20px; text-align: center; }
.drawer-cats { padding: 16px 0; }
.drawer-cats-head { display: flex; align-items: center; justify-content: space-between; font-size: 11px; letter-spacing: 0.14em; color: var(--muted-c); margin-bottom: 10px; }
.cat-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.cat-chip {
  padding: 9px 6px;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--sub);
  font-size: 12.5px;
  cursor: pointer;
}
.cat-chip:hover { border-color: var(--primary); color: var(--primary-deep); background: var(--primary-soft); }
.link-muted { border: 0; background: none; color: var(--muted-c); font-size: 12px; cursor: pointer; }
.link-muted:hover { color: var(--primary); }
.drawer-user { display: flex; align-items: center; gap: 10px; margin-top: auto; padding-top: 16px; border-top: 1px solid var(--border); }
.drawer-user .avatar { width: 34px; height: 34px; border-radius: 50%; background: var(--primary-soft); color: var(--primary-deep); display: grid; place-items: center; font-weight: 700; }
.drawer-user-meta { flex: 1; min-width: 0; }
.drawer-user-meta b { display: block; font-size: 14px; color: var(--ink); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.drawer-user-meta span { font-size: 12px; color: var(--muted-c); }

/* ---------- 购物车抽屉 ---------- */
.cart-head { display: flex; align-items: center; justify-content: space-between; padding-bottom: 14px; border-bottom: 1px solid var(--border); }
.cart-head b { font-size: 17px; }
.cart-head .meta { margin-left: 8px; }
.cart-loading { padding: 40px 0; text-align: center; color: var(--muted-c); font-size: 13px; }
.cart-empty { flex: 1; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 12px; color: var(--muted-c); }
.cart-empty p { margin: 0; font-size: 14px; }
.btn-primary {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 42px;
  padding: 0 20px;
  border: 0;
  border-radius: 999px;
  background: var(--primary);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  cursor: pointer;
}
.btn-primary:hover { background: var(--primary-hover); }
.btn-secondary {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 42px;
  padding: 0 18px;
  border-radius: 999px;
  border: 1px solid var(--border-strong);
  background: var(--surface);
  color: var(--ink-soft);
  font-size: 14px;
  cursor: pointer;
}
.btn-secondary:hover { border-color: var(--ink); }
.cart-list { flex: 1; overflow-y: auto; padding: 6px 0; display: flex; flex-direction: column; gap: 12px; }
.cart-item { display: flex; gap: 12px; align-items: flex-start; padding: 12px 0; border-bottom: 1px dashed var(--border); }
.cart-thumb {
  flex: none;
  width: 64px;
  height: 64px;
  border-radius: 12px;
  overflow: hidden;
  background: var(--surface-warm);
  display: grid;
  place-items: center;
}
.cart-thumb img { width: 100%; height: 100%; object-fit: cover; }
.thumb-fallback { font-size: 12px; color: var(--muted-c); }
.cart-item-main { flex: 1; min-width: 0; }
.cart-item-name { font-size: 13px; font-weight: 600; color: var(--ink); line-height: 1.4; display: -webkit-box; -webkit-line-clamp: 2; -webkit-box-orient: vertical; overflow: hidden; }
.cart-item-spec { margin-top: 3px; font-size: 11.5px; color: var(--muted-c); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.cart-item-bottom { margin-top: 8px; display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.cart-item-bottom .price { color: var(--primary); font-weight: 700; font-size: 14px; }
.qty { display: inline-flex; align-items: center; border: 1px solid var(--border); border-radius: 999px; overflow: hidden; }
.qty button { display: grid; place-items: center; width: 26px; height: 26px; border: 0; background: none; color: var(--sub); cursor: pointer; }
.qty button:hover { color: var(--primary); background: var(--primary-soft); }
.qty span { min-width: 26px; text-align: center; font-size: 12.5px; }
.cart-remove { flex: none; border: 0; background: none; color: var(--muted-c); cursor: pointer; padding: 4px; }
.cart-remove:hover { color: var(--danger); }
.cart-foot { flex: none; border-top: 1px solid var(--border); padding-top: 14px; }
.cart-total { display: flex; align-items: baseline; justify-content: space-between; margin-bottom: 12px; font-size: 13px; color: var(--sub); }
.cart-total b { font-size: 20px; color: var(--primary); }
.cart-actions { display: grid; grid-template-columns: 1fr 1.4fr; gap: 10px; }

/* ---------- Tabbar ---------- */
.tabbar { display: none; }

/* ---------- 响应式 ---------- */
@media (max-width: 1100px) {
  .header-search { max-width: 260px; }
  .head-user .name { display: none; }
}
@media (max-width: 1023px) {
  .header-search { display: none; }
  .nav-link { padding: 8px 9px; font-size: 13.5px; }
}
@media (max-width: 1023px) {
  .menu-btn { display: grid; place-items: center; }
  .main-nav { display: none; }
  .header-inner { height: 60px; gap: 12px; }
  .site-footer { margin-bottom: 64px; }
  .footer-inner { flex-wrap: wrap; gap: 14px; padding: 24px 0; }
  .footer-links { margin-left: 0; flex-wrap: wrap; }
  .footer-copy { width: 100%; }
  .tabbar {
    display: grid;
    grid-template-columns: repeat(5, 1fr);
    box-sizing: border-box;
    height: 56px;
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 55;
    background: rgba(255, 255, 255, 0.96);
    backdrop-filter: blur(12px);
    border-top: 1px solid var(--border);
    padding-bottom: env(safe-area-inset-bottom);
  }
  .tab {
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 2px;
    height: 55px;
    border: 0;
    background: none;
    color: var(--muted-c);
    font-size: 11px;
    cursor: pointer;
  }
  .tab.is-active { color: var(--primary); }
  .tab-icon { position: relative; display: inline-flex; }
  .tab-badge {
    position: absolute;
    top: -6px;
    right: -10px;
    min-width: 16px;
    height: 16px;
    padding: 0 4px;
    border-radius: 999px;
    background: var(--primary);
    color: #fff;
    font-size: 10px;
    line-height: 16px;
    text-align: center;
    font-weight: 700;
  }
}
@media (max-width: 680px) {
  .notice { font-size: 11.5px; }
  .notice-inner { height: 32px; }
  .notice-values { gap: 12px; }
  .notice-values span:nth-child(n + 3) { display: none; }
  .notice-link { display: none; }
  .logo-word { font-size: 17px; }
  .logo-word em { display: none; }
  .head-cart, .icon-btn { width: 36px; height: 36px; }
  .header-actions { gap: 6px; }
  .head-user { padding: 2px 4px 2px 2px; gap: 2px; }
  .head-user .chev { display: none; }
}

/* 桌面端隐藏移动按钮（与商家/平台端一致：≤1023 走移动导航 + Tabbar） */
@media (min-width: 1024px) {
  .menu-btn { display: none; }
}

/* ===================== V4 视觉焕新层（design/buyer-v4） ===================== */
.notice { background: var(--grad-ink); color: #efe8dd; }
.notice-values span { color: #d8d0c4; }
.notice-link { color: #efe8dd; }
.notice-link:hover { color: var(--coral); }

.site-header {
  background: rgba(255, 253, 250, .82);
  backdrop-filter: blur(16px) saturate(1.4);
  border-bottom: 1px solid var(--border);
}
.site-header.is-scrolled { box-shadow: var(--shadow-sm); }
.logo-mark { background: var(--grad-sunset); border-radius: 12px; box-shadow: var(--glow); }
.logo-word { font-family: var(--font-display); font-weight: 900; font-size: 22px; }
.main-nav .nav-link:hover { background: var(--surface-warm); color: var(--primary-deep); }
.nav-link.is-active::after { height: 2.5px; background: var(--grad-sunset); }

.cat-trigger { background: var(--grad-ink); border-color: var(--ink); }
.cat-trigger:hover, .cat-menu.open .cat-trigger { background: var(--grad-sunset); border-color: transparent; }

.icon-btn { border-radius: 12px; }
.icon-btn:hover { background: var(--surface-warm); border-color: var(--border); color: var(--primary-deep); }
.head-cart { border-radius: 12px; }
.head-cart:hover { background: var(--surface-warm); border-color: var(--border); color: var(--primary-deep); }
.badge, .notice-badge, .tab-badge, .drawer-notice-badge { background: var(--grad-sunset); box-shadow: 0 2px 6px rgba(227, 93, 47, .4); }
.notice-badge { box-shadow: 0 0 0 2px var(--bg), 0 2px 6px rgba(227, 93, 47, .4); }
.head-user .avatar { background: var(--grad-sunset); color: #fff; box-shadow: var(--glow); }
.drawer-user .avatar { background: var(--grad-sunset); color: #fff; }
.btn-login { background: var(--grad-sunset); box-shadow: var(--glow); }
.btn-login:hover { background: linear-gradient(135deg, #ffab77, #e9683c 52%, #d1552b); }
.search-submit { background: var(--grad-sunset); }

.site-footer { margin-top: 64px; border-top: 0; background: var(--grad-ink); color: #c9c0b3; }
.footer-brand b { color: #fff; }
.footer-brand span { color: rgba(201, 192, 179, .8); }
.footer-brand .logo-mark { background: var(--grad-sunset); }
.footer-links a { color: rgba(201, 192, 179, .82); }
.footer-links a:hover { color: var(--coral); }
.footer-copy { color: rgba(201, 192, 179, .55); }

.cart-head b { font-family: var(--font-display); }
.cart-total b { font-family: var(--font-display); color: var(--primary-deep); }
.cart-item-bottom .price { font-family: var(--font-display); color: var(--primary-deep); }
.btn-primary { background: var(--grad-sunset); box-shadow: var(--glow); }
.btn-primary:hover { background: linear-gradient(135deg, #ffab77, #e9683c 52%, #d1552b); }

@media (max-width: 1023px) {
  .tabbar { background: rgba(255, 253, 250, .92); backdrop-filter: blur(16px); }
  .tab.is-active { color: var(--primary-deep); }
}
</style>
