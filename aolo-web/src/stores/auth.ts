import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getProfile } from '@/api/member'
import { login as apiLogin, logout as apiLogout } from '@/api/auth'
import { clearToken, getToken, setToken } from '@/utils/token'
import type { MemberUser } from '@/api/types'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(getToken())
  const user = ref<MemberUser | null>(null)
  const isLogin = computed(() => Boolean(token.value))

  async function login(username: string, password: string) {
    const res = await apiLogin(username, password)
    token.value = res.token
    setToken(res.token)
    user.value = res.member
    return res
  }

  async function loadProfile() {
    if (!token.value) return null
    try {
      user.value = await getProfile()
      return user.value
    } catch {
      token.value = ''
      user.value = null
      clearToken()
      return null
    }
  }

  async function logout() {
    try {
      if (token.value) await apiLogout()
    } catch {
      // 忽略退出接口异常
    }
    token.value = ''
    user.value = null
    clearToken()
  }

  return { token, user, isLogin, login, loadProfile, logout }
})
