import { request } from './request'
import type { PageResult } from './product-types'

export interface FinanceOverview {
  availableAmount: number
  frozenAmount: number
  pendingSettlementAmount: number
  totalIncome: number
  totalWithdrawn: number
  monthIncome: number
}

export interface WalletLog {
  id: number
  merchantId?: number
  type: string
  amount: number
  balanceAfter: number
  refNo?: string | null
  remark?: string | null
  createTime?: string
}

export interface SettlementBill {
  id: number
  billNo: string
  merchantId?: number
  merchantName?: string
  periodStart: string
  periodEnd: string
  orderCount: number
  orderAmount: number
  commissionAmount: number
  settlementAmount: number
  adjustmentAmount: number
  payableAmount: number
  status: string
  auditRemark?: string | null
  auditTime?: string | null
  paidTime?: string | null
  payVoucher?: string | null
  createTime?: string
  updateTime?: string
}

export interface SettlementItem {
  id: number
  billId: number
  commissionRecordId: number
  orderSubId: number
  orderSubNo: string
  orderAmount: number
  commissionAmount: number
  settlementAmount: number
  createTime?: string
}

export interface SettlementDetail extends SettlementBill {
  items: SettlementItem[]
}

export interface Withdrawal {
  id: number
  applyNo: string
  merchantId?: number
  merchantName?: string
  amount: number
  accountName: string
  accountNo: string
  bankName: string
  status: string
  rejectReason?: string | null
  auditTime?: string | null
  paidTime?: string | null
  payVoucher?: string | null
  createTime?: string
  updateTime?: string
}

export interface WithdrawalApplyPayload {
  amount: number
  accountName: string
  accountNo: string
  bankName: string
}

export function getFinanceOverview() {
  return request<FinanceOverview>({ url: '/merchant/finance/overview', method: 'get' })
}

export function listWalletLogs(params: { type?: string; pageNum?: number; pageSize?: number } = {}) {
  return request<PageResult<WalletLog>>({ url: '/merchant/finance/logs', method: 'get', params })
}

export function listSettlements(params: {
  status?: string
  periodStart?: string
  periodEnd?: string
  pageNum?: number
  pageSize?: number
} = {}) {
  return request<PageResult<SettlementBill>>({ url: '/merchant/settlements', method: 'get', params })
}

export function getSettlementDetail(id: number) {
  return request<SettlementDetail>({ url: `/merchant/settlements/${id}`, method: 'get' })
}

export function listWithdrawals(params: { status?: string; pageNum?: number; pageSize?: number } = {}) {
  return request<PageResult<Withdrawal>>({ url: '/merchant/withdrawals', method: 'get', params })
}

export function getWithdrawalDetail(id: number) {
  return request<Withdrawal>({ url: `/merchant/withdrawals/${id}`, method: 'get' })
}

export function applyWithdrawal(data: WithdrawalApplyPayload) {
  return request<number>({ url: '/merchant/withdrawals', method: 'post', data })
}

export const WALLET_LOG_TYPES: Array<{ value: string; label: string }> = [
  { value: '', label: '全部类型' },
  { value: 'SETTLEMENT_IN', label: '结算入账' },
  { value: 'WITHDRAW_APPLY', label: '提现申请' },
  { value: 'WITHDRAW_REJECT', label: '提现驳回' },
  { value: 'WITHDRAW_PAID', label: '提现打款' },
  { value: 'REFUND_ADJUST', label: '退款调整' },
]

export const WALLET_LOG_TYPE_LABEL: Record<string, string> = {
  SETTLEMENT_IN: '结算入账',
  WITHDRAW_APPLY: '提现申请',
  WITHDRAW_REJECT: '提现驳回',
  WITHDRAW_PAID: '提现打款',
  REFUND_ADJUST: '退款调整',
}

export const WALLET_LOG_TYPE_TONE: Record<string, string> = {
  SETTLEMENT_IN: 'success',
  WITHDRAW_APPLY: 'warn',
  WITHDRAW_REJECT: 'primary',
  WITHDRAW_PAID: 'gray',
  REFUND_ADJUST: 'danger',
}

export const SETTLEMENT_STATUS_LABEL: Record<string, string> = {
  PENDING_AUDIT: '待审核',
  APPROVED: '已通过',
  REJECTED: '已驳回',
  PAID: '已打款',
}

export const SETTLEMENT_STATUS_TONE: Record<string, string> = {
  PENDING_AUDIT: 'warn',
  APPROVED: 'primary',
  REJECTED: 'danger',
  PAID: 'success',
}

export const WITHDRAWAL_STATUS_LABEL: Record<string, string> = {
  PENDING: '待审核',
  APPROVED: '待打款',
  PAID: '已打款',
  REJECTED: '已驳回',
}

export const WITHDRAWAL_STATUS_TONE: Record<string, string> = {
  PENDING: 'warn',
  APPROVED: 'primary',
  PAID: 'success',
  REJECTED: 'danger',
}

export const FINANCE_WITHDRAW_PERMISSION = 'merchant:finance:withdraw'
