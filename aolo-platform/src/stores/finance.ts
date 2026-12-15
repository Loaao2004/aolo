import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { getPlatformFinanceOverview, type PlatformFinanceOverview } from '@/api/finance'

/**
 * 平台资金总览：结算管理 / 提现审核两页的顶部汇总条与侧栏角标共用一份数据。
 * 审核、打款、生成结算单后调用 load(true) 同步刷新。
 */
export const useFinanceStore = defineStore('finance', () => {
  const overview = ref<PlatformFinanceOverview | null>(null)
  const loading = ref(false)
  const loadedAt = ref(0)
  let inflight: Promise<void> | null = null

  const pendingSettlement = computed(() => overview.value?.pendingSettlementCount ?? 0)
  const pendingWithdrawal = computed(() => overview.value?.pendingWithdrawalCount ?? 0)

  /** 30 秒内复用；force 时等待在途请求结束后强制重拉 */
  async function load(force = false) {
    if (!force && loadedAt.value && Date.now() - loadedAt.value < 30_000) return
    if (inflight) {
      try {
        await inflight
      } catch {
        /* 上一次失败不阻塞重试 */
      }
      if (!force && loadedAt.value && Date.now() - loadedAt.value < 30_000) return
    }
    loading.value = true
    inflight = (async () => {
      try {
        overview.value = await getPlatformFinanceOverview()
        loadedAt.value = Date.now()
      } finally {
        loading.value = false
        inflight = null
      }
    })()
    await inflight
  }

  function reset() {
    overview.value = null
    loadedAt.value = 0
  }

  return { overview, loading, loadedAt, pendingSettlement, pendingWithdrawal, load, reset }
})
