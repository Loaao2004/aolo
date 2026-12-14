<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { getTodoCounts } from '@/api/notifications'
import { listAfterSales } from '@/api/after-sales'
import { getMerchantDashboard } from '@/api/dashboard'
import MIcon from '@/components/MIcon.vue'

interface NavItem { key: string; label: string; icon: string; path: string; permission?: string; badge?: 'orders' | 'afterSales' }
interface NavGroup { group: string; items: NavItem[] }

const NAV: NavGroup[] = [
  { group: '经营概览', items: [{ key: 'home', label: '工作台', icon: 'dashboard', path: '/' }] },
  {
    group: '商品',
    items: [
      { key: 'products', label: '商品管理', icon: 'package', path: '/products' },
      { key: 'reviews', label: '评价管理', icon: 'message-circle', path: '/reviews' },
    ],
  },
  {
    group: '交易',
    items: [
      { key: 'orders', label: '订单管理', icon: 'truck', path: '/orders', badge: 'orders' },
      { key: 'after-sales', label: '售后管理', icon: 'refresh-ccw', path: '/after-sales', badge: 'afterSales' },
      { key: 'commissions', label: '佣金记录', icon: 'wallet', path: '/commissions' },
    ],
  },
  {
    group: '店铺',
    items: [
      { key: 'store', label: '店铺设置', icon: 'store', path: '/store' },
      { key: 'notifications', label: '通知中心', icon: 'bell', path: '/notifications' },
    ],
  },
  {
    group: '账号',
    items: [
      { key: 'accounts', label: '子账号', icon: 'users', path: '/accounts', permission: 'merchant:sub-account:manage' },
      { key: 'penalties', label: '处罚记录', icon: 'shield', path: '/penalties' },
      { key: 'profile', label: '个人中心', icon: 'user', path: '/profile' },
    ],
  },
]

const PAGE_META: Record<string, { title: string; crumb: string }> = {
  home: { title: '工作台', crumb: '经营概览' },
  products: { title: '商品管理', crumb: '商品' },
  'product-new': { title: '发布商品', crumb: '商品' },
  'product-edit': { title: '编辑商品', crumb: '商品' },
  reviews: { title: '评价管理', crumb: '商品' },
  orders: { title: '订单管理', crumb: '交易' },
  'after-sales': { title: '售后管理', crumb: '交易' },
  commissions: { title: '佣金记录', crumb: '交易' },
  store: { title: '店铺设置', crumb: '店铺' },
  notifications: { title: '通知中心', crumb: '店铺' },
  accounts: { title: '子账号', crumb: '账号' },
  penalties: { title: '处罚记录', crumb: '账号' },
  profile: { title: '个人中心', crumb: '账号' },
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const drawer = ref(false)
const dropdown = ref('')
const search = ref('')
const todo = ref({ pendingProducts: 0, toShipOrders: 0, total: 0 })
const afterSalePending = ref(0)
const dashboard = ref<{ orderToday: number; salesToday: number; productOnSale: number } | null>(null)

const meta = computed(() => PAGE_META[(route.meta.activeMenu as string) || (route.name as string) || 'home'] || { title: '工作台', crumb: '经营概览' })
const activeKey = computed(() => (route.meta.activeMenu as string) || (route.name as string) || 'home')

const groups = computed(() => NAV.map((g) => ({ ...g, items: g.items.filter((i) => !i.permission || auth.has(i.permission)) })))
const storeName = computed(() => auth.store?.storeName || '尚未创建店铺')
const shortName = computed(() => auth.store?.storeName || '商家')
const userName = computed(() => auth.user?.merchantName || auth.user?.username || '商家')
const roleLabel = computed(() => {
  const key = auth.user?.roleKey
  if (key === 'MERCHANT_ADMIN') return '商家管理员'
  if (key === 'MERCHANT_MANAGER') return '商家经理'
  if (key === 'MERCHANT_STAFF') return '商家员工'
  return '商家'
})
const initials = computed(() => (userName.value || '商').slice(0, 1).toUpperCase())
const notifCount = computed(() => afterSalePending.value + todo.value.total)

async function loadBadges() {
  try {
    todo.value = await getTodoCounts()
    const as = await listAfterSales({ status: 'PENDING_MERCHANT', pageNum: 1, pageSize: 1 })
    afterSalePending.value = as.total || 0
    dashboard.value = await getMerchantDashboard()
  } catch { /* 静默：角标不影响主流程 */ }
}

function badge(item: NavItem) {
  if (item.badge === 'orders') return todo.value.toShipOrders
  if (item.badge === 'afterSales') return afterSalePending.value
  if (item.key === 'notifications' && notifCount.value) return notifCount.value
  return 0
}

function go(path: string) {
  drawer.value = false
  dropdown.value = ''
  router.push(path)
}

function toggle(name: string) {
  dropdown.value = dropdown.value === name ? '' : name
}

function onDocClick(e: MouseEvent) {
  const t = e.target as HTMLElement
  if (!t.closest('.user-menu')) dropdown.value = ''
}

function onKeydown(e: KeyboardEvent) {
  if (e.key === 'Escape') { dropdown.value = ''; drawer.value = false }
}

function doSearch() {
  const kw = search.value.trim()
  if (!kw) return
  router.push({ path: '/orders', query: { keyword: kw } })
}

function onResize() {
  if (window.innerWidth >= 1024) drawer.value = false
}

onMounted(async () => {
  try {
    if (!auth.user) await auth.loadProfile()
    if (!auth.store) await auth.loadStore()
  } catch { /* interceptor 已提示 */ }
  loadBadges()
  document.addEventListener('click', onDocClick)
  document.addEventListener('keydown', onKeydown)
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', onDocClick)
  document.removeEventListener('keydown', onKeydown)
  window.removeEventListener('resize', onResize)
  document.body.classList.remove('no-scroll')
})

watch(() => route.fullPath, () => { drawer.value = false; dropdown.value = ''; loadBadges() })
watch(drawer, (v) => document.body.classList.toggle('no-scroll', v))

async function onLogout() {
  await auth.logout()
  drawer.value = false
  router.replace('/login')
}
</script>

<template>
  <div class="app-shell">
    <aside class="side" :class="{ 'is-open': drawer }" aria-label="商家中心导航">
      <div class="side-brand">
        <div class="brand-mark">A</div>
        <div>
          <div class="brand-word">Aolo</div>
          <span class="brand-sub">商家中心</span>
        </div>
        <button class="side-close" type="button" aria-label="关闭导航" @click="drawer = false">
          <MIcon name="x" />
        </button>
      </div>

      <nav class="side-nav" aria-label="主导航">
        <div v-for="group in groups" :key="group.group" class="nav-group">
          <div class="nav-group-title">{{ group.group }}</div>
          <a
            v-for="item in group.items"
            :key="item.key"
            class="nav-item"
            :class="{ 'is-active': activeKey === item.key }"
            :href="item.path"
            @click.prevent="go(item.path)"
          >
            <MIcon :name="item.icon" />
            <span>{{ item.label }}</span>
            <span v-if="badge(item)" class="nav-count">{{ badge(item) }}</span>
          </a>
        </div>
      </nav>

      <div class="side-foot">
        <div class="side-tip">
          <MIcon name="shield" />
          <b>今日 {{ dashboard?.orderToday ?? 0 }} 单 · ¥{{ (dashboard?.salesToday ?? 0).toFixed(2) }}</b><br />
          在售 {{ dashboard?.productOnSale ?? 0 }} 件，待处理 {{ notifCount }} 项。
        </div>
      </div>
    </aside>

    <div class="main">
      <header class="topbar">
        <button class="menu-btn" type="button" aria-label="打开导航" @click.stop="drawer = true">
          <MIcon name="menu" />
        </button>

        <div class="topbar-left">
          <nav class="crumb" aria-label="面包屑">
            <span>商家中心</span>
            <MIcon name="chevron-right" />
            <span>{{ meta.crumb }}</span>
          </nav>
          <span class="page-name">{{ meta.title }}</span>
        </div>

        <div class="topbar-right">
          <label class="g-search">
            <MIcon name="search" />
            <input v-model="search" type="search" placeholder="搜索订单号 / 商品 / 买家" aria-label="全局搜索" @keyup.enter="doSearch" />
            <kbd>⌘K</kbd>
          </label>

          <div class="user-menu">
            <button class="icon-btn" type="button" aria-haspopup="menu" :aria-expanded="dropdown === 'notice'" aria-label="通知" @click.stop="toggle('notice')">
              <MIcon name="bell" />
              <span v-if="notifCount" class="dot" aria-hidden="true"></span>
            </button>
            <div class="dropdown" :class="{ 'is-open': dropdown === 'notice' }" role="menu" style="min-width: 300px">
              <div class="dropdown-head"><span>待处理 · {{ notifCount }} 项</span><a class="card-link" href="#" @click.prevent="go('/notifications')">查看全部</a></div>
              <a class="dropdown-item unread" href="#" @click.prevent="go('/orders')">
                <MIcon name="truck" /><b>待发货订单</b><time>{{ todo.toShipOrders }} 单</time>
              </a>
              <a class="dropdown-item unread" href="#" @click.prevent="go('/after-sales')">
                <MIcon name="refresh-ccw" /><b>待处理售后</b><time>{{ afterSalePending }} 单</time>
              </a>
              <a class="dropdown-item unread" href="#" @click.prevent="go('/products')">
                <MIcon name="package" /><b>待审核商品</b><time>{{ todo.pendingProducts }} 件</time>
              </a>
              <div class="dropdown-sep" role="separator"></div>
              <a class="dropdown-link" href="#" @click.prevent="go('/notifications')"><MIcon name="bell" />进入通知中心</a>
            </div>
          </div>

          <div class="user-menu">
            <button class="store-switch" type="button" aria-haspopup="menu" :aria-expanded="dropdown === 'store'" @click.stop="toggle('store')">
              <span class="store-dot" aria-hidden="true"></span>
              <span class="store-name">{{ storeName }}</span>
              <span class="sep" aria-hidden="true"></span>
              <MIcon name="chevron-down" cls="ic-chevron" />
            </button>
            <div class="dropdown" :class="{ 'is-open': dropdown === 'store' }" role="menu">
              <div class="dropdown-head"><span>当前店铺</span><span>{{ auth.store ? '营业中' : '未开店' }}</span></div>
              <a class="dropdown-item" href="#" @click.prevent="go('/store')">
                <MIcon name="store" />
                <span><b>{{ storeName }}</b><br /><span class="muted">{{ auth.store?.status === 'OPEN' ? '营业中' : '休息中' }}</span></span>
              </a>
              <div class="dropdown-sep" role="separator"></div>
              <a class="dropdown-link" href="#" @click.prevent="go('/store')"><MIcon name="settings" />店铺设置</a>
              <a class="dropdown-link" href="#" @click.prevent="go('/accounts')"><MIcon name="users" />子账号管理</a>
            </div>
          </div>

          <div class="user-menu">
            <button class="user-trigger" type="button" aria-haspopup="menu" :aria-expanded="dropdown === 'user'" @click.stop="toggle('user')">
              <span class="avatar" aria-hidden="true">{{ initials }}</span>
              <span class="user-meta" style="text-align: left">
                <b>{{ shortName }}</b>
                <span>{{ userName }} · {{ roleLabel }}</span>
              </span>
              <MIcon name="chevron-down" />
            </button>
            <div class="dropdown" :class="{ 'is-open': dropdown === 'user' }" role="menu">
              <div class="dropdown-head"><span>{{ auth.user?.username }}</span><span>{{ roleLabel }}</span></div>
              <a class="dropdown-link" href="#" @click.prevent="go('/profile')"><MIcon name="user" />个人中心</a>
              <a class="dropdown-link" href="#" @click.prevent="go('/accounts')"><MIcon name="users" />子账号管理</a>
              <a class="dropdown-link" href="#" @click.prevent="go('/store')"><MIcon name="store" />店铺设置</a>
              <div class="dropdown-sep" role="separator"></div>
              <a class="dropdown-link danger" href="#" @click.prevent="onLogout"><MIcon name="log-out" />退出登录</a>
            </div>
          </div>
        </div>
      </header>

      <main class="content">
        <router-view />
      </main>
    </div>

    <div class="mask" :class="{ 'is-open': drawer }" @click="drawer = false"></div>
  </div>
</template>
