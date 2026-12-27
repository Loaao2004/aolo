import { getToken } from '@/utils/token'

export interface AgentLink {
  label: string
  url: string
}

export interface AgentConversation {
  conversationNo: string
  title: string
  status: string
  humanAgentName?: string | null
}

export interface AgentRagSource {
  title: string
  score?: number
}

export interface AgentHistoryMessage {
  id: number
  role: string
  content: string
  createdAt?: string
  links?: AgentLink[]
  sources?: AgentRagSource[]
  feedback?: number | null
  feedbackReason?: string | null
  operatorName?: string | null
}

export interface AgentFeedbackResult {
  messageId: number
  feedback: number | null
  feedbackReason?: string | null
}

export interface AgentConversationItem {
  conversationNo: string
  title: string
  status: string
  messageCount: number
  updatedAt?: string | null
}

export interface AgentHistory {
  conversation: AgentConversation
  messages: AgentHistoryMessage[]
}

/** 增量更新（人工接待期间轮询）：会话最新状态 + afterId 之后的新消息。 */
export interface AgentUpdates {
  conversation: AgentConversation
  messages: AgentHistoryMessage[]
}

export interface AgentError extends Error {
  code?: number
}

const GUEST_KEY = 'aolo_agent_guest_id'

export function getGuestId(): string {
  let id = localStorage.getItem(GUEST_KEY)
  if (!id || !/^[A-Za-z0-9-]{8,64}$/.test(id)) {
    id = typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function'
      ? crypto.randomUUID()
      : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 12)}`
    localStorage.setItem(GUEST_KEY, id)
  }
  return id
}

function buildHeaders(json = false): Record<string, string> {
  const headers: Record<string, string> = { 'X-Guest-Id': getGuestId() }
  const token = getToken()
  if (token) headers.Authorization = `Bearer ${token}`
  if (json) headers['Content-Type'] = 'application/json'
  return headers
}

function makeError(message: string, code?: number): AgentError {
  const error = new Error(message || '请求失败') as AgentError
  error.code = code
  return error
}

async function apiJson<T>(method: string, url: string, body?: unknown): Promise<T> {
  const response = await fetch(url, {
    method,
    headers: buildHeaders(body !== undefined),
    body: body === undefined ? undefined : JSON.stringify(body),
  })
  const payload = await response.json().catch(() => null)
  if (!response.ok) {
    throw makeError(payload?.msg || `请求失败（${response.status}）`, payload?.code ?? response.status)
  }
  if (!payload || payload.code !== 200) {
    throw makeError(payload?.msg || '请求失败', payload?.code)
  }
  return payload.data as T
}

export function createConversation(): Promise<AgentConversation> {
  return apiJson<AgentConversation>('POST', '/api/agent/conversations')
}

/** 当前买家 / 游客自己的历史会话列表（按最近更新倒序）。 */
export function listConversations(): Promise<AgentConversationItem[]> {
  return apiJson<AgentConversationItem[]>('GET', '/api/agent/conversations')
}

export function fetchHistory(conversationNo: string): Promise<AgentHistory> {
  return apiJson<AgentHistory>('GET', `/api/agent/conversations/${encodeURIComponent(conversationNo)}/messages`)
}

/** 增量拉取会话状态与新消息（用于人工接待/等待接入时轮询人工客服回复）。 */
export function fetchUpdates(conversationNo: string, afterId: number): Promise<AgentUpdates> {
  return apiJson<AgentUpdates>(
    'GET',
    `/api/agent/conversations/${encodeURIComponent(conversationNo)}/updates?afterId=${Math.max(0, Math.floor(afterId))}`,
  )
}

export function handoffConversation(conversationNo: string): Promise<AgentConversation> {
  return apiJson<AgentConversation>('POST', `/api/agent/conversations/${encodeURIComponent(conversationNo)}/handoff`)
}

export function resumeConversation(conversationNo: string): Promise<AgentConversation> {
  return apiJson<AgentConversation>('POST', `/api/agent/conversations/${encodeURIComponent(conversationNo)}/resume`)
}

/** 对某条智能客服回答反馈：1 有用 / -1 没用 / 0 取消反馈；点踩时可附带原因编码。 */
export function sendFeedback(
  conversationNo: string,
  messageId: number,
  value: 1 | -1 | 0,
  reason?: string,
): Promise<AgentFeedbackResult> {
  return apiJson<AgentFeedbackResult>(
    'POST',
    `/api/agent/conversations/${encodeURIComponent(conversationNo)}/messages/${messageId}/feedback`,
    reason ? { value, reason } : { value },
  )
}

export type AgentStreamHandler = (event: string, data: Record<string, any>) => void

/**
 * 发送消息并解析 SSE 流（start / tool / delta / action / done / error）。
 * 首次事件前的业务错误会以 JSON 返回并抛出带 code 的 Error。
 */
export async function sendMessageStream(conversationNo: string, content: string, onEvent: AgentStreamHandler): Promise<void> {
  const response = await fetch(`/api/agent/conversations/${encodeURIComponent(conversationNo)}/messages`, {
    method: 'POST',
    headers: buildHeaders(true),
    body: JSON.stringify({ content }),
  })
  const contentType = response.headers.get('content-type') || ''
  if (!response.ok || contentType.includes('application/json')) {
    const payload = await response.json().catch(() => null)
    throw makeError(payload?.msg || `请求失败（${response.status}）`, payload?.code ?? response.status)
  }
  if (!response.body) {
    throw makeError('当前浏览器不支持流式响应', 500)
  }
  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''
  while (true) {
    const { done, value } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true })
    buffer = buffer.replace(/\r\n/g, '\n')
    let boundary = buffer.indexOf('\n\n')
    while (boundary >= 0) {
      const block = buffer.slice(0, boundary)
      buffer = buffer.slice(boundary + 2)
      dispatchSseBlock(block, onEvent)
      boundary = buffer.indexOf('\n\n')
    }
  }
  if (buffer.trim()) {
    dispatchSseBlock(buffer, onEvent)
  }
}

function dispatchSseBlock(block: string, onEvent: AgentStreamHandler): void {
  let event = 'message'
  const dataLines: string[] = []
  for (const line of block.split('\n')) {
    if (line.startsWith('event:')) event = line.slice(6).trim()
    else if (line.startsWith('data:')) dataLines.push(line.slice(5).trim())
  }
  if (!dataLines.length) return
  let data: Record<string, any> = {}
  try {
    data = JSON.parse(dataLines.join('\n'))
  } catch {
    data = { text: dataLines.join('\n') }
  }
  onEvent(event, data)
}
