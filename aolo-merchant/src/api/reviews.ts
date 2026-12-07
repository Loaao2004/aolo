import { request } from './request'
import type { PageResult } from './product-types'

export interface MerchantReview {
  id: number
  rating: number
  content: string
  images: string[]
  anonymous: boolean
  memberName?: string
  merchantReply?: string | null
  replyTime?: string | null
  createTime: string
  productId: number
  productName: string
  productImage?: string | null
  skuSpec?: string | null
  orderNo?: string
  subOrderNo?: string
}

export function listMerchantReviews(params: { pageNum?: number; pageSize?: number } = {}) {
  return request<PageResult<MerchantReview>>({ url: '/merchant/reviews', method: 'get', params })
}

export function replyReview(reviewId: number, reply: string) {
  return request<void>({ url: `/merchant/reviews/${reviewId}/reply`, method: 'post', data: { reply } })
}
