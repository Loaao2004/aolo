import { ref } from 'vue'
import { defineStore } from 'pinia'
import * as authApi from '@/api/auth'
import type { PlatformUser } from '@/api/types'
import { clearToken, getToken, setToken } from '@/utils/token'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(getToken())
  const user = ref<PlatformUser | null>(null)

  async function login(username: string, password: string) {
    const result = await authApi.login({ username, password })
    token.value = result.token
    user.value = result.platformUser
    setToken(result.token)
  }

  async function loadProfile() {
    if (!token.value) return
    user.value = await authApi.getProfile()
  }

  async function logout() {
    try {
      await authApi.logout()
    } catch {
      // 退出失败不阻塞本地清理
    }
    token.value = ''
    user.value = null
    clearToken()
  }

  return { token, user, login, loadProfile, logout }
})
