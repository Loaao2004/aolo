import { ref } from 'vue'
import { defineStore } from 'pinia'
import { getCartCount } from '@/api/member'
import { getToken } from '@/utils/token'

export const useCartStore = defineStore('cart', () => {
  const count = ref(0)

  async function refresh() {
    if (!getToken()) {
      count.value = 0
      return
    }
    try {
      const res = await getCartCount()
      count.value = res?.totalQuantity || 0
    } catch {
      count.value = 0
    }
  }

  return { count, refresh }
})
