import { request } from './request'
import type { PageResult } from './types'

export interface TrendPoint {
  statDate: string
  orderCount: number
  salesAmount: number
}

export interface PlatformDashboard {
  merchantTotal: number
  merchantApproved: number
  merchantPending: number
  merchantDisabled: number
  productTotal: number
  productOnSale: number
  productPendingAudit: number
  orderTotal: number
  orderToday: number
  salesTotal: number
  salesToday: number
  afterSalePending: number
  trend: TrendPoint[]
}

export interface AuditHistoryRow {
  bizType: string
  bizId: number
  merchantId: number
  bizNo: string
  bizName: string
  action: string
  remark: string
  operatorName: string
  createTime: string
}

export interface AuditHistoryQuery {
  bizType?: string
  action?: string
  keyword?: string
  pageNum: number
  pageSize: number
}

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
  revokeReason?: string | null
  createTime: string
}

export interface PenaltyQuery {
  status?: string
  merchantId?: number
  keyword?: string
  pageNum: number
  pageSize: number
}

export interface PenaltyPayload {
  penaltyType: 'WARNING' | 'SUSPEND' | 'BAN'
  reason: string
  endTime?: string | null
}

export interface CategoryShareItem {
  categoryId: number
  name: string
  amount: number
  percent: number
}

export interface CategoryShare {
  range: string
  totalAmount: number
  items: CategoryShareItem[]
}

export function getDashboardOverview() {
  return request<PlatformDashboard>({ url: '/platform/dashboard/overview' })
}

export function getCategoryShare(range = '7d') {
  return request<CategoryShare>({ url: '/platform/dashboard/category-share', params: { range } })
}

/** 后端直接生成 .xlsx（Content-Disposition 附件），前端只负责触发下载 */
export function exportDashboard(range = '7d', sections = 'kpi,trend,category') {
  return request<Blob>({
    url: '/platform/dashboard/export.xlsx',
    params: { range, sections },
    responseType: 'blob',
  })
}

export function listAuditHistory(params: AuditHistoryQuery) {
  return request<PageResult<AuditHistoryRow>>({ url: '/platform/audit-history', params })
}

export function forceOffShelf(productId: number, reason: string) {
  return request<void>({
    url: `/platform/product-audits/${productId}/force-off-shelf`,
    method: 'post',
    data: { reason },
  })
}

export function listPenalties(params: PenaltyQuery) {
  return request<PageResult<MerchantPenalty>>({ url: '/platform/penalties', params })
}

export function createPenalty(merchantId: number, data: PenaltyPayload) {
  return request<number>({ url: `/platform/merchants/${merchantId}/penalties`, method: 'post', data })
}

export function revokePenalty(id: number, reason: string) {
  return request<void>({ url: `/platform/penalties/${id}/revoke`, method: 'post', data: { reason } })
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
