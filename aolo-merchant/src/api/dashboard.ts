import { request } from './request'

export interface TrendPoint {
  statDate: string
  orderCount: number
  salesAmount: number
}

export interface MerchantDashboard {
  productTotal: number
  productOnSale: number
  productPendingAudit: number
  orderToday: number
  orderToShip: number
  orderShipped: number
  orderCompleted: number
  salesTotal: number
  salesToday: number
  afterSalePending: number
  commissionTotal: number
  commissionSettled: number
  trend: TrendPoint[]
}

export function getMerchantDashboard() {
  return request<MerchantDashboard>({ url: '/merchant/dashboard/overview', method: 'get' })
}
