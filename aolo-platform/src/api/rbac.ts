import { request } from './request'
import type { PageResult, PlatformMenu } from './types'

export type { PlatformMenu }

export interface PlatformRole {
  id: number
  roleKey: string
  roleName: string
  description: string
  builtIn: boolean
  status: string
  menuIds: number[]
  createTime: string
}

export interface PlatformAccount {
  id: number
  username: string
  roleKey: string
  roleName: string
  status: string
  createTime: string
}

export interface AuditLog {
  id: number
  userId: number
  username: string
  roleKey: string
  method: string
  path: string
  action: string
  requestBody: string
  statusCode: number
  errorMsg: string | null
  ip: string
  durationMs: number
  createTime: string
}

export interface RolePayload {
  roleKey?: string
  roleName: string
  description?: string
  status?: string
}

export interface AccountQuery {
  keyword?: string
  status?: string
  pageNum: number
  pageSize: number
}

export interface AuditLogQuery {
  keyword?: string
  pageNum: number
  pageSize: number
}

export function myMenus() {
  return request<PlatformMenu[]>({ url: '/platform/rbac/menus/mine' })
}

export function listMenus() {
  return request<PlatformMenu[]>({ url: '/platform/rbac/menus' })
}

export function listRoles() {
  return request<PlatformRole[]>({ url: '/platform/rbac/roles' })
}

export function createRole(data: RolePayload) {
  return request<number>({ url: '/platform/rbac/roles', method: 'post', data })
}

export function updateRole(id: number, data: RolePayload) {
  return request<void>({ url: `/platform/rbac/roles/${id}`, method: 'put', data })
}

export function deleteRole(id: number) {
  return request<void>({ url: `/platform/rbac/roles/${id}`, method: 'delete' })
}

export function updateRoleMenus(id: number, menuIds: number[]) {
  return request<void>({ url: `/platform/rbac/roles/${id}/menus`, method: 'put', data: { menuIds } })
}

export function listAccounts(params: AccountQuery) {
  return request<PageResult<PlatformAccount>>({ url: '/platform/accounts', params })
}

export interface AccountCreatePayload {
  username: string
  password: string
  roleKey: string
}

export function createAccount(data: AccountCreatePayload) {
  return request<number>({ url: '/platform/accounts', method: 'post', data })
}

export function updateAccountStatus(id: number, status: 'NORMAL' | 'DISABLED') {
  return request<void>({ url: `/platform/accounts/${id}/status`, method: 'put', data: { status } })
}

export function updateAccountRole(id: number, roleKey: string) {
  return request<void>({ url: `/platform/accounts/${id}/role`, method: 'put', data: { roleKey } })
}

export function resetAccountPassword(id: number, newPassword: string) {
  return request<void>({ url: `/platform/accounts/${id}/password`, method: 'put', data: { newPassword } })
}

export function listAuditLogs(params: AuditLogQuery) {
  return request<PageResult<AuditLog>>({ url: '/platform/audit-logs', params })
}

export const ACCOUNT_STATUS: Record<string, string> = {
  NORMAL: '已启用',
  DISABLED: '已禁用',
}

export const ROLE_STATUS: Record<string, string> = {
  ENABLED: '已启用',
  DISABLED: '已停用',
}
