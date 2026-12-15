<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import { getTodoCounts, noticeIcon, noticeRoute, type NoticeItem } from '@/api/notifications'
import { useNotificationStore } from '@/stores/notifications'
import { listAfterSales } from '@/api/after-sales'
import { getMerchantDashboard } from '@/api/dashboard'
import MIcon from '@/components/MIcon.vue'

interface NavItem { key: string; label: string; icon: string; path: string; permission?: string; badge?: 'orders' | 'afterSales' | 'pendingProducts' }
interface NavGroup { group: string; items: NavItem[] }

const NAV: NavGroup[] = [
  { group: '经营概览', items: [{ key: 'home', label: '工作台', icon: 'dashboard', path: '/' }] },
  {
    group: '商品',
    items: [
      { key: 'products', label: '商品管理', icon: 'package', path: '/products', badge: 'pendingProducts' },
      { key: 'reviews', label: '评价管理', icon: 'message-circle', path: '/reviews' },
    ],
  },
  {
    group: '交易',
    items: [
      { key: 'orders', label: '订单管理', icon: 'truck', path: '/orders', badge: 'orders' },
      { key: 'after-sales', label: '售后管理', icon: 'refresh-ccw', path: '/after-sales', badge: 'afterSales' },
    ],
  },
  {
    group: '资金',
    items: [
      { key: 'finance', label: '资金总览', icon: 'wallet', path: '/finance' },
      { key: 'finance-settlements', label: '结算单', icon: 'bag', path: '/finance/settlements' },
      { key: 'finance-withdrawals', label: '提现管理', icon: 'credit-card', path: '/finance/withdrawals' },
      { key: 'finance-commissions', label: '佣金明细', icon: 'tag', path: '/finance/commissions' },
      { key: 'finance-logs', label: '资金流水', icon: 'trending-up', path: '/finance/logs' },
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
  commissions: { title: '佣金明细', crumb: '资金' },
  finance: { title: '资金总览', crumb: '资金' },
  'finance-settlements': { title: '结算单', crumb: '资金' },
  'finance-withdrawals': { title: '提现管理', crumb: '资金' },
  'finance-commissions': { title: '佣金明细', crumb: '资金' },
  'finance-logs': { title: '资金流水', crumb: '资金' },
  store: { title: '店铺设置', crumb: '店铺' },
  notifications: { title: '通知中心', crumb: '店铺' },
  accounts: { title: '子账号', crumb: '账号' },
  penalties: { title: '处罚记录', crumb: '账号' },
  profile: { title: '个人中心', crumb: '账号' },
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const notice = useNotificationStore()

const drawer = ref(false)
const dropdown = ref('')
const search = ref('')
const todo = ref({ pendingProducts: 0, toShipOrders: 0, total: 0 })
const afterSalePending = ref(0)
const dashboard = ref<{ orderToday: number; salesToday: number; productOnSale: number } | null>(null)

const meta = computed(() => PAGE_META[(route.meta.activeMenu as string) || (route.name as string) || 'home'] || { title: '工作台', crumb: '经营概览' })
const activeKey = computed(() => (route.meta.activeMenu as string) || (route.name as string) || 'home')


/* ---------- T-1215-06 移动端底部 Tabbar（≤1023 显示，≥1024 隐藏） ---------- */
interface TabItem { key: string; label: string; icon: string; path: string; badge?: 'orders' | 'pendingProducts' | 'afterSales' }
const TABBAR: TabItem[] = [
  { key: 'home', label: '工作台', icon: 'dashboard', path: '/' },
  { key: 'orders', label: '订单', icon: 'truck', path: '/orders', badge: 'orders' },
  { key: 'products', label: '商品', icon: 'package', path: '/products', badge: 'pendingProducts' },
  { key: 'after-sales', label: '售后', icon: 'refresh-ccw', path: '/after-sales', badge: 'afterSales' },
  { key: 'more', label: '更多', icon: 'menu', path: '' },
]
/** 子页面归属父 Tab（route.name / activeMenu → Tab）；未列出的走路径前缀与「更多」兜底 */
const TAB_PARENT: Record<string, string> = {
  home: 'home',
  orders: 'orders', 'order-detail': 'orders', 'orders-detail': 'orders',
  products: 'products', 'product-new': 'products', 'product-edit': 'products',
  'after-sales': 'after-sales', 'after-sales-detail': 'after-sales',
}
const tabActive = computed(() => {
  const k = activeKey.value
  if (TAB_PARENT[k]) return TAB_PARENT[k]
  const p = route.path
  if (p.startsWith('/orders')) return 'orders'
  if (p.startsWith('/products')) return 'products'
  if (p.startsWith('/after-sales')) return 'after-sales'
  return 'more'
})
function cap(n: number) {
  return n > 99 ? '99+' : String(n)
}
function tabBadge(item: TabItem) {
  if (item.badge === 'orders') return todo.value.toShipOrders || 0
  if (item.badge === 'pendingProducts') return todo.value.pendingProducts || 0
  if (item.badge === 'afterSales') return afterSalePending.value || 0
  return 0
}
function onTab(item: TabItem) {
  if (item.key === 'more') {
    dropdown.value = ''
    drawer.value = true
    return
  }
  go(item.path)
  window.scrollTo(0, 0)
}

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
  if (item.badge === 'pendingProducts') return todo.value.pendingProducts
  if (item.badge === 'afterSales') return afterSalePending.value
  if (item.key === 'notifications') return notice.unread
  return 0
}

function go(path: string) {
  drawer.value = false
  dropdown.value = ''
  router.push(path)
}

function toggle(name: string) {
  dropdown.value = dropdown.value === name ? '' : name
  if (dropdown.value === 'notice') notice.loadRecent()
}

async function onReadAll() {
  try {
    await notice.readAll()
  } catch { /* 拦截器已提示 */ }
}

async function openNotice(n: NoticeItem) {
  try {
    if (!n.readFlag) await notice.readOne(n.id)
  } catch { /* 已读失败不阻断跳转 */ }
  go(noticeRoute(n))
}

function shortNoticeTime(v?: string) {
  if (!v) return ''
  return v.replace('T', ' ').slice(5, 16)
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
  notice.startPolling()
  document.addEventListener('click', onDocClick)
  document.addEventListener('keydown', onKeydown)
  window.addEventListener('resize', onResize)
})

onBeforeUnmount(() => {
  document.removeEventListener('click', onDocClick)
  document.removeEventListener('keydown', onKeydown)
  window.removeEventListener('resize', onResize)
  notice.stopPolling()
  document.body.classList.remove('no-scroll')
})

watch(() => route.fullPath, () => { drawer.value = false; dropdown.value = ''; loadBadges() })
watch(drawer, (v) => document.body.classList.toggle('no-scroll', v))

async function onLogout() {
  notice.reset()
  await auth.logout()
  drawer.value = false
  router.replace('/login')
}
</script>

<template>
  <div class="app-shell">
    <aside id="merchant-drawer" class="side" :class="{ 'is-open': drawer }" aria-label="商家中心导航">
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
            <span v-if="badge(item)" class="nav-count">{{ cap(badge(item)) }}</span>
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
            <button class="icon-btn" type="button" aria-haspopup="menu" :aria-expanded="dropdown === 'notice'" :aria-label="`通知，${notice.unread} 条未读`" @click.stop="toggle('notice')">
              <MIcon name="bell" />
              <span v-if="notice.unread" class="dot notif-badge" aria-hidden="true">{{ notice.unread > 99 ? '99+' : notice.unread }}</span>
            </button>
            <div class="dropdown notice-dropdown" :class="{ 'is-open': dropdown === 'notice' }" role="menu">
              <div class="dropdown-head">
                <span>通知 · {{ notice.unread }} 条未读</span>
                <a v-if="notice.unread" class="card-link" href="#" @click.prevent="onReadAll">全部已读</a>
                <span v-else>已全部读完</span>
              </div>
              <div v-if="notice.recent.length" class="notice-mini">
                <a
                  v-for="n in notice.recent"
                  :key="n.id"
                  class="dropdown-item"
                  :class="{ unread: !n.readFlag }"
                  href="#"
                  @click.prevent="openNotice(n)"
                >
                  <MIcon :name="noticeIcon(n.type)" />
                  <span class="notice-mini-main">
                    <b>{{ n.title }}</b>
                    <span class="muted">{{ n.content }}</span>
                  </span>
                  <time>{{ shortNoticeTime(n.createTime) }}</time>
                </a>
              </div>
              <div v-else class="notice-empty">{{ notice.recentLoading ? '加载中…' : '暂无通知' }}</div>
              <div class="dropdown-sep" role="separator"></div>
              <a class="dropdown-link" href="#" @click.prevent="go('/notifications')"><MIcon name="bell" />查看全部通知</a>
              <a v-if="notifCount" class="dropdown-link" href="#" @click.prevent="go('/orders')"><MIcon name="truck" />待处理事项 {{ notifCount }} 项 · 去履约</a>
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

    <!-- 移动端底部 Tabbar（≤1023 显示；「更多」打开侧栏抽屉，复用全部分组与角标） -->
    <nav class="tabbar" role="navigation" aria-label="底部导航">
      <template v-for="item in TABBAR" :key="item.key">
        <button
          v-if="item.key === 'more'"
          type="button"
          class="tab"
          data-tab="more"
          :class="{ 'is-active': tabActive === 'more' }"
          :aria-current="tabActive === 'more' ? 'page' : undefined"
          :aria-expanded="drawer"
          aria-controls="merchant-drawer"
          @click="onTab(item)"
        >
          <span class="tab-icon">
            <MIcon :name="item.icon" />
            <span v-if="tabBadge(item)" class="tab-badge" aria-hidden="true">{{ cap(tabBadge(item)) }}</span>
          </span>
          <span class="tab-label">{{ item.label }}</span>
        </button>
        <a
          v-else
          class="tab"
          :data-tab="item.key"
          :class="{ 'is-active': tabActive === item.key }"
          :aria-current="tabActive === item.key ? 'page' : undefined"
          :href="item.path"
          @click.prevent="onTab(item)"
        >
          <span class="tab-icon">
            <MIcon :name="item.icon" />
            <span v-if="tabBadge(item)" class="tab-badge" :aria-label="`待办 ${tabBadge(item)} 项`">{{ cap(tabBadge(item)) }}</span>
          </span>
          <span class="tab-label">{{ item.label }}</span>
        </a>
      </template>
    </nav>
  </div>
</template>

<style scoped>
.dot.notif-badge {
  top: 2px; right: 0;
  width: auto; min-width: 16px; height: 16px;
  padding: 0 4px;
  border-radius: 999px;
  border: 1.5px solid var(--surface);
  display: inline-flex; align-items: center; justify-content: center;
  color: #fff; font-size: 9.5px; font-weight: 700; line-height: 1;
  font-variant-numeric: tabular-nums;
}
.notice-dropdown { min-width: 360px; max-width: min(420px, calc(100vw - 24px)); }
.notice-mini { max-height: 324px; overflow-y: auto; }
.notice-mini-main { min-width: 0; display: block; flex: 1; }
.notice-mini-main b { display: block; font-weight: 500; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.notice-mini-main .muted { display: block; margin-top: 2px; font-size: 11px; line-height: 1.5; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.notice-mini .dropdown-item { align-items: flex-start; }
.notice-empty { padding: 22px 12px; text-align: center; color: var(--muted); font-size: 12px; }
@media (max-width: 680px) {
  .notice-dropdown { position: fixed; top: 68px; left: 12px; right: 12px; width: auto; min-width: 0; max-width: none; }
}


/* ---------- T-1215-06 移动端底部 Tabbar（对齐买家端：5 列 / 56px / 毛玻璃 / 安全区） ---------- */
.tabbar { display: none; }
@media (max-width: 1023px) {
  .content { padding-bottom: calc(56px + env(safe-area-inset-bottom)); }
  .tabbar {
    display: grid;
    grid-template-columns: repeat(5, minmax(0, 1fr));
    box-sizing: border-box;
    height: 56px;
    position: fixed;
    left: 0;
    right: 0;
    bottom: 0;
    z-index: 45; /* < mask(55) < aside(60) < topbar 下拉(70) < EP 弹层(2000+) */
    background: rgba(255, 255, 255, 0.96);
    -webkit-backdrop-filter: blur(12px);
    backdrop-filter: blur(12px);
    border-top: 1px solid var(--border);
    padding-bottom: env(safe-area-inset-bottom);
    -webkit-tap-highlight-color: transparent;
  }
  .tabbar .tab {
    position: relative;
    display: flex;
    flex-direction: column;
    align-items: center;
    justify-content: center;
    gap: 2px;
    height: 55px;
    padding: 0;
    border: 0;
    background: none;
    color: var(--muted);
    font-family: inherit;
    font-size: 11px;
    font-weight: 400;
    line-height: 1.2;
    text-decoration: none;
    cursor: pointer;
    user-select: none;
  }
  .tabbar .tab :deep(.ic) { width: 20px; height: 20px; }
  .tabbar .tab.is-active { color: var(--primary); font-weight: 600; }
  .tabbar .tab:active { background: rgba(227, 93, 47, .05); }
  .tabbar .tab:focus-visible { outline: 2px solid var(--primary); outline-offset: -4px; border-radius: 10px; }
  .tabbar .tab-icon { position: relative; display: inline-flex; }
  .tabbar .tab-badge {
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
    font-variant-numeric: tabular-nums;
    pointer-events: none;
  }
}
</style>
