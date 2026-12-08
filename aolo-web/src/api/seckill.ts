import { request } from './request'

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

export interface SeckillActivity {
  id: number
  name: string
  description?: string | null
  startTime: string
  endTime: string
  status: string
  phase: 'UPCOMING' | 'ONGOING' | 'ENDED' | 'DISABLED'
  serverTime: string
  items: SeckillItem[]
}

export interface SeckillRecord {
  id: number
  activityId: number
  activityName: string
  itemId: number
  orderNo: string
  productId: number
  skuId: number
  productName: string
  productImage?: string | null
  skuSpec?: string | null
  quantity: number
  unitPrice: number
  totalAmount: number
  status: string
  orderStatus: string
  createTime: string
}

export interface SeckillOrderResult {
  orderNo: string
  payAmount: number
  expireTime: string
}

export function listSeckillActivities() {
  return request<SeckillActivity[]>({ url: '/public/seckill/activities', method: 'get' })
}

export function getSeckillActivity(id: number) {
  return request<SeckillActivity>({ url: `/public/seckill/activities/${id}`, method: 'get' })
}

export function createSeckillOrder(
  itemId: number,
  data: { addressId?: number; quantity: number; requestId: string; remark?: string },
) {
  return request<SeckillOrderResult>({ url: `/member/seckill/items/${itemId}/orders`, method: 'post', data })
}

export function listSeckillRecords(params: { pageNum?: number; pageSize?: number } = {}) {
  return request<{ pageNum: number; pageSize: number; total: number; list: SeckillRecord[] }>({
    url: '/member/seckill/records',
    method: 'get',
    params,
  })
}
