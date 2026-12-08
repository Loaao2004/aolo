import { request } from './request'

export interface SeckillActivity {
  id: number
  name: string
  description?: string | null
  startTime: string
  endTime: string
  status: string
  itemCount: number
  createTime: string
  updateTime: string
}

export interface SeckillItem {
  id: number
  activityId: number
  productId: number
  skuId: number
  productName: string
  productImage?: string | null
  skuSpec?: string | null
  originalPrice: number
  seckillPrice: number
  seckillStock: number
  soldCount: number
  remainingStock: number
  perMemberLimit: number
  sortOrder: number
  status: string
}

export interface SeckillDetail extends SeckillActivity {
  phase: string
  serverTime: string
  items: SeckillItem[]
}

export interface SeckillPayload {
  name: string
  description?: string
  startTime: string
  endTime: string
}

export interface SeckillItemPayload {
  productId: number
  skuId: number
  seckillPrice: number
  seckillStock: number
  perMemberLimit: number
  sortOrder: number
}

export const SECKILL_STATUS: Record<string, string> = {
  ENABLED: '已启用',
  DISABLED: '已停用',
}

export function secTone(status: string) {
  return status === 'ENABLED' ? 'approved' : 'draft'
}

export function listActivities(params: { pageNum?: number; pageSize?: number; status?: string } = {}) {
  return request<{ pageNum: number; pageSize: number; total: number; list: SeckillActivity[] }>({
    url: '/platform/seckill/activities',
    method: 'get',
    params,
  })
}

export function getActivity(id: number) {
  return request<SeckillDetail>({ url: `/platform/seckill/activities/${id}`, method: 'get' })
}

export function createActivity(data: SeckillPayload) {
  return request<SeckillDetail>({ url: '/platform/seckill/activities', method: 'post', data })
}

export function updateActivity(id: number, data: SeckillPayload) {
  return request<SeckillDetail>({ url: `/platform/seckill/activities/${id}`, method: 'put', data })
}

export function enableActivity(id: number) {
  return request({ url: `/platform/seckill/activities/${id}/enable`, method: 'post' })
}

export function disableActivity(id: number) {
  return request({ url: `/platform/seckill/activities/${id}/disable`, method: 'post' })
}

export function deleteActivity(id: number) {
  return request({ url: `/platform/seckill/activities/${id}`, method: 'delete' })
}

export function addItem(activityId: number, data: SeckillItemPayload) {
  return request<SeckillItem>({ url: `/platform/seckill/activities/${activityId}/items`, method: 'post', data })
}

export function updateItem(activityId: number, itemId: number, data: Omit<SeckillItemPayload, 'productId' | 'skuId'>) {
  return request<SeckillItem>({
    url: `/platform/seckill/activities/${activityId}/items/${itemId}`,
    method: 'put',
    data,
  })
}

export function deleteItem(activityId: number, itemId: number) {
  return request({ url: `/platform/seckill/activities/${activityId}/items/${itemId}`, method: 'delete' })
}
