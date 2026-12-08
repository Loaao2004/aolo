import { request } from './request'
import type { PageResult } from './product-types'

export interface MerchantPenalty {
  id: number
  merchantId: number
  merchantName?: string
  penaltyType: 'WARNING' | 'SUSPEND' | 'BAN' | string
  reason: string
  status: string
  startTime?: string
  endTime?: string | null
  operatorName?: string
  revokeTime?: string | null
  revokeReason?: string | null
  createTime: string
}

export function listMerchantPenalties(params: { status?: string; pageNum: number; pageSize: number }) {
  return request<PageResult<MerchantPenalty>>({ url: '/merchant/penalties', method: 'get', params })
}

export const PENALTY_TYPE: Record<string, string> = {
  WARNING: '警告',
  SUSPEND: '暂停营业',
  BAN: '封禁',
}

export const PENALTY_STATUS: Record<string, string> = {
  ACTIVE: '生效中',
  REVOKED: '已撤销',
  EXPIRED: '已过期',
}

export function penaltyTypeLabel(type: string) {
  return PENALTY_TYPE[type] ?? type
}
