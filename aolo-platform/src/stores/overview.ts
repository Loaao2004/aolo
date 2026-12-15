import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  getDashboardOverview,
  listAuditHistory,
  listPenalties,
  type AuditHistoryRow,
  type PlatformDashboard,
} from '@/api/governance'
import { useAuthStore } from '@/stores/auth'

/**
 * 平台治理概览：侧栏角标、看板 KPI 与待办中心共用同一份数据源，
 * 避免「侧栏 3 / 看板 7」这类两处数字打架。
 */
export const useOverviewStore = defineStore('overview', () => {
  const dashboard = ref<PlatformDashboard | null>(null)
  const penaltyPending = ref(0)
  const auditFeed = ref<AuditHistoryRow[]>([])
  const loading = ref(false)
  const loadedAt = ref(0)

  const merchantPending = computed(() => dashboard.value?.merchantPending ?? 0)
  const productPending = computed(() => dashboard.value?.productPendingAudit ?? 0)
  const afterSalePending = computed(() => dashboard.value?.afterSalePending ?? 0)
  const todoTotal = computed(
    () => merchantPending.value + productPending.value + afterSalePending.value + penaltyPending.value,
  )

  /** 30 秒内复用，避免切路由重复打接口；force 用于手动刷新 */
  async function load(force = false) {
    if (loading.value) return
    if (!force && loadedAt.value && Date.now() - loadedAt.value < 30_000) return
    loading.value = true
    try {
      // 受限角色（如审核专员）没有违规/审核历史权限，跳过对应请求，避免整页 403 报错
      const auth = useAuthStore()
      const can = (permission: string) => auth.permissions.includes(permission)
      const [overview, penalties, feed] = await Promise.all([
        can('platform:dashboard:view') ? getDashboardOverview() : Promise.resolve(null),
        can('platform:penalty:manage')
          ? listPenalties({ status: 'ACTIVE', pageNum: 1, pageSize: 1 }).catch(() => null)
          : Promise.resolve(null),
        can('platform:audit-history:view')
          ? listAuditHistory({ pageNum: 1, pageSize: 4 }).catch(() => null)
          : Promise.resolve(null),
      ])
      dashboard.value = overview
      penaltyPending.value = penalties?.total ?? 0
      auditFeed.value = feed?.list ?? []
      loadedAt.value = Date.now()
    } finally {
      loading.value = false
    }
  }

  function reset() {
    dashboard.value = null
    penaltyPending.value = 0
    auditFeed.value = []
    loadedAt.value = 0
  }

  return {
    dashboard,
    penaltyPending,
    auditFeed,
    loading,
    loadedAt,
    merchantPending,
    productPending,
    afterSalePending,
    todoTotal,
    load,
    reset,
  }
})
