import { defineStore } from 'pinia'
import { ref } from 'vue'
import { getProfile, login as loginApi, logout as logoutApi } from '@/api/auth'
import { getStore } from '@/api/store'
import type { MerchantUser, StoreInfo } from '@/api/types'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem('aolo-merchant-token') || '')
  const user = ref<MerchantUser | null>(null)
  const store = ref<StoreInfo | null>(null)

  async function login(username: string, password: string) {
    const res = await loginApi({ username, password })
    token.value = res.token
    localStorage.setItem('aolo-merchant-token', res.token)
    user.value = res.merchantUser
    return res
  }

  async function loadProfile() {
    user.value = await getProfile()
  }

  async function loadStore() {
    store.value = await getStore()
    return store.value
  }

  async function logout() {
    try { await logoutApi() } catch { /* ignore */ }
    token.value = ''
    user.value = null
    store.value = null
    localStorage.removeItem('aolo-merchant-token')
  }

  return { token, user, store, login, loadProfile, loadStore, logout }
})
