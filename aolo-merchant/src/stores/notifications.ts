import { defineStore } from 'pinia'
import { ref } from 'vue'
import {
  getUnreadNotificationCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  type NoticeItem,
} from '@/api/notifications'

const POLL_MS = 60000

/**
 * 站内通知：未读数轮询（60s）+ 顶栏最近 5 条 + 已读操作。
 * 轮询只在 MerchantLayout 挂载期间运行，退出登录/卸载时停止。
 */
export const useNotificationStore = defineStore('notifications', () => {
  const unread = ref(0)
  const recent = ref<NoticeItem[]>([])
  const recentLoading = ref(false)
  let timer: number | undefined

  async function refreshUnread() {
    try {
      unread.value = Number(await getUnreadNotificationCount()) || 0
    } catch { /* 静默：角标不影响主流程 */ }
  }

  async function loadRecent() {
    recentLoading.value = true
    try {
      const res = await listNotifications({ pageNum: 1, pageSize: 5 })
      recent.value = res.list || []
    } catch { /* 静默 */ } finally {
      recentLoading.value = false
    }
  }

  async function readOne(id: number) {
    await markNotificationRead(id)
    unread.value = Math.max(0, unread.value - 1)
    recent.value = recent.value.map((n) => (n.id === id ? { ...n, readFlag: true } : n))
  }

  async function readAll() {
    if (unread.value <= 0) return
    await markAllNotificationsRead()
    unread.value = 0
    recent.value = recent.value.map((n) => ({ ...n, readFlag: true }))
  }

  function startPolling() {
    if (timer !== undefined) return
    refreshUnread()
    timer = window.setInterval(refreshUnread, POLL_MS)
  }

  function stopPolling() {
    if (timer !== undefined) {
      window.clearInterval(timer)
      timer = undefined
    }
  }

  function reset() {
    stopPolling()
    unread.value = 0
    recent.value = []
  }

  return { unread, recent, recentLoading, refreshUnread, loadRecent, readOne, readAll, startPolling, stopPolling, reset }
})
