import { request } from './request'
import type { PageResult } from './types'

/** 平台站内通知（对应 /platform/notifications） */
export interface PlatformNotification {
  id: number
  receiverType: string
  receiverId: number
  type: string
  title: string
  content?: string | null
  bizType?: string | null
  bizNo?: string | null
  readFlag: boolean
  createTime: string
}

export function listPlatformNotifications(params: { unreadOnly?: boolean; pageNum: number; pageSize: number }) {
  return request<PageResult<PlatformNotification>>({ url: '/platform/notifications', params })
}

export function getPlatformUnreadCount() {
  return request<number>({ url: '/platform/notifications/unread-count' })
}

export function markPlatformNotificationRead(id: number) {
  return request<void>({ url: `/platform/notifications/${id}/read`, method: 'post' })
}

export function markAllPlatformNotificationsRead() {
  return request<void>({ url: '/platform/notifications/read-all', method: 'post' })
}
