import { request } from './request'
import type { LoginResult, MerchantUser } from './types'

export function login(data: { username: string; password: string }) {
  return request<LoginResult>({ url: '/merchant/auth/login', method: 'post', data })
}

export function logout() {
  return request<void>({ url: '/merchant/auth/logout', method: 'post' })
}

export function getProfile() {
  return request<MerchantUser>({ url: '/merchant/profile', method: 'get' })
}

export function changePassword(data: { oldPassword: string; newPassword: string }) {
  return request<void>({ url: '/merchant/password', method: 'put', data })
}
