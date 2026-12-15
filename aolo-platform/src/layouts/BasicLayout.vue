<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { useAuthStore } from '@/stores/auth'
import { useOverviewStore } from '@/stores/overview'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const overview = useOverviewStore()

/** 侧栏 4 分组：治理 / 交易 / 运营 / 权限（与 design/platform-v33/DESIGN.md §4 一致） */
const GROUPS: { key: string; label: string; paths: string[] }[] = [
  { key: 'governance', label: '治理', paths: ['/dashboard', '/merchants', '/merchant-accounts', '/product-audits', '/penalties', '/audit-history'] },
  { key: 'trade', label: '交易', paths: ['/orders', '/after-sales', '/commissions'] },
  { key: 'ops', label: '运营', paths: ['/categories', '/coupons', '/banners', '/seckill'] },
  { key: 'rbac', label: '权限', paths: ['/roles', '/platform-accounts', '/audit-logs'] },
]

const FALLBACK_LABELS: Record<string, string> = {
  '/dashboard': '数据看板',
  '/merchants': '商家审核',
  '/merchant-accounts': '商家账号',
  '/product-audits': '商品审核',
  '/penalties': '违规处罚',
  '/audit-history': '审核历史',
  '/orders': '订单监管',
  '/after-sales': '售后监管',
  '/commissions': '佣金管理',
  '/categories': '分类管理',
  '/coupons': '优惠券',
  '/banners': '首页 Banner',
  '/seckill': '限时秒杀',
  '/roles': '角色权限',
  '/platform-accounts': '平台账号',
  '/audit-logs': '审计日志',
}

const ICONS: Record<string, string> = {
  '/dashboard': 'dashboard',
  '/merchants': 'building',
  '/merchant-accounts': 'store',
  '/product-audits': 'clipboard',
  '/penalties': 'ban',
  '/audit-history': 'file-text',
  '/orders': 'truck',
  '/after-sales': 'scale',
  '/commissions': 'wallet',
  '/categories': 'git-branch',
  '/coupons': 'ticket',
  '/banners': 'image',
  '/seckill': 'flame',
  '/roles': 'key',
  '/platform-accounts': 'users',
  '/audit-logs': 'shield',
}

/** 角标口径：全部取 overview store，与看板待办中心同源 */
const BADGES: Record<string, () => number> = {
  '/merchants': () => overview.merchantPending,
  '/product-audits': () => overview.productPending,
  '/after-sales': () => overview.afterSalePending,
  '/penalties': () => overview.penaltyPending,
}

const navGroups = computed(() =>
  GROUPS.map((group) => ({
    key: group.key,
    label: group.label,
    items: group.paths
      .filter((path) => {
        const menu = auth.menus.find((item) => item.path === path)
        return menu ? menu.status !== 'DISABLED' : !auth.menus.length
      })
      .map((path) => ({
        path,
        label: auth.menus.find((item) => item.path === path)?.name || FALLBACK_LABELS[path] || path,
        icon: ICONS[path] ?? 'dashboard',
        count: BADGES[path]?.() ?? 0,
      })),
  })).filter((group) => group.items.length),
)

const activePath = computed(() => route.meta.activeMenu ?? route.path)

const groupLabel = computed(
  () => GROUPS.find((group) => group.paths.includes(activePath.value))?.label ?? '治理',
)
const pageTitle = computed(() => (route.meta.title as string | undefined) ?? '数据看板')
const isProd = computed(() => !import.meta.env.DEV)

/** 构建戳：镜像里注入；本地 dev 显示 dev。用于肉眼判断当前页面是哪次构建，避免"看起来没更新"的争议 */
const buildStamp = computed(() => {
  const version = import.meta.env.VITE_APP_VERSION || 'v3.3'
  const time = import.meta.env.VITE_BUILD_TIME || (import.meta.env.DEV ? 'dev' : '')
  return [version, time].filter(Boolean).join(' · ')
})
const buildInfo = computed(() => `${buildStamp.value} · commit ${import.meta.env.VITE_GIT_SHA || '未注入'}`)

/* ---------- 侧栏抽屉（≤1023px） ---------- */
const sideOpen = ref(false)

function closeSide() {
  sideOpen.value = false
}

watch(
  () => route.fullPath,
  () => {
    closeSide()
    dropdown.value = null
  },
)

watch(sideOpen, (open) => {
  document.body.classList.toggle('no-scroll', open)
})

/* ---------- 顶栏下拉 ---------- */
const dropdown = ref<'notice' | 'user' | null>(null)

function toggleDropdown(name: 'notice' | 'user') {
  dropdown.value = dropdown.value === name ? null : name
}

function onDocumentClick(event: MouseEvent) {
  const target = event.target as HTMLElement | null
  if (!target?.closest('.user-menu')) dropdown.value = null
}

/* ---------- 全局搜索（订单号） ---------- */
const searchInput = ref<HTMLInputElement | null>(null)
const keyword = ref('')

function submitSearch() {
  const value = keyword.value.trim()
  if (!value) return
  dropdown.value = null
  router.push({ path: '/orders', query: { orderNo: value } })
}

function onShortcut(event: KeyboardEvent) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === 'k') {
    event.preventDefault()
    searchInput.value?.focus()
  }
  if (event.key === 'Escape') dropdown.value = null
}

onMounted(async () => {
  document.addEventListener('click', onDocumentClick)
  document.addEventListener('keydown', onShortcut)
  if (!auth.ready) {
    try {
      await auth.ensureAccess()
    } catch {
      /* 拦截器已处理登录态 */
    }
  }
  try {
    await overview.load()
  } catch {
    /* 角标失败不阻塞页面 */
  }
})

onBeforeUnmount(() => {
  document.removeEventListener('click', onDocumentClick)
  document.removeEventListener('keydown', onShortcut)
  document.body.classList.remove('no-scroll')
})

async function onLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录，确定退出吗？', '退出登录', {
      confirmButtonText: '退出',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  await auth.logout()
  overview.reset()
  router.replace('/login')
}
</script>

<template>
  <div class="app-shell" :data-build="buildInfo">
    <aside class="side" :class="{ 'is-open': sideOpen }" aria-label="平台治理导航">
      <div class="side-brand">
        <div class="brand-mark">A</div>
        <div>
          <div class="brand-word">Aolo</div>
          <span class="brand-sub">平台治理中枢</span>
        </div>
      </div>

      <nav class="side-nav">
        <div v-for="group in navGroups" :key="group.key" class="nav-group">
          <div class="nav-group-title">{{ group.label }}</div>
          <router-link
            v-for="item in group.items"
            :key="item.path"
            :to="item.path"
            class="nav-item"
            :class="{ 'is-active': activePath === item.path }"
            :aria-current="activePath === item.path ? 'page' : undefined"
          >
            <AppIcon :name="item.icon" :size="18" />
            <span>{{ item.label }}</span>
            <span v-if="item.count" class="nav-count">{{ item.count }}</span>
          </router-link>
        </div>
      </nav>

      <div class="side-foot">
        <div class="side-tip">
          <AppIcon name="shield" :size="12" />
          <b>治理队列 {{ overview.todoTotal }} 项</b><br />
          商家 {{ overview.merchantPending }} · 商品 {{ overview.productPending }} · 售后
          {{ overview.afterSalePending }} · 违规 {{ overview.penaltyPending }}
        </div>
        <div class="side-meta" :title="buildInfo"><i />{{ isProd ? 'PROD' : 'DEV' }} · {{ buildStamp }}</div>
      </div>
    </aside>

    <div class="mask" :class="{ 'is-open': sideOpen }" @click="closeSide" />

    <div class="main">
      <header class="topbar">
        <button class="menu-btn" type="button" aria-label="打开导航" @click="sideOpen = true">
          <AppIcon name="menu" :size="18" />
        </button>

        <div class="topbar-left">
          <nav class="crumb" aria-label="面包屑">
            <span>平台管理</span>
            <AppIcon name="chevron-right" :size="12" />
            <b>{{ groupLabel }}</b>
          </nav>
          <span class="page-name">{{ pageTitle }}</span>
        </div>

        <div class="topbar-right">
          <span class="env-badge"><i />{{ isProd ? 'PROD' : 'DEV' }}</span>

          <label class="g-search">
            <AppIcon name="search" :size="15" />
            <input
              ref="searchInput"
              v-model="keyword"
              type="search"
              placeholder="订单号搜索"
              aria-label="按订单号搜索"
              @keyup.enter="submitSearch"
            />
            <kbd>Ctrl K</kbd>
          </label>

          <div class="user-menu">
            <button
              class="icon-btn"
              type="button"
              :aria-expanded="dropdown === 'notice'"
              aria-haspopup="menu"
              :aria-label="`治理待办 ${overview.todoTotal} 项`"
              @click.stop="toggleDropdown('notice')"
            >
              <AppIcon name="bell" :size="17" />
              <span v-if="overview.todoTotal" class="dot" aria-hidden="true" />
            </button>
            <div class="dropdown" :class="{ 'is-open': dropdown === 'notice' }" role="menu">
              <div class="dropdown-head">
                <span>治理待办 · {{ overview.todoTotal }} 项</span>
                <router-link class="card-link" to="/merchants">进入队列</router-link>
              </div>
              <router-link
                v-for="todo in [
                  { path: '/merchants', label: '商家入驻待审', count: overview.merchantPending, icon: 'building' },
                  { path: '/product-audits', label: '商品待审核', count: overview.productPending, icon: 'clipboard' },
                  { path: '/after-sales', label: '售后待处理', count: overview.afterSalePending, icon: 'scale' },
                  { path: '/penalties', label: '违规待处理', count: overview.penaltyPending, icon: 'ban' },
                ]"
                :key="todo.path"
                class="dropdown-item"
                :class="{ unread: todo.count > 0 }"
                :to="todo.path"
              >
                <AppIcon :name="todo.icon" :size="14" />
                <b>{{ todo.label }}</b>
                <time class="num">{{ todo.count }}</time>
              </router-link>
            </div>
          </div>

          <div class="user-menu">
            <button
              class="user-trigger"
              type="button"
              :aria-expanded="dropdown === 'user'"
              aria-haspopup="menu"
              @click.stop="toggleDropdown('user')"
            >
              <span class="avatar" aria-hidden="true">{{ (auth.user?.username ?? 'A').slice(0, 1).toUpperCase() }}</span>
              <span>
                <b>{{ auth.user?.username ?? '未登录' }}</b>
                <span>{{ auth.user?.roleName ?? auth.user?.roleKey ?? '—' }}</span>
              </span>
              <AppIcon name="chevron-down" :size="13" />
            </button>
            <div class="dropdown" :class="{ 'is-open': dropdown === 'user' }" role="menu">
              <div class="dropdown-head">
                <span>{{ auth.user?.roleName ?? '平台账号' }}</span>
                <span class="mono">{{ auth.user?.id ?? '—' }}</span>
              </div>
              <router-link class="dropdown-link" to="/profile">
                <AppIcon name="user" :size="14" />个人中心
              </router-link>
              <div class="dropdown-sep" role="separator" />
              <button class="dropdown-link danger" type="button" @click="onLogout">
                <AppIcon name="log-out" :size="14" />退出登录
              </button>
            </div>
          </div>
        </div>
      </header>

      <main class="content-host">
        <router-view />
      </main>
    </div>
  </div>
</template>

<style scoped>
.app-shell {
  display: flex;
  min-height: 100vh;
}

/* ---------- 墨色侧栏 ---------- */
.side {
  position: fixed;
  top: 0;
  bottom: 0;
  left: 0;
  z-index: 60;
  width: var(--side-w);
  display: flex;
  flex-direction: column;
  background: var(--side-bg);
  border-right: 1px solid #17150f;
}

.side-brand {
  height: var(--top-h);
  flex: none;
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 0 16px;
  border-bottom: 1px solid var(--side-line);
}

.brand-mark {
  width: 30px;
  height: 30px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 8px;
  background: var(--primary);
  color: #fff;
  font-family: var(--font-display);
  font-size: 16px;
  font-weight: 700;
  box-shadow: 0 3px 10px rgba(227, 93, 47, 0.32);
}

.brand-word {
  font-family: var(--font-display);
  font-size: 19px;
  font-weight: 700;
  letter-spacing: 0.01em;
  line-height: 1.05;
  color: #fff;
}

.brand-sub {
  display: block;
  margin-top: 3px;
  font-size: 9.5px;
  letter-spacing: 0.2em;
  color: var(--side-muted);
  text-transform: uppercase;
}

.side-nav {
  flex: 1;
  min-height: 0;
  overflow-y: auto;
  padding: 12px 12px 10px;
  scrollbar-width: thin;
  scrollbar-color: rgba(255, 255, 255, 0.16) transparent;
}

.nav-group {
  margin-bottom: 14px;
}

.nav-group:last-child {
  margin-bottom: 0;
}

.nav-group-title {
  padding: 2px 10px 7px;
  font-size: 10.5px;
  font-weight: 600;
  letter-spacing: 0.16em;
  color: var(--side-muted);
}

.nav-item {
  position: relative;
  display: flex;
  align-items: center;
  gap: 10px;
  height: 38px;
  padding: 0 10px;
  margin-bottom: 2px;
  border: 1px solid transparent;
  border-radius: 8px;
  color: var(--side-fg-soft);
  font-size: 12.5px;
  transition: background 0.14s var(--ease), color 0.14s var(--ease), border-color 0.14s var(--ease);
}

.nav-item :deep(.ic) {
  color: rgba(239, 232, 221, 0.48);
  transition: color 0.14s;
}

.nav-item:hover {
  background: var(--side-hover);
  color: #fff;
}

.nav-item:hover :deep(.ic) {
  color: var(--primary);
}

.nav-item.is-active {
  background: var(--side-active);
  border-color: var(--side-active-line);
  color: #fff;
  font-weight: 600;
}

.nav-item.is-active :deep(.ic) {
  color: var(--primary);
}

.nav-item.is-active::before {
  content: '';
  position: absolute;
  left: -13px;
  top: 9px;
  bottom: 9px;
  width: 3px;
  border-radius: 0 3px 3px 0;
  background: var(--primary);
}

.nav-count {
  margin-left: auto;
  min-width: 19px;
  height: 17px;
  padding: 0 5px;
  display: grid;
  place-items: center;
  border-radius: 5px;
  background: rgba(227, 93, 47, 0.92);
  color: #fff;
  font-size: 10.5px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}

.nav-item:not(.is-active) .nav-count {
  background: rgba(255, 255, 255, 0.11);
  color: var(--side-fg-soft);
}

.side-foot {
  flex: none;
  padding: 12px;
  border-top: 1px solid var(--side-line);
}

.side-tip {
  padding: 10px 11px;
  border: 1px dashed rgba(255, 255, 255, 0.14);
  border-radius: 9px;
  background: rgba(255, 255, 255, 0.035);
  font-size: 11px;
  line-height: 1.65;
  color: rgba(239, 232, 221, 0.6);
}

.side-tip b {
  color: #fff;
  font-weight: 600;
}

.side-tip :deep(.ic) {
  display: inline-block;
  color: var(--primary);
  vertical-align: -2px;
}

.side-meta {
  display: block;
  margin-top: 8px;
  font-size: 10px;
  letter-spacing: 0.08em;
  color: rgba(239, 232, 221, 0.3);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.side-meta i {
  display: inline-block;
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--success);
  margin-right: 6px;
  vertical-align: 1px;
}

/* ---------- 主区 ---------- */
.main {
  flex: 1;
  min-width: 0;
  margin-left: var(--side-w);
  display: flex;
  flex-direction: column;
}

.content-host {
  flex: 1;
  min-width: 0;
}

/* ---------- 顶栏 ---------- */
.topbar {
  position: sticky;
  top: 0;
  z-index: 50;
  height: var(--top-h);
  flex: none;
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 20px;
  background: rgba(246, 242, 235, 0.94);
  backdrop-filter: blur(12px);
  border-bottom: 1px solid var(--border);
}

.menu-btn {
  display: none;
  width: 34px;
  height: 34px;
  place-items: center;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: var(--surface);
  color: var(--ink-soft);
}

.topbar-left {
  display: flex;
  align-items: center;
  gap: 9px;
  min-width: 0;
}

.crumb {
  display: flex;
  align-items: center;
  gap: 4px;
  font-size: 11.5px;
  color: var(--muted);
  white-space: nowrap;
}

.crumb b {
  font-weight: 500;
  color: var(--sub);
}

.page-name {
  font-family: var(--font-display);
  font-size: 15px;
  font-weight: 700;
  white-space: nowrap;
  letter-spacing: 0.01em;
}

.page-name::before {
  content: '';
  display: inline-block;
  width: 1px;
  height: 13px;
  margin-right: 10px;
  vertical-align: -2px;
  background: var(--border-strong);
}

.topbar-right {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 6px;
}

.env-badge {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  height: 22px;
  padding: 0 8px;
  margin-right: 2px;
  border: 1px solid var(--border);
  border-radius: 5px;
  background: var(--surface-warm);
  color: var(--sub);
  font-size: 10px;
  font-weight: 600;
  letter-spacing: 0.1em;
}

.env-badge i {
  width: 5px;
  height: 5px;
  border-radius: 50%;
  background: var(--success);
}

.g-search {
  display: flex;
  align-items: center;
  gap: 7px;
  width: 264px;
  height: 34px;
  padding: 0 10px;
  background: var(--surface-warm);
  border: 1px solid var(--border);
  border-radius: 8px;
  transition: border-color 0.16s, box-shadow 0.16s, background 0.16s;
}

.g-search:focus-within {
  background: var(--surface);
  border-color: var(--primary);
  box-shadow: 0 0 0 3px rgba(227, 93, 47, 0.1);
}

.g-search :deep(.ic) {
  color: var(--muted);
}

.g-search input {
  flex: 1;
  min-width: 0;
  border: 0;
  outline: 0;
  background: transparent;
  font-size: 12px;
  color: var(--ink);
}

.g-search input::placeholder {
  color: var(--muted);
}

.g-search kbd {
  flex: none;
  padding: 1px 5px;
  border: 1px solid var(--border);
  border-radius: 4px;
  background: var(--surface);
  color: var(--muted);
  font-family: var(--font-sans);
  font-size: 9.5px;
}

.icon-btn {
  position: relative;
  width: 34px;
  height: 34px;
  display: inline-grid;
  place-items: center;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  color: var(--ink-soft);
  transition: background 0.14s, border-color 0.14s, color 0.14s;
}

.icon-btn:hover {
  background: var(--surface);
  border-color: var(--border);
  color: var(--primary);
}

.icon-btn .dot {
  position: absolute;
  top: 7px;
  right: 7px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: var(--danger);
  border: 1.5px solid var(--surface);
}

.user-menu {
  position: relative;
}

.user-trigger {
  display: flex;
  align-items: center;
  gap: 8px;
  height: 38px;
  padding: 0 6px 0 3px;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  transition: background 0.14s, border-color 0.14s;
}

.user-trigger:hover {
  background: var(--surface-warm);
  border-color: var(--border);
}

.user-trigger :deep(.ic) {
  color: var(--muted);
}

.user-trigger b {
  display: block;
  font-size: 12px;
  font-weight: 600;
  line-height: 1.3;
  text-align: left;
}

.user-trigger span > span {
  display: block;
  font-size: 10px;
  color: var(--muted);
  line-height: 1.2;
  text-align: left;
}

.avatar {
  width: 29px;
  height: 29px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 8px;
  background: var(--ink);
  color: #f6f2eb;
  font-family: var(--font-display);
  font-size: 13px;
  font-weight: 700;
}

.dropdown {
  position: absolute;
  right: 0;
  top: calc(100% + 8px);
  min-width: 244px;
  padding: 8px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius);
  box-shadow: var(--shadow-lg);
  opacity: 0;
  visibility: hidden;
  transform: translateY(-6px);
  transition: opacity 0.16s var(--ease), transform 0.16s var(--ease), visibility 0.16s;
  z-index: 70;
}

.dropdown.is-open {
  opacity: 1;
  visibility: visible;
  transform: translateY(0);
}

.dropdown-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 5px 8px 8px;
  border-bottom: 1px solid var(--border);
  margin-bottom: 6px;
  font-size: 11px;
  color: var(--muted);
}

.dropdown-item {
  display: flex;
  align-items: center;
  gap: 8px;
  padding: 8px;
  border-radius: 7px;
  font-size: 12px;
  color: var(--ink-soft);
  transition: background 0.14s;
}

.dropdown-item:hover {
  background: var(--surface-warm);
  color: var(--primary-deep);
}

.dropdown-item b {
  font-weight: 500;
}

.dropdown-item time {
  margin-left: auto;
  flex: none;
  font-size: 11px;
  color: var(--muted);
  font-weight: 600;
}

.dropdown-item.unread b {
  font-weight: 600;
}

.dropdown-sep {
  height: 1px;
  margin: 6px 0;
  background: var(--border);
}

.dropdown-link {
  display: flex;
  align-items: center;
  gap: 8px;
  width: 100%;
  padding: 8px;
  border: 0;
  border-radius: 7px;
  background: transparent;
  font-size: 12px;
  color: var(--ink-soft);
  text-align: left;
}

.dropdown-link:hover {
  background: var(--surface-warm);
  color: var(--primary-deep);
}

.dropdown-link.danger:hover {
  background: var(--danger-soft);
  color: var(--danger);
}

/* ---------- 抽屉 ---------- */
.mask {
  display: none;
  position: fixed;
  inset: 0;
  z-index: 55;
  background: rgba(34, 31, 27, 0.42);
}

/* ---------- 响应式 ---------- */
@media (max-width: 1279px) {
  .topbar {
    padding: 0 18px;
  }
}

@media (max-width: 1023px) {
  .side {
    transform: translateX(-100%);
    transition: transform 0.22s var(--ease);
    box-shadow: var(--shadow-lg);
  }

  .side.is-open {
    transform: translateX(0);
  }

  .main {
    margin-left: 0;
  }

  .menu-btn {
    display: grid;
  }

  .mask {
    display: block;
    opacity: 0;
    pointer-events: none;
    transition: opacity 0.18s var(--ease);
  }

  .mask.is-open {
    opacity: 1;
    pointer-events: auto;
  }
}

@media (max-width: 900px) {
  .g-search,
  .env-badge {
    display: none;
  }

  .crumb {
    display: none;
  }

  .page-name::before {
    display: none;
  }
}
</style>
