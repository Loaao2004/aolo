import { request } from './request'
import { listProducts } from './products'
import { listMerchantOrders } from './orders'
import type { PageResult } from './product-types'

export interface TodoCounts {
  pendingProducts: number
  toShipOrders: number
  total: number
}

export async function getTodoCounts(): Promise<TodoCounts> {
  const [products, orders] = await Promise.all([
    listProducts({ auditStatus: 'PENDING', pageNum: 1, pageSize: 1 }),
    listMerchantOrders({ status: 'TO_SHIP', pageNum: 1, pageSize: 1 }),
  ])
  const pendingProducts = products.total || 0
  const toShipOrders = orders.total || 0
  return { pendingProducts, toShipOrders, total: pendingProducts + toShipOrders }
}

export interface NoticeItem {
  id: number
  receiverType?: string
  receiverId?: number
  type: string
  title: string
  content: string
  bizType?: string | null
  bizNo?: string | null
  readFlag: boolean
  dedupeKey?: string | null
  createTime?: string
}

export function listNotifications(params: { unreadOnly?: boolean; pageNum?: number; pageSize?: number }) {
  return request<PageResult<NoticeItem>>({ url: '/merchant/notifications', method: 'get', params })
}

export function getUnreadNotificationCount() {
  return request<number>({ url: '/merchant/notifications/unread-count', method: 'get' })
}

export function markNotificationRead(id: number) {
  return request<void>({ url: `/merchant/notifications/${id}/read`, method: 'post' })
}

export function markAllNotificationsRead() {
  return request<void>({ url: '/merchant/notifications/read-all', method: 'post' })
}

/** 通知类型 → 图标名（与 utils/icons.ts 的 sprite 对应） */
export function noticeIcon(type: string): string {
  if (type.startsWith('AFTER_SALE')) return type === 'AFTER_SALE_SLA' ? 'alert-circle' : 'refresh-ccw'
  if (type.startsWith('SETTLEMENT')) return 'bag'
  if (type.startsWith('WITHDRAW')) return 'wallet'
  return 'bell'
}

/** 通知类型 → 语义色 */
export function noticeTone(type: string): 'primary' | 'warn' | 'success' | 'danger' | 'gray' {
  if (type === 'AFTER_SALE_SLA') return 'danger'
  if (type.startsWith('AFTER_SALE')) return 'primary'
  if (type === 'WITHDRAW_REJECTED' || type === 'SETTLEMENT_REJECTED') return 'danger'
  if (type === 'WITHDRAW_PAID' || type === 'SETTLEMENT_PAID') return 'success'
  if (type.startsWith('WITHDRAW')) return 'warn'
  if (type.startsWith('SETTLEMENT')) return 'primary'
  return 'gray'
}

/** 通知关联的业务页面（bizType 由后端写入：AFTER_SALE / SETTLEMENT / WITHDRAWAL） */
export function noticeRoute(n: Pick<NoticeItem, 'bizType'>): string {
  if (n.bizType === 'SETTLEMENT') return '/finance/settlements'
  if (n.bizType === 'WITHDRAWAL') return '/finance/withdrawals'
  if (n.bizType === 'AFTER_SALE') return '/after-sales'
  return '/notifications'
}
