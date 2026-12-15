import { request } from './request'
import type { PageResult } from './types'

export type AfterSaleType = 'REFUND_ONLY' | 'RETURN_REFUND'

export interface AfterSaleItem {
  orderItemId: number
  skuId: number
  productName: string
  skuSpec?: string | null
  productImage?: string | null
  price: number
  quantity: number
  refundAmount: number
}

export interface AfterSaleLog {
  operatorType: string
  operatorId?: number | null
  action: string
  fromStatus?: string | null
  toStatus?: string | null
  remark?: string | null
  createTime: string
}

export interface RefundRecord {
  refundNo: string
  channel: string
  amount: number
  status: string
  externalRefundNo?: string | null
  errorMsg?: string | null
  refundTime?: string | null
  createTime: string
}

export interface AfterSaleListItem {
  afterSaleNo: string
  orderNo: string
  subOrderNo: string
  type: AfterSaleType
  status: string
  reason: string
  refundAmount: number
  memberId: number
  merchantId: number
  storeId: number
  storeName: string
  createTime: string
  updateTime: string
  items?: AfterSaleItem[]
  itemCount?: number
}

export interface AfterSaleDetail extends AfterSaleListItem {
  description?: string | null
  images: string[]
  returnLogisticsCompany?: string | null
  returnLogisticsNo?: string | null
  returnTime?: string | null
  merchantRemark?: string | null
  merchantAuditTime?: string | null
  receiveTime?: string | null
  platformRemark?: string | null
  platformAuditTime?: string | null
  completeTime?: string | null
  cancelTime?: string | null
  items: AfterSaleItem[]
  logs: AfterSaleLog[]
  refund?: RefundRecord | null
}

export interface AfterSaleApplyPayload {
  subOrderNo: string
  type: AfterSaleType
  reason: string
  description?: string
  images?: string[]
  items: Array<{ orderItemId: number; quantity: number }>
}

export const AFTER_SALE_TYPE_LABEL: Record<string, string> = {
  REFUND_ONLY: '仅退款',
  RETURN_REFUND: '退货退款',
}

export const AFTER_SALE_STATUS_LABEL: Record<string, string> = {
  PENDING_MERCHANT: '待商家处理',
  WAIT_BUYER_RETURN: '待退货',
  BUYER_RETURNED: '已退货',
  MERCHANT_RECEIVED: '商家已收货',
  REFUNDING: '退款中',
  REFUND_FAILED: '退款失败',
  COMPLETED: '已完成',
  MERCHANT_REJECTED: '商家已拒绝',
  PLATFORM_PENDING: '平台介入中',
  PLATFORM_REJECTED: '平台已驳回',
  CANCELLED: '已取消',
}

export const AFTER_SALE_STATUS_TONE: Record<string, string> = {
  PENDING_MERCHANT: 'orange',
  WAIT_BUYER_RETURN: 'orange',
  BUYER_RETURNED: 'blue',
  MERCHANT_RECEIVED: 'blue',
  REFUNDING: 'blue',
  REFUND_FAILED: 'red',
  COMPLETED: 'green',
  MERCHANT_REJECTED: 'red',
  PLATFORM_PENDING: 'orange',
  PLATFORM_REJECTED: 'red',
  CANCELLED: 'gray',
}

export const AFTER_SALE_REASONS = [
  '七天无理由退货',
  '商品质量问题',
  '商品与描述不符',
  '少件/漏发',
  '发错货',
  '其他原因',
]

export const AFTER_SALE_ACTION_LABEL: Record<string, string> = {
  APPLY: '提交申请',
  CANCEL: '撤销申请',
  APPROVE: '商家同意',
  REJECT: '商家拒绝',
  RETURN: '买家退货',
  SUBMIT_RETURN: '买家已退货',
  REQUEST_ARBITRATION: '申请平台介入',
  ARBITRATE_APPROVE: '平台支持买家',
  ARBITRATE_REJECT: '平台驳回',
  CONFIRM_RECEIPT: '商家确认收货',
  REFUND_SUCCESS: '退款成功',
  REFUND_FAILED: '退款失败',
  RETRY_REFUND: '重试退款',
  ARBITRATE: '申请平台介入',
  PLATFORM_APPROVE: '平台支持买家',
  PLATFORM_REJECT: '平台驳回',
  AUTO_APPROVE_TIMEOUT: '超时自动同意',
  PLATFORM_FORCE_CLOSE: '平台强制关闭',
  AGREE: '商家同意退款',
}

export const REFUND_STATUS_LABEL: Record<string, string> = {
  SUCCESS: '退款成功',
  FAILED: '退款失败',
  PROCESSING: '退款中',
  PENDING: '待退款',
}

export function listAfterSales(params: { status?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<AfterSaleListItem>>({ url: '/member/after-sales', method: 'get', params })
}

export function getAfterSale(afterSaleNo: string) {
  return request<AfterSaleDetail>({ url: `/member/after-sales/${afterSaleNo}`, method: 'get' })
}

export function applyAfterSale(data: AfterSaleApplyPayload) {
  return request<{ afterSaleNo: string }>({ url: '/member/after-sales', method: 'post', data })
}

export function cancelAfterSale(afterSaleNo: string) {
  return request<void>({ url: `/member/after-sales/${afterSaleNo}/cancel`, method: 'post' })
}

export function returnAfterSale(afterSaleNo: string, data: { logisticsCompany: string; logisticsNo: string }) {
  return request<void>({ url: `/member/after-sales/${afterSaleNo}/return`, method: 'post', data })
}

export function arbitrateAfterSale(afterSaleNo: string, data: { remark?: string }) {
  return request<void>({ url: `/member/after-sales/${afterSaleNo}/arbitrate`, method: 'post', data })
}
