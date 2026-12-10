import { request } from './request'

export interface MemberCoupon {
  memberCouponId: number
  memberCouponNo: string
  couponNo: string
  name: string
  type: string
  scope?: string
  storeId?: number | null
  thresholdAmount: number
  discountAmount: number
  status: string
  usable: boolean
  receiveTime?: string | null
  useTime?: string | null
  orderMainId?: number | null
  actualDiscountAmount?: number | null
  startTime?: string | null
  endTime?: string | null
  description?: string | null
}

export interface AvailableCoupon {
  couponNo: string
  name: string
  type: string
  scope: string
  storeId?: number | null
  thresholdAmount: number
  discountAmount: number
  totalQuantity: number
  claimedQuantity: number
  usedCount?: number | null
  discountTotal?: number | null
  perMemberLimit: number
  startTime: string
  endTime: string
  status: string
  description?: string | null
  createTime?: string | null
  updateTime?: string | null
  claimed: boolean
  canClaim: boolean
}

export const COUPON_STATUS: Record<string, string> = {
  UNUSED: '未使用',
  USED: '已使用',
  EXPIRED: '已过期',
  DRAFT: '草稿',
  ACTIVE: '进行中',
  DISABLED: '已停用',
}

export function couponStatusTone(status: string): string {
  if (status === 'UNUSED' || status === 'ACTIVE') return 'ok'
  if (status === 'USED') return 'info'
  if (status === 'DRAFT') return 'warn'
  return 'bad'
}

export function listAvailableCoupons() {
  return request<AvailableCoupon[]>({ url: '/member/coupons/available', method: 'get' })
}

export function claimCoupon(couponNo: string) {
  return request<{ memberCouponNo: string }>({
    url: `/member/coupons/${couponNo}/claim`,
    method: 'post',
  })
}

export function listMyCoupons(status?: string) {
  return request<MemberCoupon[]>({
    url: '/member/coupons',
    method: 'get',
    params: status ? { status } : undefined,
  })
}

export function listUsableCoupons(amount: number, storeAmounts?: string) {
  return request<MemberCoupon[]>({
    url: '/member/coupons/usable',
    method: 'get',
    params: storeAmounts ? { amount, storeAmounts } : { amount },
  })
}
