import { request } from './request'
import type { PageResult } from './types'

/** 平台资金总览（对应 GET /platform/finance/overview） */
export interface PlatformFinanceOverview {
  pendingSettlementCount: number
  pendingWithdrawalCount: number
  monthCommissionIncome: number
  pendingCommissionAmount: number
  paidOutAmount: number
}

export type SettlementStatus = 'PENDING_AUDIT' | 'APPROVED' | 'REJECTED' | 'PAID'

/** 结算单（列表项） */
export interface SettlementBill {
  id: number
  billNo: string
  merchantId: number
  merchantName?: string | null
  periodStart: string
  periodEnd: string
  orderCount: number
  orderAmount: number
  commissionAmount: number
  settlementAmount: number
  adjustmentAmount: number
  payableAmount: number
  status: SettlementStatus | string
  auditRemark?: string | null
  auditTime?: string | null
  paidTime?: string | null
  payVoucher?: string | null
  createTime: string
  updateTime?: string | null
}

/** 结算单明细项 */
export interface SettlementItem {
  id: number
  billId: number
  commissionRecordId: number
  orderSubId: number
  orderSubNo?: string | null
  orderAmount: number
  commissionAmount: number
  settlementAmount: number
  createTime?: string | null
}

/** 结算单详情（含明细） */
export interface SettlementDetail extends SettlementBill {
  items: SettlementItem[]
}

export type WithdrawalStatus = 'PENDING' | 'APPROVED' | 'PAID' | 'REJECTED'

/** 提现申请 */
export interface WithdrawalApply {
  id: number
  applyNo: string
  merchantId: number
  merchantName?: string | null
  amount: number
  accountName: string
  accountNo: string
  bankName: string
  status: WithdrawalStatus | string
  rejectReason?: string | null
  auditTime?: string | null
  paidTime?: string | null
  payVoucher?: string | null
  createTime: string
  updateTime?: string | null
}

export interface SettlementQuery {
  status?: string
  merchantId?: number
  keyword?: string
  periodStart?: string
  periodEnd?: string
  pageNum: number
  pageSize: number
}

export interface WithdrawalQuery {
  status?: string
  keyword?: string
  pageNum: number
  pageSize: number
}

export interface AuditPayload {
  action: 'APPROVE' | 'REJECT'
  remark?: string
}

export interface PayPayload {
  voucherNo: string
  remark?: string
}

export function getPlatformFinanceOverview() {
  return request<PlatformFinanceOverview>({ url: '/platform/finance/overview' })
}

export function generateSettlements(data: { periodStart: string; periodEnd: string }) {
  return request<number>({ url: '/platform/settlements/generate', method: 'post', data })
}

export function listSettlements(params: SettlementQuery) {
  return request<PageResult<SettlementBill>>({ url: '/platform/settlements', params })
}

export function getSettlement(id: number) {
  return request<SettlementDetail>({ url: `/platform/settlements/${id}` })
}

export function auditSettlement(id: number, data: AuditPayload) {
  return request<void>({ url: `/platform/settlements/${id}/audit`, method: 'post', data })
}

export function paySettlement(id: number, data: PayPayload) {
  return request<void>({ url: `/platform/settlements/${id}/pay`, method: 'post', data })
}

export function listWithdrawals(params: WithdrawalQuery) {
  return request<PageResult<WithdrawalApply>>({ url: '/platform/withdrawals', params })
}

export function getWithdrawal(id: number) {
  return request<WithdrawalApply>({ url: `/platform/withdrawals/${id}` })
}

export function auditWithdrawal(id: number, data: AuditPayload) {
  return request<void>({ url: `/platform/withdrawals/${id}/audit`, method: 'post', data })
}

export function payWithdrawal(id: number, data: PayPayload) {
  return request<void>({ url: `/platform/withdrawals/${id}/pay`, method: 'post', data })
}
