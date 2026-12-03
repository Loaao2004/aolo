import { request } from './request'
import type { MerchantAccount, PageResult } from './types'

export interface AccountQuery {
  status?: string
  keyword?: string
  pageNum: number
  pageSize: number
}

export function listMerchantAccounts(params: AccountQuery) {
  return request<PageResult<MerchantAccount>>({ url: '/platform/merchant-accounts', params })
}

export function updateMerchantAccountStatus(id: number, status: 'APPROVED' | 'DISABLED') {
  return request<void>({ url: `/platform/merchant-accounts/${id}/status`, method: 'put', data: { status } })
}
