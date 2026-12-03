import { request } from './request'
import type { MerchantApply, PageResult } from './types'

export interface MerchantQuery {
  status?: string
  keyword?: string
  pageNum: number
  pageSize: number
}

export function listMerchants(params: MerchantQuery) {
  return request<PageResult<MerchantApply>>({ url: '/platform/merchants', params })
}

export function getMerchant(id: number) {
  return request<MerchantApply>({ url: `/platform/merchants/${id}` })
}

export function approveMerchant(id: number, remark = '') {
  return request<void>({
    url: `/platform/merchants/${id}/approve`,
    method: 'post',
    data: { remark },
  })
}

export function rejectMerchant(id: number, remark: string) {
  return request<void>({
    url: `/platform/merchants/${id}/reject`,
    method: 'post',
    data: { remark },
  })
}
