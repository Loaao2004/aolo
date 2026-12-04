import { request } from './request'
import type { PageResult } from './product-types'
import type { CommissionRecord } from './order-types'

export function listMerchantCommissions(params: { status?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<CommissionRecord>>({ url: '/merchant/commissions', method: 'get', params })
}

export const COMMISSION_STATUS_LABEL: Record<string, string> = {
  PENDING: '待结算',
  SETTLED: '已结算',
}
