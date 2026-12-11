import { request } from './request'
import type { LoginResult, MemberUser } from './types'

export interface RegisterPayload {
  username: string
  password: string
  confirmPassword: string
  nickname?: string
  phone?: string
}

export function login(username: string, password: string) {
  return request<LoginResult>({
    url: '/member/auth/login',
    method: 'post',
    data: { username, password },
  })
}

export function register(data: RegisterPayload) {
  return request<MemberUser>({ url: '/member/auth/register', method: 'post', data })
}

export function logout() {
  return request<void>({ url: '/member/auth/logout', method: 'post' })
}
