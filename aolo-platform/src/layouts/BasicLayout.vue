<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const dark = ref(document.documentElement.classList.contains('dark'))
const isLight = computed(() => !dark.value)

const nav = [
  { path: '/merchants', label: '商家审核', icon: 'shop' },
  { path: '/product-audits', label: '商品审核', icon: 'box' },
  { path: '/categories', label: '分类管理', icon: 'grid' },
  { path: '/merchant-accounts', label: '商家账号', icon: 'user' },
  { path: '/orders', label: '订单监管', icon: 'order' },
  { path: '/after-sales', label: '售后监管', icon: 'after' },
  { path: '/coupons', label: '优惠券', icon: 'ticket' },
  { path: '/banners', label: '首页 Banner', icon: 'banner' },
  { path: '/commissions', label: '佣金管理', icon: 'coin' },
]

const activePath = computed(() => route.meta.activeMenu ?? route.path)

function toggleTheme() {
  dark.value = !dark.value
  document.documentElement.classList.toggle('dark', dark.value)
  localStorage.setItem('aolo-theme', dark.value ? 'dark' : 'light')
}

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
  router.replace('/login')
}
</script>

<template>
  <div class="layout">
    <aside class="sider">
      <div class="brand">
        <span class="brand-mark">A</span>
        <div class="brand-text">
          <span class="brand-name">Aolo</span>
          <span class="brand-sub">Platform Console</span>
        </div>
        <button class="theme-btn" :aria-label="isLight ? '切换到暗色' : '切换到浅色'" @click="toggleTheme">
          <svg v-if="isLight" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round">
            <circle cx="12" cy="12" r="4" />
            <path d="M12 2v2M12 20v2M4.9 4.9l1.4 1.4M17.7 17.7l1.4 1.4M2 12h2M20 12h2M4.9 19.1l1.4-1.4M17.7 6.3l1.4-1.4" />
          </svg>
          <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round">
            <path d="M20 14.5A8 8 0 0 1 9.5 4 8 8 0 1 0 20 14.5Z" />
          </svg>
        </button>
      </div>

      <div class="nav-label">管理</div>
      <router-link
        v-for="item in nav"
        :key="item.path"
        :to="item.path"
        class="nav-item"
        :class="{ active: activePath === item.path }"
      >
        <svg v-if="item.icon === 'shop'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M4 20V9l8-5 8 5v11" /><path d="M9 20v-6h6v6" />
        </svg>
        <svg v-else-if="item.icon === 'box'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M12 3 3 8v8l9 5 9-5V8l-9-5Z" /><path d="m3 8 9 5 9-5" /><path d="M12 13v8" />
        </svg>
        <svg v-else-if="item.icon === 'grid'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <rect x="3" y="3" width="7" height="7" rx="1.5" /><rect x="14" y="3" width="7" height="7" rx="1.5" />
          <rect x="3" y="14" width="7" height="7" rx="1.5" /><rect x="14" y="14" width="7" height="7" rx="1.5" />
        </svg>
        <svg v-else-if="item.icon === 'user'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="8" r="4" /><path d="M4 21c0-4 3.6-6 8-6s8 2 8 6" />
        </svg>
        <svg v-else-if="item.icon === 'order'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M6 3h12v18l-3-2-3 2-3-2-3 2V3Z" /><path d="M9 8h6M9 12h6" />
        </svg>
        <svg v-else-if="item.icon === 'ticket'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M4 9V6h16v3a3 3 0 0 0 0 6v3H4v-3a3 3 0 0 0 0-6Z" /><path d="M14 6v2M14 11v2M14 16v2" />
        </svg>
        <svg v-else-if="item.icon === 'banner'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <rect x="3" y="5" width="18" height="14" rx="2" /><path d="m3 15 5-4 4 3 3-3 6 5" /><circle cx="8" cy="9" r="1.2" />
        </svg>
        <svg v-else-if="item.icon === 'after'" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <path d="M3 12a9 9 0 1 0 3-6.7" /><path d="M3 4v5h5" />
        </svg>
        <svg v-else viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
          <circle cx="12" cy="12" r="9" /><path d="M12 7v10M9 9.5h4.5a1.8 1.8 0 0 1 0 3.6H9" />
        </svg>
        <span>{{ item.label }}</span>
      </router-link>

      <div class="sider-foot">
        <div class="user">
          <span class="avatar">{{ (auth.user?.username ?? 'U').slice(0, 1).toUpperCase() }}</span>
          <div class="user-text">
            <span class="user-name">{{ auth.user?.username ?? '未登录' }}</span>
            <span class="user-role">{{ auth.user?.roleKey ?? '—' }}</span>
          </div>
          <button class="logout" title="退出登录" aria-label="退出登录" @click="onLogout">
            <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round">
              <path d="M9 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h4" /><path d="m16 17 5-5-5-5" /><path d="M21 12H9" />
            </svg>
          </button>
        </div>
        <div class="version">v0.1 · Cisco Console</div>
      </div>
    </aside>

    <main class="main">
      <router-view />
    </main>
  </div>
</template>

<style scoped>
.layout {
  display: flex;
  height: 100%;
  background: var(--bg);
}

.sider {
  width: 232px;
  flex: 0 0 232px;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 20px 12px;
  background: var(--shell);
  border-right: 1px solid var(--border);
}

.brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 0 8px 24px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  flex: 0 0 34px;
  border-radius: 8px;
  background: var(--accent);
  font-family: var(--font-display);
  font-weight: 700;
  font-size: 18px;
  color: #fff;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
  min-width: 0;
}

.brand-name {
  font-family: var(--font-display);
  font-weight: 600;
  font-size: 17px;
  color: #fff;
  letter-spacing: 0.01em;
}

.brand-sub {
  font-size: 10px;
  color: var(--muted);
  font-weight: 500;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  white-space: nowrap;
}

.theme-btn {
  margin-left: auto;
  width: 30px;
  height: 30px;
  flex: 0 0 30px;
  border-radius: var(--radius-pill);
  border: 1px solid var(--border-strong);
  background: transparent;
  color: var(--muted);
  display: grid;
  place-items: center;
  cursor: pointer;
  transition: color 0.18s, border-color 0.18s;
}

.theme-btn:hover {
  color: #fff;
  border-color: var(--accent);
}

.theme-btn:focus-visible {
  outline: none;
  box-shadow: var(--focus);
}

.theme-btn svg {
  width: 15px;
  height: 15px;
}

.nav-label {
  padding: 0 12px 8px;
  font-size: 11px;
  letter-spacing: 0.14em;
  text-transform: uppercase;
  color: var(--meta);
  font-weight: 600;
}

.nav-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border-radius: var(--radius-sm);
  color: var(--muted);
  font-weight: 500;
  font-size: 14px;
  border-left: 2px solid transparent;
  transition: background 0.18s, color 0.18s;
}

.nav-item:hover {
  background: rgba(255, 255, 255, 0.04);
  color: #fff;
}

.nav-item.active {
  background: var(--accent-soft);
  color: #fff;
  border-left-color: var(--accent);
}

.nav-item svg {
  width: 17px;
  height: 17px;
  flex: 0 0 17px;
  opacity: 0.9;
}

.sider-foot {
  margin-top: auto;
  padding: 0 4px;
}

.user {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 8px;
  border-top: 1px solid var(--border);
}

.avatar {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  flex: 0 0 30px;
  border-radius: 50%;
  background: var(--accent-soft);
  border: 1px solid rgba(4, 159, 217, 0.35);
  color: var(--accent-hover);
  font-weight: 600;
  font-size: 13px;
}

.user-text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  line-height: 1.25;
}

.user-name {
  font-size: 13px;
  color: #fff;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
}

.user-role {
  font-size: 10px;
  letter-spacing: 0.08em;
  color: var(--meta);
}

.logout {
  margin-left: auto;
  width: 28px;
  height: 28px;
  border: 1px solid transparent;
  border-radius: 8px;
  background: transparent;
  color: var(--meta);
  display: grid;
  place-items: center;
  cursor: pointer;
}

.logout:hover {
  color: #ff7b83;
  border-color: rgba(207, 32, 48, 0.4);
  background: rgba(207, 32, 48, 0.1);
}

.logout svg {
  width: 15px;
  height: 15px;
}

.version {
  padding: 10px 8px 0;
  font-size: 10px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--meta);
}

.main {
  flex: 1;
  min-width: 0;
  overflow: auto;
  background: var(--bg);
}
</style>
