import { request } from './request'
import type { Address, AddressForm, Cart, CheckoutPreview, MemberUser, Order, OrderDetail, PageResult, PaymentCreateResult, PaymentInfo, PaymentStatus } from './types'

// ---------- 个人资料 ----------
export function uploadAvatar(file: File) {
  const data = new FormData()
  data.append('file', file)
  return request<{ url: string; objectKey?: string; storageType?: string }>({
    url: '/member/files/upload',
    method: 'post',
    data,
  })
}

export function getProfile() {
  return request<MemberUser>({ url: '/member/profile', method: 'get' })
}

export function updateProfile(data: Partial<Pick<MemberUser, 'nickname' | 'phone' | 'avatar'>>) {
  return request<MemberUser>({ url: '/member/profile', method: 'put', data })
}

export function changePassword(oldPassword: string, newPassword: string) {
  return request<void>({
    url: '/member/password',
    method: 'put',
    data: { oldPassword, newPassword },
  })
}

// ---------- 购物车 ----------
export function getCart() {
  return request<Cart>({ url: '/member/cart', method: 'get' })
}

export function getCartCount() {
  return request<{ itemCount: number; totalQuantity: number }>({ url: '/member/cart/count', method: 'get' })
}

export function addCartItem(data: { productId: number; skuId: number; quantity: number }) {
  return request<{ cartItemId: number }>({ url: '/member/cart/items', method: 'post', data })
}

export function updateCartItem(id: number, data: { quantity?: number; checked?: boolean }) {
  return request<void>({ url: `/member/cart/items/${id}`, method: 'put', data })
}

export function removeCartItem(id: number) {
  return request<void>({ url: `/member/cart/items/${id}`, method: 'delete' })
}

export function checkCartAll(checked: boolean) {
  return request<void>({ url: '/member/cart/checked', method: 'put', data: { checked } })
}

export function removeInvalidCartItems() {
  return request<{ removed: number }>({ url: '/member/cart/invalid', method: 'delete' })
}

// ---------- 地址 ----------
export function listAddresses() {
  return request<Address[]>({ url: '/member/addresses', method: 'get' })
}

export function createAddress(data: AddressForm) {
  return request<Address>({ url: '/member/addresses', method: 'post', data })
}

export function updateAddress(id: number, data: AddressForm) {
  return request<Address>({ url: `/member/addresses/${id}`, method: 'put', data })
}

export function removeAddress(id: number) {
  return request<void>({ url: `/member/addresses/${id}`, method: 'delete' })
}

export function setDefaultAddress(id: number) {
  return request<void>({ url: `/member/addresses/${id}/default`, method: 'put' })
}

// ---------- 结算 / 订单 ----------
export function checkoutPreview(params?: { memberCouponId?: number }) {
  return request<CheckoutPreview>({ url: '/member/checkout/preview', method: 'get', params })
}

export function createOrder(data: { requestId: string; addressId?: number; remark?: string; memberCouponId?: number }) {
  return request<{ orderNo: string; payAmount: number }>({ url: '/member/orders', method: 'post', data })
}

export function listOrders(params: { status?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<Order>>({ url: '/member/orders', method: 'get', params })
}

export function getOrder(orderNo: string) {
  return request<OrderDetail>({ url: `/member/orders/${orderNo}`, method: 'get' })
}

export function payOrder(orderNo: string, channel?: string) {
  return request<PaymentInfo>({
    url: `/member/orders/${orderNo}/pay`,
    method: 'post',
    data: channel ? { channel } : {},
  })
}

export function cancelOrder(orderNo: string) {
  return request<void>({ url: `/member/orders/${orderNo}/cancel`, method: 'post' })
}

export function confirmSubOrder(orderNo: string, subOrderNo: string) {
  return request<void>({
    url: `/member/orders/${orderNo}/subs/${subOrderNo}/confirm`,
    method: 'post',
  })
}

export function getPayment(orderNo: string) {
  return request<PaymentInfo>({ url: `/member/payments/${orderNo}`, method: 'get' })
}

export function createPayment(orderNo: string, channel: string) {
  return request<PaymentCreateResult>({
    url: `/member/payments/${orderNo}/create`,
    method: 'post',
    data: { channel },
  })
}

export function getPaymentStatus(orderNo: string) {
  return request<PaymentStatus>({ url: `/member/payments/${orderNo}/status`, method: 'get' })
}
