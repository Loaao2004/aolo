import { request } from './request'
import type { PageResult, ProductDetail, ProductMerchant } from './types'

export interface ProductAuditQuery {
  auditStatus?: string
  keyword?: string
  pageNum: number
  pageSize: number
}

export function listProductAudits(params: ProductAuditQuery) {
  return request<PageResult<ProductMerchant>>({ url: '/platform/product-audits', params })
}

export function getProductAudit(id: number) {
  return request<ProductDetail>({ url: `/platform/product-audits/${id}` })
}

export function approveProduct(id: number, remark = '') {
  return request<void>({
    url: `/platform/product-audits/${id}/approve`,
    method: 'post',
    data: { remark },
  })
}

export function rejectProduct(id: number, remark: string) {
  return request<void>({
    url: `/platform/product-audits/${id}/reject`,
    method: 'post',
    data: { remark },
  })
}
