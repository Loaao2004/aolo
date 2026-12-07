import { request } from './request'
import type { PageResult } from './types'

export interface Coupon {
  couponNo: string
  name: string
  type: string
  scope?: string | null
  storeId?: number | null
  thresholdAmount: number
  discountAmount: number
  totalQuantity: number
  claimedQuantity: number
  usedCount?: number | null
  discountTotal?: number | null
  perMemberLimit?: number | null
  startTime: string
  endTime: string
  status: string
  description?: string | null
  createTime?: string
  updateTime?: string
}

export interface CouponPayload {
  name: string
  thresholdAmount: number
  discountAmount: number
  totalQuantity: number
  perMemberLimit: number
  startTime: string
  endTime: string
  description?: string
}

export const COUPON_STATUS: Record<string, string> = {
  DRAFT: '草稿',
  ACTIVE: '进行中',
  DISABLED: '已停用',
}

export function couponTone(status: string) {
  if (status === 'ACTIVE') return 'ok'
  if (status === 'DISABLED') return 'bad'
  return 'draft'
}

export function listCoupons(params: { status?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<Coupon>>({ url: '/platform/coupons', method: 'get', params })
}

export function getCoupon(couponNo: string) {
  return request<Coupon>({ url: `/platform/coupons/${couponNo}`, method: 'get' })
}

export function createCoupon(data: CouponPayload) {
  return request<{ couponNo: string }>({ url: '/platform/coupons', method: 'post', data })
}

export function updateCoupon(couponNo: string, data: CouponPayload) {
  return request<void>({ url: `/platform/coupons/${couponNo}`, method: 'put', data })
}

export function activateCoupon(couponNo: string) {
  return request<void>({ url: `/platform/coupons/${couponNo}/activate`, method: 'post' })
}

export function disableCoupon(couponNo: string) {
  return request<void>({ url: `/platform/coupons/${couponNo}/disable`, method: 'post' })
}
