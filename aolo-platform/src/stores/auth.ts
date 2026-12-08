import { ref } from 'vue'
import { defineStore } from 'pinia'
import * as authApi from '@/api/auth'
import { myMenus } from '@/api/rbac'
import type { PlatformMenu, PlatformUser } from '@/api/types'
import { clearToken, getToken, setToken } from '@/utils/token'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(getToken())
  const user = ref<PlatformUser | null>(null)
  const permissions = ref<string[]>([])
  const menus = ref<PlatformMenu[]>([])
  const ready = ref(false)

  async function login(username: string, password: string) {
    const result = await authApi.login({ username, password })
    token.value = result.token
    user.value = result.platformUser
    permissions.value = result.permissions ?? []
    menus.value = [...(result.menus ?? [])].sort((a, b) => a.sortOrder - b.sortOrder)
    ready.value = true
    setToken(result.token)
  }

  async function loadProfile() {
    if (!token.value) return
    user.value = await authApi.getProfile()
  }

  /** 刷新页面后补齐角色名、动态菜单与权限点（侧栏与路由守卫共用） */
  async function ensureAccess() {
    if (!token.value) return
    if (!user.value) await loadProfile()
    if (!menus.value.length) {
      const list = await myMenus()
      menus.value = [...list].sort((a, b) => a.sortOrder - b.sortOrder)
      if (!permissions.value.length) permissions.value = list.map((item) => item.permission)
    }
    ready.value = true
  }

  function has(permission: string) {
    return permissions.value.includes(permission)
  }

  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // 退出失败不阻塞本地清理
    }
    token.value = ''
    user.value = null
    permissions.value = []
    menus.value = []
    ready.value = false
    clearToken()
  }

  return { token, user, permissions, menus, ready, login, loadProfile, ensureAccess, has, logout }
})
