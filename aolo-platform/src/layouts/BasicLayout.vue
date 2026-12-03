<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowDown, Goods, Grid, Shop } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const activeMenu = computed(() => route.meta.activeMenu ?? route.path)

async function onCommand(command: string) {
  if (command === 'profile') {
    router.push('/profile')
    return
  }
  if (command === 'logout') {
    await auth.logout()
    router.replace('/login')
  }
}
</script>

<template>
  <el-container class="layout">
    <el-aside width="220px" class="sider">
      <div class="brand">
        <span class="brand-mark">A</span>
        <span class="brand-name">Aolo <em>平台管理</em></span>
      </div>

      <el-menu
        :default-active="activeMenu"
        router
        class="menu"
        background-color="transparent"
        text-color="#c7cdd8"
        active-text-color="#ffffff"
      >
        <el-menu-item index="/merchants">
          <el-icon><Shop /></el-icon>
          <span>商家审核</span>
        </el-menu-item>
        <el-menu-item index="/product-audits">
          <el-icon><Goods /></el-icon>
          <span>商品审核</span>
        </el-menu-item>
        <el-menu-item index="/categories">
          <el-icon><Grid /></el-icon>
          <span>分类管理</span>
        </el-menu-item>
      </el-menu>

      <div class="sider-footer">Platform Console · v0.1</div>
    </el-aside>

    <el-container>
      <el-header class="header">
        <el-breadcrumb separator="/">
          <el-breadcrumb-item :to="{ path: '/merchants' }">平台管理</el-breadcrumb-item>
          <el-breadcrumb-item>{{ route.meta.title }}</el-breadcrumb-item>
        </el-breadcrumb>

        <el-dropdown trigger="click" @command="onCommand">
          <span class="user">
            <span class="avatar">{{ (auth.user?.username ?? 'U').slice(0, 1).toUpperCase() }}</span>
            <span class="username">{{ auth.user?.username ?? '未登录' }}</span>
            <el-icon><ArrowDown /></el-icon>
          </span>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item disabled>{{ auth.user?.roleKey ?? '' }}</el-dropdown-item>
              <el-dropdown-item command="profile" divided>个人中心</el-dropdown-item>
              <el-dropdown-item command="logout">退出登录</el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </el-header>

      <el-main class="main">
        <router-view />
      </el-main>
    </el-container>
  </el-container>
</template>

<style scoped>
.layout {
  height: 100%;
}

.sider {
  display: flex;
  flex-direction: column;
  background: var(--aolo-sider-bg);
}

.brand {
  display: flex;
  align-items: center;
  gap: 10px;
  height: 64px;
  padding: 0 20px;
  color: #fff;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 30px;
  height: 30px;
  border-radius: 8px;
  background: linear-gradient(135deg, #4f8bff, #2f6bff);
  font-weight: 700;
}

.brand-name {
  font-size: 16px;
  font-weight: 600;
  letter-spacing: 0.5px;
}

.brand-name em {
  font-style: normal;
  font-size: 12px;
  font-weight: 400;
  color: #8d97a8;
  margin-left: 2px;
}

.menu {
  border-right: none;
  padding: 8px;
}

.menu :deep(.el-menu-item) {
  height: 44px;
  border-radius: 8px;
  margin-bottom: 4px;
}

.menu :deep(.el-menu-item:hover) {
  background: rgba(255, 255, 255, 0.06);
}

.menu :deep(.el-menu-item.is-active) {
  background: var(--aolo-brand);
}

.sider-footer {
  margin-top: auto;
  padding: 16px 20px;
  font-size: 12px;
  color: #5b6474;
}

.header {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 64px;
  padding: 0 24px;
  background: #fff;
  border-bottom: 1px solid var(--aolo-border);
}

.user {
  display: flex;
  align-items: center;
  gap: 8px;
  cursor: pointer;
  color: var(--aolo-text);
  outline: none;
}

.avatar {
  display: grid;
  place-items: center;
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: #eaf0ff;
  color: var(--aolo-brand);
  font-size: 13px;
  font-weight: 600;
}

.username {
  font-size: 14px;
}

.main {
  padding: 0;
  background: var(--aolo-bg);
  overflow: auto;
}
</style>
