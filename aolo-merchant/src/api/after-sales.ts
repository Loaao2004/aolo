import { request } from './request'
import type { PageResult } from './product-types'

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
  type: string
  status: string
  reason: string
  refundAmount: number
  memberId: number
  merchantId: number
  storeId: number
  storeName: string
  items?: AfterSaleItem[]
  itemCount?: number
  pendingHours?: number | null
  slaLevel?: string | null
  latestStatusTime?: string | null
  createTime: string
  updateTime: string
}

export interface AfterSaleSlaConfig {
  warnHours: number
  overdueHours: number
  updateBy?: string | null
  updateTime?: string | null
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

export const AFTER_SALE_TYPE_LABEL: Record<string, string> = {
  REFUND_ONLY: '仅退款',
  RETURN_REFUND: '退货退款',
}

export const AFTER_SALE_STATUS_LABEL: Record<string, string> = {
  PENDING_MERCHANT: '待处理',
  WAIT_BUYER_RETURN: '待买家退货',
  BUYER_RETURNED: '待确认收货',
  MERCHANT_RECEIVED: '已收货',
  REFUNDING: '退款中',
  REFUND_FAILED: '退款失败',
  COMPLETED: '已完成',
  MERCHANT_REJECTED: '已拒绝',
  PLATFORM_PENDING: '平台介入中',
  PLATFORM_REJECTED: '平台已驳回',
  CANCELLED: '已取消',
}

export const AFTER_SALE_STATUS_TONE: Record<string, string> = {
  PENDING_MERCHANT: 'warn',
  WAIT_BUYER_RETURN: 'warn',
  BUYER_RETURNED: 'warn',
  MERCHANT_RECEIVED: 'ok',
  REFUNDING: 'ok',
  REFUND_FAILED: 'bad',
  COMPLETED: 'ok',
  MERCHANT_REJECTED: 'bad',
  PLATFORM_PENDING: 'warn',
  PLATFORM_REJECTED: 'bad',
  CANCELLED: 'gray',
}

export const AFTER_SALE_ACTION_LABEL: Record<string, string> = {
  APPLY: '买家提交申请',
  AGREE: '商家同意退款',
  AGREE_REFUND: '商家同意退款',
  CANCEL: '买家撤销',
  APPROVE: '商家同意',
  REJECT: '商家拒绝',
  RETURN: '买家已退货',
  CONFIRM_RECEIPT: '商家确认收货',
  SUBMIT_RETURN: '买家已退货',
  REQUEST_ARBITRATION: '申请平台介入',
  ARBITRATE_APPROVE: '平台支持买家',
  ARBITRATE_REJECT: '平台驳回',
  REFUND_SUCCESS: '退款成功',
  REFUND_FAILED: '退款失败',
  RETRY_REFUND: '平台重试退款',
  ARBITRATE: '买家申请平台介入',
  PLATFORM_APPROVE: '平台支持买家',
  PLATFORM_REJECT: '平台驳回',
}

export const REFUND_STATUS_LABEL: Record<string, string> = {
  SUCCESS: '退款成功',
  FAILED: '退款失败',
  PROCESSING: '退款中',
  PENDING: '待退款',
}

export function listAfterSales(params: { status?: string; keyword?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<AfterSaleListItem>>({ url: '/merchant/after-sales', method: 'get', params })
}

export function getAfterSale(afterSaleNo: string) {
  return request<AfterSaleDetail>({ url: `/merchant/after-sales/${afterSaleNo}`, method: 'get' })
}

export function approveAfterSale(afterSaleNo: string, data: { remark?: string }) {
  return request<void>({ url: `/merchant/after-sales/${afterSaleNo}/approve`, method: 'post', data })
}

export function rejectAfterSale(afterSaleNo: string, data: { remark: string }) {
  return request<void>({ url: `/merchant/after-sales/${afterSaleNo}/reject`, method: 'post', data })
}

export function confirmAfterSaleReceipt(afterSaleNo: string, data: { remark?: string }) {
  return request<void>({ url: `/merchant/after-sales/${afterSaleNo}/confirm-receipt`, method: 'post', data })
}

export function getSlaConfig() {
  return request<AfterSaleSlaConfig>({ url: '/merchant/after-sales/sla-config', method: 'get' })
}
