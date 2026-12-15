import { request } from './request'
import type { PageResult } from './product-types'
import type { CommissionRecord } from './order-types'

export function listMerchantCommissions(params: { status?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<CommissionRecord>>({ url: '/merchant/commissions', method: 'get', params })
}

export const COMMISSION_STATUS_LABEL: Record<string, string> = {
  PENDING: '待结算',
  SETTLING: '结算中',
  SETTLED: '已结算',
  CANCELLED: '已取消',
  REVERSED: '已冲销',
}

export const COMMISSION_STATUS_TONE: Record<string, string> = {
  PENDING: 'warn',
  SETTLING: 'primary',
  SETTLED: 'success',
  CANCELLED: 'gray',
  REVERSED: 'danger',
}

export const COMMISSION_TABS: Array<{ value: string; label: string }> = [
  { value: '', label: '全部' },
  { value: 'PENDING', label: '待结算' },
  { value: 'SETTLING', label: '结算中' },
  { value: 'SETTLED', label: '已结算' },
  { value: 'CANCELLED', label: '已取消' },
  { value: 'REVERSED', label: '已冲销' },
]
