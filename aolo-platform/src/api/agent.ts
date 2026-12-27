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
  humanAgentName?: string | null
  humanStartedAt?: string | null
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
  feedback?: number | null
  feedbackReason?: string | null
  operatorName?: string | null
}

export interface PlatformConversationDetail {
  conversation: PlatformConversationItem
  messages: PlatformMessage[]
  summary?: string | null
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

/** 人工坐席开始接待：待人工会话转为“人工接待中”。 */
export function acceptHumanConversation(conversationNo: string, operatorName?: string) {
  return request<PlatformConversationDetail>({
    url: `/platform/agent/conversations/${encodeURIComponent(conversationNo)}/human/accept`,
    method: 'post',
    data: { operatorName },
  })
}

/** 人工坐席回复：待人工会话自动接入后回复，人工接待中直接回复。 */
export function replyHumanConversation(conversationNo: string, content: string, operatorName?: string) {
  return request<PlatformConversationDetail>({
    url: `/platform/agent/conversations/${encodeURIComponent(conversationNo)}/human/messages`,
    method: 'post',
    data: { content, operatorName },
  })
}

/** 人工坐席结束接待（或取消待人工）：会话恢复智能客服。 */
export function endHumanConversation(conversationNo: string, operatorName?: string) {
  return request<PlatformConversationDetail>({
    url: `/platform/agent/conversations/${encodeURIComponent(conversationNo)}/human/end`,
    method: 'post',
    data: { operatorName },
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
  status?: string | null
  humanAgentName?: string | null
}

export interface AgentRagMissStat {
  query: string
  count: number
  lastAt?: string | null
}

export interface AgentNegativeFeedback {
  messageId: number
  conversationNo: string
  conversationTitle?: string | null
  question?: string | null
  answer?: string | null
  providerName?: string | null
  createdAt?: string | null
  feedbackReason?: string | null
  feedbackReasonLabel?: string | null
}

export interface AgentFeedbackReasonStat {
  reason: string
  label: string
  count: number
}

export interface AgentProviderHealth {
  providerId: number
  name: string
  model: string
  enabled: boolean
  weight: number
  successCount: number
  failureCount: number
  avgLatencyMs: number
  consecutiveFailures: number
  breakerOpen: boolean
  cooldownRemainingMs: number
  lastError?: string | null
  lastErrorAt?: string | null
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
  feedbackUp: number
  feedbackDown: number
  feedbackRate?: number | null
  negativeFeedbacks: AgentNegativeFeedback[]
  ragMissCount: number
  ragMissTop: AgentRagMissStat[]
  providerHealth: AgentProviderHealth[]
  providerFailureThreshold: number
  providerCooldownSeconds: number
  feedbackReasonStats: AgentFeedbackReasonStat[]
  servingCount: number
}

export function getAgentOverview() {
  return request<AgentOverview>({ url: '/platform/agent/overview', method: 'get' })
}

export interface AgentTrendPoint {
  date: string
  label: string
  conversations: number
  messages: number
  assistantReplies: number
  toolCalls: number
  tokens: number
}

export interface AgentTrend {
  days: number
  points: AgentTrendPoint[]
}

export function getAgentTrend(days = 7) {
  return request<AgentTrend>({ url: '/platform/agent/overview/trend', method: 'get', params: { days } })
}

// ==================== 知识库 ====================

export interface KbDocument {
  id: number
  sourceKey: string
  title: string
  category: string
  sourceType: 'BUILTIN' | 'CUSTOM' | string
  manualEdited: boolean
  chunkCount: number
  updatedAt?: string | null
}

export interface KbDocumentList {
  documents: KbDocument[]
  totalDocuments: number
  totalChunks: number
}

export interface KbDocumentDetail {
  id: number
  sourceKey: string
  title: string
  category: string
  sourceType: 'BUILTIN' | 'CUSTOM' | string
  manualEdited: boolean
  chunkCount: number
  updatedAt?: string | null
  content: string
}

export interface KbDocumentPayload {
  title: string
  category: string
  content: string
}

export interface KbReindexResult {
  updatedDocuments: number
  removedDocuments: number
  skippedManual: number
  totalDocuments: number
  totalChunks: number
  reindexedAt: string
}

export interface KbEvalHit {
  sourceKey: string
  title: string
  score: number
}

export interface KbEvalItem {
  query: string
  expected?: string | null
  expectedTitle?: string | null
  negative: boolean
  passed: boolean
  terms: string[]
  hits: KbEvalHit[]
}

export interface KbEvalResult {
  cases: number
  positiveCases: number
  negativeCases: number
  positiveHits: number
  recallAt3: number
  mrrAt3: number
  negativeFalsePositives: number
  topK: number
  minScore: number
  evaluatedAt: string
  items: KbEvalItem[]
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

export function getKbDocument(id: number) {
  return request<KbDocumentDetail>({ url: `/platform/agent/kb/documents/${id}`, method: 'get' })
}

export function createKbDocument(data: KbDocumentPayload) {
  return request<KbDocumentDetail>({ url: '/platform/agent/kb/documents', method: 'post', data })
}

export function updateKbDocument(id: number, data: KbDocumentPayload) {
  return request<KbDocumentDetail>({ url: `/platform/agent/kb/documents/${id}`, method: 'put', data })
}

export function resetKbDocument(id: number) {
  return request<KbDocumentDetail>({ url: `/platform/agent/kb/documents/${id}/reset`, method: 'post' })
}

export function deleteKbDocument(id: number) {
  return request<void>({ url: `/platform/agent/kb/documents/${id}`, method: 'delete' })
}

export function reindexKb() {
  return request<KbReindexResult>({ url: '/platform/agent/kb/reindex', method: 'post' })
}

export function runKbEval() {
  return request<KbEvalResult>({ url: '/platform/agent/kb/eval', method: 'get' })
}
