import { request } from './request'
import type { PageResult, PlatformOrder, PlatformOrderDetail } from './types'

export interface OrderQuery {
  status?: string
  orderNo?: string
  storeId?: number
  pageNum: number
  pageSize: number
}

export function listPlatformOrders(params: OrderQuery) {
  return request<PageResult<PlatformOrder>>({ url: '/platform/orders', params })
}

export function getPlatformOrder(orderNo: string) {
  return request<PlatformOrderDetail>({ url: `/platform/orders/${orderNo}` })
}
