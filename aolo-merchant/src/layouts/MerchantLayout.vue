<script setup lang="ts">
import { computed, onMounted, ref, watch, type Component } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Bell, ChatDotSquare, Coin, Goods, HomeFilled, List, Menu, RefreshLeft, Setting, SwitchButton, User, UserFilled, Warning,
} from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { getTodoCounts } from '@/api/notifications'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const nav: Array<{ name: string; path: string; label: string; icon: Component; permission?: string; badge?: boolean }> = [
  { name: 'home', path: '/', label: '概览', icon: HomeFilled },
  { name: 'store', path: '/store', label: '店铺设置', icon: Setting },
  { name: 'products', path: '/products', label: '商品管理', icon: Goods },
  { name: 'orders', path: '/orders', label: '订单管理', icon: List },
  { name: 'after-sales', path: '/after-sales', label: '售后管理', icon: RefreshLeft },
  { name: 'reviews', path: '/reviews', label: '评价管理', icon: ChatDotSquare },
  { name: 'commissions', path: '/commissions', label: '佣金记录', icon: Coin },
  { name: 'accounts', path: '/accounts', label: '子账号', icon: UserFilled, permission: 'merchant:sub-account:manage' },
  { name: 'penalties', path: '/penalties', label: '处罚记录', icon: Warning },
  { name: 'notifications', path: '/notifications', label: '通知', icon: Bell, badge: true },
]

const visibleNav = computed(() => nav.filter(item => !item.permission || auth.has(item.permission)))
const current = computed(() => (route.meta.title as string) || '概览')
const hasStore = computed(() => !!auth.store)
const todoCount = ref(0)
const drawer = ref(false)

async function loadTodo() {
  try {
    todoCount.value = (await getTodoCounts()).total
  } catch { /* 静默：角标不影响主流程 */ }
}

onMounted(async () => {
  try {
    if (!auth.user) await auth.loadProfile()
    if (!auth.store) await auth.loadStore()
  } catch { /* interceptor 已提示 */ }
  loadTodo()
})

watch(() => route.fullPath, loadTodo)

function go(path: string) {
  drawer.value = false
  router.push(path)
}

async function onLogout() {
  await auth.logout()
  router.replace('/login')
}
</script>

<template>
  <div class="app-shell">
    <aside class="merchant-side">
      <div class="m-brand">
        <div class="mark">A</div>
        <div>
          <div class="brand-t">Aolo 商家</div>
          <div class="brand-s">MERCHANT_CENTER</div>
        </div>
      </div>

      <nav class="m-nav">
        <div
          v-for="item in visibleNav"
          :key="item.name"
          class="m-nav-item"
          :class="{ active: (route.meta.activeMenu || route.name) === item.name }"
          @click="go(item.path)"
        >
          <el-icon><component :is="item.icon" /></el-icon>
          <span>{{ item.label }}</span>
          <span v-if="item.badge && todoCount > 0" class="m-badge">{{ todoCount }}</span>
        </div>
      </nav>

      <div class="m-side-foot">
        <div class="m-user">
          <div class="avatar">{{ (auth.user?.username || '商').slice(0, 1).toUpperCase() }}</div>
          <div style="min-width: 0">
            <div class="u-name">{{ auth.user?.username || '商家' }}</div>
            <div class="u-role">{{ auth.user?.roleKey === 'MERCHANT_ADMIN' ? '商家管理员' : auth.user?.roleKey === 'MERCHANT_MANAGER' ? '商家经理' : '商家员工' }}</div>
          </div>
          <el-icon class="m-logout" @click="onLogout"><SwitchButton /></el-icon>
        </div>
      </div>
    </aside>

    <main class="merchant-main">
      <header class="m-top">
        <button class="m-menu-btn" aria-label="打开菜单" @click="drawer = true">
          <el-icon><Menu /></el-icon>
        </button>
        <div class="m-crumb">商家中心 / <b>{{ current }}</b></div>
        <div class="spacer" />
        <span v-if="hasStore" class="m-store-pill">● {{ auth.store?.storeName }}</span>
        <span v-else class="m-store-pill warn">● 尚未创建店铺</span>
        <el-button text circle @click="go('/profile')">
          <el-icon><User /></el-icon>
        </el-button>
      </header>
      <div class="m-body">
        <router-view />
      </div>
    </main>

    <el-drawer v-model="drawer" direction="ltr" size="240px" :with-header="false" class="m-side-drawer">
      <div class="m-drawer-inner">
        <div class="m-brand">
          <div class="mark">A</div>
          <div>
            <div class="brand-t">Aolo 商家</div>
            <div class="brand-s">MERCHANT_CENTER</div>
          </div>
        </div>
        <nav class="m-nav">
          <div
            v-for="item in visibleNav"
            :key="item.name"
            class="m-nav-item"
            :class="{ active: (route.meta.activeMenu || route.name) === item.name }"
            @click="go(item.path)"
          >
            <el-icon><component :is="item.icon" /></el-icon>
            <span>{{ item.label }}</span>
            <span v-if="item.badge && todoCount > 0" class="m-badge">{{ todoCount }}</span>
          </div>
        </nav>
        <div class="m-drawer-foot">
          <div class="m-user">
            <div class="avatar">{{ (auth.user?.username || '商').slice(0, 1).toUpperCase() }}</div>
            <div style="min-width: 0">
              <div class="u-name">{{ auth.user?.username || '商家' }}</div>
              <div class="u-role">{{ auth.user?.roleKey === 'MERCHANT_ADMIN' ? '商家管理员' : auth.user?.roleKey === 'MERCHANT_MANAGER' ? '商家经理' : '商家员工' }}</div>
            </div>
            <el-icon class="m-logout" @click="onLogout"><SwitchButton /></el-icon>
          </div>
        </div>
      </div>
    </el-drawer>
  </div>
</template>
