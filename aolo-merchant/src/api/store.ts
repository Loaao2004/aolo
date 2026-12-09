import { request } from './request'
import type { ApplyPayload, ApplyResult, StoreInfo } from './types'

export function applyMerchant(data: ApplyPayload) {
  return request<ApplyResult>({ url: '/public/merchant/apply', method: 'post', data })
}

export function getStore() {
  return request<StoreInfo | null>({ url: '/merchant/store', method: 'get' })
}

export function createStore(data: { storeName: string; logo?: string; description?: string }) {
  return request<StoreInfo>({ url: '/merchant/store', method: 'post', data })
}

export function updateStore(data: {
  storeName?: string
  logo?: string
  description?: string
  status?: string
  shippingFee?: number
  freeShippingThreshold?: number
}) {
  return request<StoreInfo>({ url: '/merchant/store', method: 'put', data })
}
