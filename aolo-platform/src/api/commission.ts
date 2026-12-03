import { request } from './request'
import type { CommissionRecord, CommissionRule, PageResult } from './types'

export interface CommissionQuery {
  status?: string
  merchantId?: number
  pageNum: number
  pageSize: number
}

export function getCommissionRule() {
  return request<CommissionRule>({ url: '/platform/commission-rule' })
}

export function updateCommissionRule(rate: number) {
  return request<void>({ url: '/platform/commission-rule', method: 'put', data: { rate } })
}

export function listCommissionRecords(params: CommissionQuery) {
  return request<PageResult<CommissionRecord>>({ url: '/platform/commission-records', params })
}

export function settleCommissionRecord(id: number) {
  return request<void>({ url: `/platform/commission-records/${id}/settle`, method: 'post' })
}
