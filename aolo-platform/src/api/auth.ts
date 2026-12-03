import { request } from './request'
import type { PlatformLoginResult, PlatformUser } from './types'

export interface LoginPayload {
  username: string
  password: string
}

export function login(data: LoginPayload) {
  return request<PlatformLoginResult>({ url: '/platform/auth/login', method: 'post', data })
}

export function logout() {
  return request<void>({ url: '/platform/auth/logout', method: 'post' })
}

export function getProfile() {
  return request<PlatformUser>({ url: '/platform/profile' })
}

export interface ChangePasswordPayload {
  oldPassword: string
  newPassword: string
}

export function changePassword(data: ChangePasswordPayload) {
  return request<void>({ url: '/platform/password', method: 'put', data })
}
