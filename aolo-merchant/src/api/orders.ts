import { request } from './request'
import type { PageResult } from './product-types'
import type { MerchantOrder } from './order-types'

export function listMerchantOrders(params: {
  status?: string
  keyword?: string
  pageNum?: number
  pageSize?: number
}) {
  return request<PageResult<MerchantOrder>>({ url: '/merchant/orders', method: 'get', params })
}

export function getMerchantOrder(subOrderNo: string) {
  return request<MerchantOrder>({ url: `/merchant/orders/${subOrderNo}`, method: 'get' })
}

export function shipMerchantOrder(subOrderNo: string, data: { logisticsCompany: string; logisticsNo: string }) {
  return request<void>({ url: `/merchant/orders/${subOrderNo}/ship`, method: 'post', data })
}

export const ORDER_STATUS_LABEL: Record<string, string> = {
  UNPAID: '待支付',
  PAID: '已支付',
  TO_SHIP: '待发货',
  SHIPPED: '已发货',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
  CLOSED: '已关闭',
  REFUNDED: '已退款',
  PARTIAL_REFUNDED: '部分退款',
}

export function orderTone(status: string): 'ok' | 'warn' | 'bad' | 'gray' {
  if (status === 'TO_SHIP') return 'warn'
  if (status === 'SHIPPED' || status === 'PAID') return 'ok'
  if (status === 'COMPLETED') return 'ok'
  if (status === 'CANCELLED' || status === 'CLOSED') return 'gray'
  return 'gray'
}
