import { request } from './request'

export interface OpsDashboard {
  key: string
  title: string
  uid: string
  path: string
}

export interface OpsStatus {
  monitoringEnabled: boolean
  grafanaReachable: boolean
  prometheusReachable: boolean
  message: string
  dashboards: OpsDashboard[]
}

export interface OpsAlert {
  name: string
  state: string
  stateLabel: string
  severity: string
  severityLabel: string
  summary: string
  activeAt: string
}

export interface OpsAlerts {
  monitoringEnabled: boolean
  message: string
  alerts: OpsAlert[]
  totalRules: number
}

export interface OpsTicket {
  expiresInSeconds: number
}

/** 运维监管：监控服务状态与可嵌入看板（仅超级管理员） */
export function getOpsStatus() {
  return request<OpsStatus>({ url: '/platform/ops/status', method: 'get' })
}

/** 运维监管：Grafana 统一告警当前活动告警（仅超级管理员） */
export function getOpsAlerts() {
  return request<OpsAlerts>({ url: '/platform/ops/alerts', method: 'get' })
}

/** 运维监管：签发内嵌看板的短期 HttpOnly 票据 Cookie（仅超级管理员） */
export function createOpsTicket() {
  return request<OpsTicket>({ url: '/platform/ops/embed-ticket', method: 'post' })
}

/** 运维监管：退出登录时吊销内嵌票据并清除 Cookie */
export function revokeOpsTicket() {
  return request<void>({ url: '/platform/ops/embed-ticket', method: 'delete' })
}
