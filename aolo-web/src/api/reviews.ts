import { request } from './request'
import type { PageResult } from './types'

export interface Review {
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

export interface PendingReview {
  orderItemId: number
  mainOrderId: number
  subOrderId: number
  orderNo: string
  subOrderNo: string
  productId: number
  productName: string
  productImage?: string | null
  skuSpec?: string | null
  price: number
  quantity: number
  receiveTime?: string | null
}

export interface FavoriteItem {
  productId: number
  productName: string
  mainImage?: string | null
  minPrice?: number | null
  saleStatus?: string | null
  createTime: string
}

export interface ProductReviewPage {
  averageRating: number
  reviewCount: number
  reviews: PageResult<Review>
}

export interface CreateReviewPayload {
  orderItemId: number
  rating: number
  content: string
  images?: string[]
  anonymous?: boolean
}

export function createReview(payload: CreateReviewPayload) {
  return request<{ reviewId: number }>({ url: '/member/reviews', method: 'post', data: payload })
}

export function listMyReviews(params: { pageNum?: number; pageSize?: number } = {}) {
  return request<PageResult<Review>>({ url: '/member/reviews', method: 'get', params })
}

export function listPendingReviews() {
  return request<PendingReview[]>({ url: '/member/reviews/pending', method: 'get' })
}

export function getProductReviews(productId: number, params: { pageNum?: number; pageSize?: number } = {}) {
  return request<ProductReviewPage>({ url: `/public/products/${productId}/reviews`, method: 'get', params })
}

export function listFavorites() {
  return request<FavoriteItem[]>({ url: '/member/favorites', method: 'get' })
}

export function toggleFavorite(productId: number) {
  return request<{ favorited: boolean; favoriteCount: number }>({
    url: `/member/favorites/${productId}`,
    method: 'post',
  })
}

export function getFavoriteStatus(productId: number) {
  return request<{ favorited: boolean; favoriteCount: number }>({
    url: `/member/favorites/${productId}/status`,
    method: 'get',
  })
}
