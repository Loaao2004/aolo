import { request } from './request'
import type { PageResult } from './types'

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
  createTime: string
  updateTime: string
  /** 最新状态时间（后端取 update_time，缺省回退 create_time） */
  latestStatusTime?: string | null
  /** 商家处理时间（同意/拒绝） */
  merchantAuditTime?: string | null
  /** 平台仲裁时间（裁决后才有） */
  platformAuditTime?: string | null
  /** 售后商品明细（列表接口已返回，便于展示商品数与摘要） */
  items?: AfterSaleItem[]
  itemCount?: number
  /** 后端 SLA：待商家处理 / 待平台裁决才有值；≥24h WARN，≥48h OVERDUE */
  pendingHours?: number | null
  slaLevel?: 'NORMAL' | 'WARN' | 'OVERDUE' | string | null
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
  PENDING_MERCHANT: '待商家处理',
  WAIT_BUYER_RETURN: '待买家退货',
  BUYER_RETURNED: '待商家收货',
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
  return request<PageResult<AfterSaleListItem>>({ url: '/platform/after-sales', method: 'get', params })
}

export function getAfterSale(afterSaleNo: string) {
  return request<AfterSaleDetail>({ url: `/platform/after-sales/${afterSaleNo}`, method: 'get' })
}

export function arbitrateAfterSale(afterSaleNo: string, data: { action: 'APPROVE' | 'REJECT'; remark?: string }) {
  return request<void>({ url: `/platform/after-sales/${afterSaleNo}/arbitrate`, method: 'post', data })
}

export function retryRefund(afterSaleNo: string) {
  return request<void>({ url: `/platform/after-sales/${afterSaleNo}/retry-refund`, method: 'post' })
}

/** 售后 SLA 阈值配置（单行全局配置，默认 24/48 小时） */
export interface AfterSaleSlaConfig {
  warnHours: number
  overdueHours: number
  updateBy?: number | null
  updateTime?: string | null
}

export function getSlaConfig() {
  return request<AfterSaleSlaConfig>({ url: '/platform/after-sales/sla-config', method: 'get' })
}

export function updateSlaConfig(data: { warnHours: number; overdueHours: number }) {
  return request<AfterSaleSlaConfig>({ url: '/platform/after-sales/sla-config', method: 'put', data })
}
