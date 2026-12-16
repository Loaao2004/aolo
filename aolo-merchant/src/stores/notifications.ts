import { defineStore } from 'pinia'
import { ref } from 'vue'
import { useAuthStore } from './auth'
import {
  getUnreadNotificationCount,
  listNotifications,
  markAllNotificationsRead,
  markNotificationRead,
  type NoticeItem,
} from '@/api/notifications'

const POLL_MS = 60000
const HEARTBEAT_MS = 25000
const BACKOFF_MS = [1000, 2000, 4000, 8000, 16000, 30000]

interface NotifyFrame {
  type?: string
  unreadCount?: number
  notification?: NoticeItem
}

/**
 * 站内通知：WebSocket 实时推送（/api/ws/notify）+ 60s 轮询兜底。
 * - 收到 {type:'notification'}：用 unreadCount 更新角标，把 notification 插入/刷新最近列表，version++ 供通知中心刷新；
 * - 非主动关闭：1s/2s/4s/8s/16s/30s 退避重连；4401（token 无效）停止重连；
 * - WS 未连接时保留 60s 轮询兜底；logout/reset 时关闭连接并停止一切定时器。
 * 生命周期由 MerchantLayout 挂载/卸载驱动。
 */
export const useNotificationStore = defineStore('notifications', () => {
  const auth = useAuthStore()
  const unread = ref(0)
  const recent = ref<NoticeItem[]>([])
  const recentLoading = ref(false)
  const live = ref(false)
  const version = ref(0)

  let timer: number | undefined
  let socket: WebSocket | null = null
  let heartbeat: number | undefined
  let reconnectTimer: number | undefined
  let attempt = 0
  let intentionalClose = true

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

  function applyPush(msg: NotifyFrame) {
    if (typeof msg.unreadCount === 'number') unread.value = Math.max(0, msg.unreadCount)
    const n = msg.notification
    if (n && typeof n.id === 'number') {
      const exists = recent.value.some((x) => x.id === n.id)
      recent.value = exists
        ? recent.value.map((x) => (x.id === n.id ? { ...x, ...n } : x))
        : [n, ...recent.value].slice(0, 5)
    }
    version.value += 1
  }

  function clearHeartbeat() {
    if (heartbeat !== undefined) {
      window.clearInterval(heartbeat)
      heartbeat = undefined
    }
  }

  function scheduleReconnect() {
    if (intentionalClose || reconnectTimer !== undefined) return
    const delay = BACKOFF_MS[Math.min(attempt, BACKOFF_MS.length - 1)]
    attempt += 1
    reconnectTimer = window.setTimeout(() => {
      reconnectTimer = undefined
      if (!intentionalClose) connect()
    }, delay)
  }

  function dropSocket() {
    clearHeartbeat()
    if (socket) {
      socket.onopen = null
      socket.onmessage = null
      socket.onclose = null
      socket.onerror = null
      try { socket.close() } catch { /* ignore */ }
      socket = null
    }
    live.value = false
  }

  function connect() {
    if (intentionalClose) return
    if (typeof WebSocket === 'undefined') return
    const token = auth.token
    if (!token) return
    if (socket && (socket.readyState === WebSocket.OPEN || socket.readyState === WebSocket.CONNECTING)) return
    const proto = window.location.protocol === 'https:' ? 'wss' : 'ws'
    const url = `${proto}://${window.location.host}/api/ws/notify?token=${encodeURIComponent(token)}`
    let ws: WebSocket
    try {
      ws = new WebSocket(url)
    } catch {
      scheduleReconnect()
      return
    }
    socket = ws
    ws.onopen = () => {
      if (socket !== ws) return
      attempt = 0
      live.value = true
      refreshUnread()
      clearHeartbeat()
      heartbeat = window.setInterval(() => {
        if (ws.readyState === WebSocket.OPEN) {
          try { ws.send('{"type":"ping"}') } catch { /* ignore */ }
        }
      }, HEARTBEAT_MS)
    }
    ws.onmessage = (ev) => {
      if (socket !== ws) return
      try {
        const msg = JSON.parse(String(ev.data)) as NotifyFrame
        if (msg && msg.type === 'notification') applyPush(msg)
      } catch { /* 忽略非 JSON 帧 */ }
    }
    ws.onerror = () => { /* onclose 会接管重连 */ }
    ws.onclose = (ev) => {
      if (socket !== ws) return
      clearHeartbeat()
      socket = null
      live.value = false
      // 4401：token 无效/过期，停止重连（重新登录后由 startPolling 再次建立）
      if (ev.code === 4401) {
        stopPolling()
        return
      }
      scheduleReconnect()
    }
  }

  function startPolling() {
    if (timer !== undefined) return
    intentionalClose = false
    refreshUnread()
    timer = window.setInterval(() => {
      // 轮询兜底：WS 不在线时才拉未读数，避免与实时推送重复
      if (!socket || socket.readyState !== WebSocket.OPEN) refreshUnread()
    }, POLL_MS)
    connect()
  }

  function stopPolling() {
    intentionalClose = true
    if (timer !== undefined) {
      window.clearInterval(timer)
      timer = undefined
    }
    if (reconnectTimer !== undefined) {
      window.clearTimeout(reconnectTimer)
      reconnectTimer = undefined
    }
    dropSocket()
    attempt = 0
  }

  function reset() {
    stopPolling()
    unread.value = 0
    recent.value = []
    recentLoading.value = false
  }

  return {
    unread, recent, recentLoading, live, version,
    refreshUnread, loadRecent, readOne, readAll, startPolling, stopPolling, reset,
  }
})
