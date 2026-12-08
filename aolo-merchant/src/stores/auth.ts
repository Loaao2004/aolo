import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getProfile, login as loginApi, logout as logoutApi } from '@/api/auth'
import { getStore } from '@/api/store'
import type { MerchantUser, StoreInfo } from '@/api/types'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('aolo-merchant-token') || '')
  const user = ref<MerchantUser | null>(null)
  const store = ref<StoreInfo | null>(null)
  const permissions = ref<string[]>([])

  async function login(username: string, password: string) {
    const res = await loginApi({ username, password })
    token.value = res.token
    localStorage.setItem('aolo-merchant-token', res.token)
    user.value = res.merchantUser
    permissions.value = res.permissions ?? res.merchantUser?.permissions ?? []
    return res
  }

  async function loadProfile() {
    const profile = await getProfile()
    user.value = profile
    permissions.value = profile.permissions ?? permissions.value
    return profile
  }

  async function loadStore() {
    store.value = await getStore()
    return store.value
  }

  function has(permission: string) {
    return permissions.value.includes(permission)
  }

  async function logout() {
    try { await logoutApi() } catch { /* ignore */ }
    token.value = ''
    user.value = null
    store.value = null
    permissions.value = []
    localStorage.removeItem('aolo-merchant-token')
  }

  return { token, user, store, permissions, login, loadProfile, loadStore, has, logout }
})
