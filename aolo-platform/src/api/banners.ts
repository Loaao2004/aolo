import { request } from './request'
import type { PageResult } from './types'

export interface Banner {
  id: number
  title: string
  imageUrl: string
  linkUrl?: string | null
  position: string
  sortOrder: number
  status: string
  startTime?: string | null
  endTime?: string | null
  createTime?: string
  updateTime?: string
}

export interface BannerPayload {
  title: string
  imageUrl: string
  linkUrl?: string
  position: string
  sortOrder: number
  enabled: boolean
  startTime?: string
  endTime?: string
}

export const BANNER_POSITION: Record<string, string> = {
  HOME_TOP: '首页顶部',
  HOME_MIDDLE: '首页中部',
  HOME_BOTTOM: '首页底部',
}

export const BANNER_STATUS: Record<string, string> = {
  ENABLED: '已启用',
  DISABLED: '已停用',
}

export function listBanners(params: { status?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<Banner>>({ url: '/platform/banners', method: 'get', params })
}
export function createBanner(data: BannerPayload) {
  return request<{ id: number }>({ url: '/platform/banners', method: 'post', data })
}
export function updateBanner(id: number, data: BannerPayload) {
  return request<void>({ url: `/platform/banners/${id}`, method: 'put', data })
}
export function enableBanner(id: number) {
  return request<void>({ url: `/platform/banners/${id}/enable`, method: 'post' })
}
export function disableBanner(id: number) {
  return request<void>({ url: `/platform/banners/${id}/disable`, method: 'post' })
}
export function deleteBanner(id: number) {
  return request<void>({ url: `/platform/banners/${id}`, method: 'delete' })
}
