import { request } from './request'
import type { PageResult } from './types'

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
  return request<PageResult<NoticeItem>>({ url: '/member/notifications', method: 'get', params })
}

export function getUnreadNotificationCount() {
  return request<number>({ url: '/member/notifications/unread-count', method: 'get' })
}

export function markNotificationRead(id: number) {
  return request<void>({ url: `/member/notifications/${id}/read`, method: 'post' })
}

export function markAllNotificationsRead() {
  return request<void>({ url: '/member/notifications/read-all', method: 'post' })
}

/** 通知类型 → 图标名（Icon.vue 内置子集） */
export function noticeIcon(type: string): string {
  if (type.startsWith('AFTER_SALE')) return type === 'AFTER_SALE_SLA' ? 'clock' : 'refresh-ccw'
  return 'bell'
}

/** 通知类型 → 语义色 */
export function noticeTone(type: string): 'primary' | 'warn' | 'success' | 'danger' | 'gray' {
  if (type === 'AFTER_SALE_SLA') return 'danger'
  if (type.startsWith('AFTER_SALE')) return 'primary'
  return 'gray'
}

/** 通知关联的业务页面：售后类进入对应售后单详情；其余类型不跳转 */
export function noticeRoute(n: Pick<NoticeItem, 'bizType' | 'bizNo'>): string | null {
  if (n.bizType === 'AFTER_SALE') {
    return n.bizNo ? `/after-sales/${n.bizNo}` : '/after-sales'
  }
  return null
}
