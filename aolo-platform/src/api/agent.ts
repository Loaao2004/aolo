import { request } from './request'
import type { PageResult } from './types'

export interface AgentProvider {
  id: number
  name: string
  baseUrl: string
  model: string
  apiKeyMask: string
  weight: number
  timeoutMs: number
  enabled: boolean
  sortOrder: number
  updatedAt?: string | null
}

export interface AgentProviderPayload {
  name: string
  baseUrl: string
  model: string
  apiKey?: string
  weight: number
  timeoutMs: number
  enabled: boolean
  sortOrder: number
}

export interface AgentTestResult {
  ok: boolean
  latencyMs: number
  message: string
}

export interface PlatformConversationItem {
  conversationNo: string
  userType: string
  buyerId?: number | null
  guestId?: string | null
  title: string
  status: string
  handoffRequestedAt?: string | null
  messageCount: number
  lastProviderName?: string | null
  updatedAt?: string | null
}

export interface PlatformMessage {
  id: number
  role: string
  content?: string | null
  toolName?: string | null
  toolArgs?: string | null
  toolResult?: string | null
  providerName?: string | null
  model?: string | null
  latencyMs?: number | null
  status?: string | null
  createdAt?: string | null
  links?: { label: string; url: string }[] | null
  sources?: { title: string; score?: number }[] | null
}

export interface PlatformConversationDetail {
  conversation: PlatformConversationItem
  messages: PlatformMessage[]
}

export function listProviders() {
  return request<AgentProvider[]>({ url: '/platform/agent/providers', method: 'get' })
}

export function createProvider(data: AgentProviderPayload) {
  return request<AgentProvider>({ url: '/platform/agent/providers', method: 'post', data })
}

export function updateProvider(id: number, data: AgentProviderPayload) {
  return request<AgentProvider>({ url: `/platform/agent/providers/${id}`, method: 'put', data })
}

export function toggleProvider(id: number) {
  return request<AgentProvider>({ url: `/platform/agent/providers/${id}/toggle`, method: 'post' })
}

export function deleteProvider(id: number) {
  return request<void>({ url: `/platform/agent/providers/${id}`, method: 'delete' })
}

export function testProvider(id: number) {
  return request<AgentTestResult>({ url: `/platform/agent/providers/${id}/test`, method: 'post' })
}

export function listConversations(params: { status?: string; keyword?: string; pageNum?: number; pageSize?: number }) {
  return request<PageResult<PlatformConversationItem>>({
    url: '/platform/agent/conversations',
    method: 'get',
    params,
  })
}

export function getConversationDetail(conversationNo: string) {
  return request<PlatformConversationDetail>({
    url: `/platform/agent/conversations/${encodeURIComponent(conversationNo)}`,
    method: 'get',
  })
}
