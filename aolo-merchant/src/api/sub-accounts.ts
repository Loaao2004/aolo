import { request } from './request'
import type { PageResult } from './product-types'

export interface MerchantRole {
  roleKey: string
  roleName: string
}

export interface SubAccount {
  id: number
  merchantId: number
  merchantName: string
  username: string
  roleKey: string
  status: string
  createTime: string
}

export interface SubAccountCreatePayload {
  username: string
  password: string
  roleKey: string
}

export function listSubAccounts(pageNum = 1, pageSize = 20) {
  return request<PageResult<SubAccount>>({
    url: '/merchant/sub-accounts',
    method: 'get',
    params: { pageNum, pageSize },
  })
}

export function getMerchantRoles() {
  return request<MerchantRole[]>({ url: '/merchant/roles', method: 'get' })
}

export function createSubAccount(payload: SubAccountCreatePayload) {
  return request<number>({ url: '/merchant/sub-accounts', method: 'post', data: payload })
}

export function updateSubAccountStatus(id: number, status: 'NORMAL' | 'DISABLED') {
  return request<void>({ url: `/merchant/sub-accounts/${id}/status`, method: 'put', data: { status } })
}

export function resetSubAccountPassword(id: number, newPassword: string) {
  return request<void>({ url: `/merchant/sub-accounts/${id}/reset-password`, method: 'put', data: { newPassword } })
}

export const SUB_ACCOUNT_STATUS: Record<string, string> = {
  NORMAL: '已启用',
  DISABLED: '已禁用',
}

export function roleLabel(roleKey: string) {
  return { MERCHANT_ADMIN: '商家管理员', MERCHANT_MANAGER: '商家经理', MERCHANT_STAFF: '商家员工' }[roleKey] || roleKey
}
