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

// ==================== 运行总览 ====================

export interface AgentToolStat {
  toolName: string
  count: number
}

export interface AgentRagStat {
  title: string
  count: number
}

export interface AgentWaitingItem {
  conversationNo: string
  userType: string
  buyerId?: number | null
  guestId?: string | null
  title: string
  handoffRequestedAt?: string | null
  updatedAt?: string | null
}

export interface AgentOverview {
  providerCount: number
  enabledProviderCount: number
  providers: AgentProvider[]
  conversationTotal: number
  conversationsToday: number
  messageTotal: number
  messagesToday: number
  waitingCount: number
  waitingConversations: AgentWaitingItem[]
  assistantCount: number
  avgLatencyMs?: number | null
  promptTokens: number
  completionTokens: number
  toolCallCount: number
  toolStats: AgentToolStat[]
  ragReplyCount: number
  ragSourceStats: AgentRagStat[]
  kbDocumentCount: number
  kbChunkCount: number
  mcpEnabled: boolean
  ragEnabled: boolean
  toolCount: number
  ragTopK: number
  ragMinScore: number
  recentConversations: PlatformConversationItem[]
}

export function getAgentOverview() {
  return request<AgentOverview>({ url: '/platform/agent/overview', method: 'get' })
}

// ==================== 知识库 ====================

export interface KbDocument {
  id: number
  sourceKey: string
  title: string
  category: string
  chunkCount: number
  updatedAt?: string | null
}

export interface KbDocumentList {
  documents: KbDocument[]
  totalDocuments: number
  totalChunks: number
}

export interface KbChunk {
  id: number
  documentId: number
  chunkIndex: number
  title: string
  content: string
  charCount: number
}

export interface KbSearchHit {
  title: string
  score: number
  content: string
}

export interface KbSearchResult {
  query: string
  terms: string[]
  topK: number
  minScore: number
  hits: KbSearchHit[]
}

export function listKbDocuments() {
  return request<KbDocumentList>({ url: '/platform/agent/kb/documents', method: 'get' })
}

export function listKbChunks(id: number) {
  return request<KbChunk[]>({ url: `/platform/agent/kb/documents/${id}/chunks`, method: 'get' })
}

export function searchKb(query: string) {
  return request<KbSearchResult>({ url: '/platform/agent/kb/search', method: 'post', data: { query } })
}
