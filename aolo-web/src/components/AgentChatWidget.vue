<script setup lang="ts">
import { computed, nextTick, onMounted, onUnmounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { useAuthStore } from '@/stores/auth'
import Icon from '@/components/Icon.vue'
import {
  createConversation,
  fetchHistory,
  fetchUpdates,
  getGuestId,
  handoffConversation,
  listConversations,
  resumeConversation,
  sendFeedback,
  sendMessageStream,
  type AgentConversation,
  type AgentConversationItem,
  type AgentError,
  type AgentHistoryMessage,
  type AgentLink,
  type AgentRagSource,
} from '@/api/agent'

interface ChatMessage {
  id?: number
  role: 'USER' | 'ASSISTANT' | 'SYSTEM' | 'HUMAN'
  content: string
  links?: AgentLink[]
  sources?: AgentRagSource[]
  feedback?: number | null
  feedbackReason?: string | null
  operatorName?: string | null
  pending?: boolean
}

/** 点踩原因：与后端 FeedbackReasons 枚举一致。 */
const NEGATIVE_REASONS = [
  { code: 'WRONG_INTENT', label: '答非所问' },
  { code: 'INACCURATE', label: '信息不准' },
  { code: 'NOT_FOUND', label: '没查到' },
  { code: 'OTHER', label: '其他' },
]

function reasonLabel(code?: string | null): string {
  if (!code) return ''
  return NEGATIVE_REASONS.find((r) => r.code === code)?.label || code
}

const router = useRouter()
const route = useRoute()
const auth = useAuthStore()

const open = ref(false)
const loadingHistory = ref(false)
const sending = ref(false)
const streaming = ref(false)
const toolStatus = ref('')
const feedbackBusyId = ref<number | null>(null)
const input = ref('')
const errorNote = ref('')
const conversation = ref<AgentConversation | null>(null)
const messages = ref<ChatMessage[]>([])
const bodyRef = ref<HTMLElement | null>(null)
const historyOpen = ref(false)
const historyLoading = ref(false)
const historyList = ref<AgentConversationItem[]>([])

function toChatMessage(m: AgentHistoryMessage): ChatMessage {
  const role: ChatMessage['role'] =
    m.role === 'USER' ? 'USER' : m.role === 'SYSTEM' ? 'SYSTEM' : m.role === 'HUMAN' ? 'HUMAN' : 'ASSISTANT'
  return {
    id: m.id,
    role,
    content: m.content,
    links: Array.isArray(m.links) ? m.links : [],
    sources: Array.isArray(m.sources) ? m.sources : [],
    feedback: m.feedback ?? null,
    feedbackReason: m.feedbackReason ?? null,
    operatorName: m.operatorName ?? null,
  }
}

function toChatMessages(list: AgentHistoryMessage[]): ChatMessage[] {
  return list.map(toChatMessage)
}

/** 快捷问题池：每次展示其中 4 个，可“换一批”轮换，覆盖订单、售后、优惠券、活动、商品推荐与通用帮助。 */
const QUICK_QUESTION_POOL = [
  // 订单与物流
  '我的订单到哪了',
  '帮我查一下最近的订单',
  '我最新一笔订单买了什么',
  '哪些订单还在待发货',
  '我有还没付款的订单吗',
  '帮我看看已完成的订单',
  '怎么查看订单的物流信息',
  '查一下我买的耳机那笔订单',
  // 售后与退款
  '帮我看看最近的售后记录',
  '我的退款进度怎么样了',
  '怎么申请退款或退货',
  '仅退款和退货退款有什么区别',
  '我的售后申请处理到哪一步了',
  '怎么查看我的售后处理进度',
  '我买的商品有问题想退货',
  '售后被拒绝了怎么办',
  // 优惠券与活动
  '我现在有哪些优惠券',
  '有哪些优惠券可以领',
  '帮我查查优惠券的有效期',
  '最近有什么秒杀活动',
  '今天有什么优惠活动',
  '有什么正在进行的限时活动',
  '首页最近有什么活动公告',
  '秒杀活动一般什么时候开始',
  // 商品搜索与推荐
  '推荐 500 元以内的耳机',
  '有没有性价比高的手机推荐',
  '推荐一款适合送人的礼物',
  '帮我找一款降噪耳机',
  '看看最近热卖的商品',
  '200 元以内的蓝牙耳机有哪些',
  '有什么适合夏天的衣服推荐',
  '推荐一款平价护肤品',
  '有没有大容量充电宝推荐',
  '看看最新上架的商品',
  '帮我搜一下机械键盘',
  '有什么适合运动穿的鞋子',
  // 通用与平台规则
  '你能帮我做什么',
  '怎么联系人工客服',
  '转人工客服',
  '购物车里的商品怎么结算',
  '怎么看商品的具体规格和参数',
  '平台规则里售后是怎么规定的',
]

const quickQuestions = ref<string[]>([])

function pickQuickQuestions() {
  const previous = quickQuestions.value.join('|')
  for (let attempt = 0; attempt < 8; attempt += 1) {
    const pool = [...QUICK_QUESTION_POOL]
    for (let i = pool.length - 1; i > 0; i -= 1) {
      const j = Math.floor(Math.random() * (i + 1))
      ;[pool[i], pool[j]] = [pool[j], pool[i]]
    }
    const picked = pool.slice(0, 4)
    if (picked.join('|') !== previous) {
      quickQuestions.value = picked
      return
    }
  }
  quickQuestions.value = [...QUICK_QUESTION_POOL].slice(0, 4)
}

pickQuickQuestions()

const waiting = computed(() => conversation.value?.status === 'WAITING_HUMAN')
const serving = computed(() => conversation.value?.status === 'HUMAN_SERVING')
const humanMode = computed(() => waiting.value || serving.value)

/** 人工等待/接待期间的消息轮询（2 秒一次），用于接收人工客服回复与状态变化 */
const POLL_INTERVAL_MS = 2000
let pollTimer: ReturnType<typeof setInterval> | null = null
let polling = false

function stopPolling() {
  if (pollTimer) {
    clearInterval(pollTimer)
    pollTimer = null
  }
}

function startPolling() {
  stopPolling()
  pollTimer = setInterval(pollUpdates, POLL_INTERVAL_MS)
}

async function pollUpdates() {
  const conv = conversation.value
  if (!conv || polling || sending.value || streaming.value) return
  polling = true
  try {
    const lastId = messages.value.reduce((max, m) => (typeof m.id === 'number' && m.id > max ? m.id : max), 0)
    const res = await fetchUpdates(conv.conversationNo, lastId)
    if (!conversation.value || conversation.value.conversationNo !== conv.conversationNo) return
    conversation.value = res.conversation
    const existing = new Set(messages.value.map((m) => m.id).filter((id): id is number => typeof id === 'number'))
    let appended = false
    for (const raw of res.messages || []) {
      if (!existing.has(raw.id)) {
        messages.value.push(toChatMessage(raw))
        appended = true
      }
    }
    if (appended) scrollToBottom()
  } catch {
    // 轮询失败不打断对话，下次重试
  } finally {
    polling = false
  }
}

watch(
  () => [open.value, conversation.value?.conversationNo, humanMode.value] as const,
  ([isOpen, convNo, inHumanMode]) => {
    if (isOpen && convNo && inHumanMode) {
      if (!pollTimer) startPolling()
    } else {
      stopPolling()
    }
  },
)

function convStorageKey(): string {
  return auth.isLogin ? 'aolo_agent_conv_member' : `aolo_agent_conv_guest_${getGuestId()}`
}

function scrollToBottom() {
  nextTick(() => {
    const el = bodyRef.value
    if (el) el.scrollTop = el.scrollHeight
  })
}

function openWidget() {
  open.value = true
  historyOpen.value = false
  if (!conversation.value && !loadingHistory.value) {
    initConversation()
  } else {
    scrollToBottom()
  }
}

async function initConversation() {
  if (conversation.value) return
  loadingHistory.value = true
  errorNote.value = ''
  try {
    const stored = localStorage.getItem(convStorageKey())
    if (stored) {
      try {
        const history = await fetchHistory(stored)
        conversation.value = history.conversation
        messages.value = toChatMessages(history.messages)
        loadingHistory.value = false
        scrollToBottom()
        return
      } catch (e) {
        const code = (e as AgentError)?.code
        if (code !== 404) {
          // 网络等临时错误：保留会话号，允许用户直接重试发送
          conversation.value = { conversationNo: stored, title: '新对话', status: 'ACTIVE' }
          loadingHistory.value = false
          return
        }
        localStorage.removeItem(convStorageKey())
      }
    }
    await createNewConversation()
  } catch (e) {
    errorNote.value = (e as Error)?.message || '会话创建失败，请稍后再试'
  } finally {
    loadingHistory.value = false
    scrollToBottom()
  }
}

async function createNewConversation() {
  const created = await createConversation()
  conversation.value = created
  localStorage.setItem(convStorageKey(), created.conversationNo)
  messages.value = []
  errorNote.value = ''
  toolStatus.value = ''
  historyOpen.value = false
  pickQuickQuestions()
}

async function refreshHistoryList() {
  historyLoading.value = true
  try {
    historyList.value = await listConversations()
  } catch (e) {
    errorNote.value = (e as Error)?.message || '加载历史会话失败'
  } finally {
    historyLoading.value = false
  }
}

async function toggleHistory() {
  if (sending.value) return
  if (historyOpen.value) {
    historyOpen.value = false
    return
  }
  historyOpen.value = true
  await refreshHistoryList()
}

async function switchConversation(item: AgentConversationItem) {
  if (sending.value) return
  historyOpen.value = false
  if (conversation.value?.conversationNo === item.conversationNo) return
  loadingHistory.value = true
  errorNote.value = ''
  try {
    const history = await fetchHistory(item.conversationNo)
    conversation.value = history.conversation
    messages.value = toChatMessages(history.messages)
    localStorage.setItem(convStorageKey(), item.conversationNo)
    toolStatus.value = ''
  } catch (e) {
    const code = (e as AgentError)?.code
    if (code === 404) {
      errorNote.value = '该会话已失效，请刷新历史列表'
      toggleHistory()
    } else {
      errorNote.value = (e as Error)?.message || '加载会话失败'
    }
  } finally {
    loadingHistory.value = false
    scrollToBottom()
  }
}

async function startNewConversation() {
  if (sending.value) return
  try {
    localStorage.removeItem(convStorageKey())
    conversation.value = null
    messages.value = []
    errorNote.value = ''
    await createNewConversation()
  } catch (e) {
    errorNote.value = (e as Error)?.message || '新建会话失败，请稍后再试'
  }
}

async function reloadHistory() {
  if (!conversation.value) return
  try {
    const history = await fetchHistory(conversation.value.conversationNo)
    conversation.value = history.conversation
    messages.value = toChatMessages(history.messages)
    scrollToBottom()
  } catch (e) {
    errorNote.value = (e as Error)?.message || '刷新会话失败'
  }
}

async function sendMessage(preset?: string) {
  if (sending.value || streaming.value) return
  const content = (preset ?? input.value).trim()
  if (!content) return
  if (content.length > 2000) {
    errorNote.value = '消息内容过长，最多 2000 字'
    return
  }
  sending.value = true
  errorNote.value = ''
  const userMsg = reactive<ChatMessage>({ role: 'USER', content })
  const assistant = reactive<ChatMessage>({ role: 'ASSISTANT', content: '', links: [], pending: true })
  let pushed = false
  try {
    if (!conversation.value) {
      await initConversation()
    }
    if (!conversation.value) {
      throw new Error(errorNote.value || '会话创建失败，请稍后再试')
    }
    const conversationNo = conversation.value.conversationNo
    input.value = ''
    messages.value.push(userMsg)
    messages.value.push(assistant)
    pushed = true
    streaming.value = true
    toolStatus.value = ''
    scrollToBottom()
    await sendMessageStream(conversationNo, content, (event, data) => {
      if (event === 'start') {
        // 记录用户消息 ID，避免人工接待期间轮询增量更新时重复展示这条消息
        if (typeof data?.userMessageId === 'number') userMsg.id = data.userMessageId
      } else if (event === 'tool') {
        toolStatus.value = data?.label || '正在查询…'
        scrollToBottom()
      } else if (event === 'delta') {
        toolStatus.value = ''
        assistant.content += data?.text || ''
        scrollToBottom()
      } else if (event === 'action') {
        assistant.links = Array.isArray(data?.links) ? data.links : []
        scrollToBottom()
      } else if (event === 'done') {
        toolStatus.value = ''
        assistant.pending = false
        if (typeof data?.assistantMessageId === 'number') assistant.id = data.assistantMessageId
        if (data?.status && conversation.value) conversation.value.status = data.status
      } else if (event === 'rag') {
        assistant.sources = Array.isArray(data?.sources) ? data.sources : []
      } else if (event === 'error') {
        toolStatus.value = ''
        assistant.pending = false
        if (data?.display && !assistant.content) {
          assistant.content = data?.message || '智能客服暂时繁忙，请稍后再试'
        } else {
          errorNote.value = data?.message || '回复中断，请稍后再试'
        }
      }
    })
    assistant.pending = false
    if (!assistant.content && !assistant.links?.length && !errorNote.value) {
      assistant.content = '抱歉，没有收到有效回复，请稍后再试。'
    }
  } catch (e) {
    const error = e as AgentError
    if (pushed) {
      messages.value = messages.value.filter((m) => m !== assistant)
    }
    if (error?.code === 404) {
      conversation.value = null
      localStorage.removeItem(convStorageKey())
      messages.value = []
      errorNote.value = '会话已失效，已为您重置，请重新发送消息。'
    } else {
      errorNote.value = error?.message || '发送失败，请稍后再试'
    }
  } finally {
    assistant.pending = false
    streaming.value = false
    sending.value = false
    toolStatus.value = ''
    scrollToBottom()
  }
}

async function requestHandoff() {
  if (sending.value || !conversation.value) return
  sending.value = true
  errorNote.value = ''
  try {
    const updated = await handoffConversation(conversation.value.conversationNo)
    conversation.value = updated
    await reloadHistory()
    if (humanMode.value && !pollTimer) startPolling()
  } catch (e) {
    errorNote.value = (e as Error)?.message || '转人工失败，请稍后再试'
  } finally {
    sending.value = false
  }
}

async function resumeAgent() {
  if (sending.value || !conversation.value) return
  sending.value = true
  errorNote.value = ''
  try {
    const updated = await resumeConversation(conversation.value.conversationNo)
    conversation.value = updated
    await reloadHistory()
  } catch (e) {
    errorNote.value = (e as Error)?.message || '操作失败，请稍后再试'
  } finally {
    sending.value = false
  }
}

async function rateMessage(m: ChatMessage, value: 1 | -1 | 0, reason?: string) {
  if (!conversation.value || !m.id || feedbackBusyId.value != null) return
  feedbackBusyId.value = m.id
  try {
    const res = await sendFeedback(conversation.value.conversationNo, m.id, value, value === -1 ? reason : undefined)
    m.feedback = res.feedback ?? null
    m.feedbackReason = res.feedbackReason ?? null
  } catch (e) {
    errorNote.value = (e as Error)?.message || '反馈提交失败，请稍后再试'
  } finally {
    feedbackBusyId.value = null
  }
}

function onThumbUp(m: ChatMessage) {
  rateMessage(m, m.feedback === 1 ? 0 : 1)
}

function onThumbDown(m: ChatMessage) {
  rateMessage(m, m.feedback === -1 ? 0 : -1)
}

function goLink(url: string) {
  if (!url) return
  open.value = false
  if (url.startsWith('/login')) {
    router.push({ path: '/login', query: { redirect: route.fullPath } })
    return
  }
  try {
    const result = router.push(url)
    if (result && typeof result.catch === 'function') {
      result.catch(() => {
        window.location.assign(url)
      })
    }
  } catch {
    window.location.assign(url)
  }
}

function onLinkClick(event: MouseEvent, url: string) {
  if (event.metaKey || event.ctrlKey || event.shiftKey || event.altKey || event.button !== 0) return
  event.preventDefault()
  goLink(url)
}

function onKeydown(event: Event | KeyboardEvent) {
  const e = event as KeyboardEvent
  if (e.key === 'Enter' && !e.shiftKey && !e.isComposing) {
    e.preventDefault()
    sendMessage()
  }
}

function onEscape(event: KeyboardEvent) {
  if (event.key === 'Escape' && open.value) open.value = false
}

watch(
  () => auth.isLogin,
  async (login, previous) => {
    if (login === previous) return
    conversation.value = null
    messages.value = []
    errorNote.value = ''
    if (open.value) {
      await initConversation()
    }
  },
)

onMounted(() => {
  window.addEventListener('keydown', onEscape)
})

onUnmounted(() => {
  window.removeEventListener('keydown', onEscape)
  stopPolling()
})

defineExpose({ open: openWidget })
</script>

<template>
  <teleport to="body">
    <button class="agent-fab" type="button" aria-label="打开智能客服" @click="openWidget">
      <Icon name="headphones" :size="18" />
      <span>智能客服</span>
    </button>

    <transition name="agent-fade">
      <div v-if="open" class="agent-mask" @click.self="open = false"></div>
    </transition>

    <transition name="agent-slide">
      <aside v-if="open" class="agent-panel" role="dialog" aria-label="Aolo 智能客服">
        <header class="agent-head">
          <div class="agent-title">
            <span class="agent-avatar" :class="{ serving }"><Icon :name="serving ? 'user' : 'headphones'" :size="18" /></span>
            <div class="agent-title-text">
              <b>{{ serving ? '人工客服' : 'Aolo 智能客服' }}</b>
              <span class="agent-status" :class="{ warn: waiting, serving }">
                {{ serving ? `人工接待中${conversation?.humanAgentName ? ` · ${conversation.humanAgentName}` : ''}` : waiting ? '已转接人工，等待接入' : '在线' }}
              </span>
            </div>
          </div>
          <div class="agent-head-actions">
            <button
              class="agent-text-btn"
              :class="{ active: historyOpen }"
              type="button"
              :disabled="sending"
              aria-label="历史会话"
              @click="toggleHistory"
            >历史</button>
            <button class="agent-text-btn" type="button" :disabled="sending" @click="startNewConversation">新对话</button>
            <button v-if="waiting" class="agent-text-btn" type="button" :disabled="sending" @click="resumeAgent">继续智能客服</button>
            <button v-else-if="serving" class="agent-text-btn" type="button" :disabled="sending" @click="resumeAgent">结束人工</button>
            <button v-else class="agent-text-btn" type="button" :disabled="sending" @click="requestHandoff">转人工</button>
            <button class="agent-icon-btn" type="button" aria-label="关闭客服" @click="open = false">
              <Icon name="x" :size="18" />
            </button>
          </div>
        </header>

        <div v-if="historyOpen" class="agent-history" role="region" aria-label="历史会话列表">
          <div class="agent-history-head">
            <span>最近会话</span>
            <button class="agent-refresh" type="button" :disabled="historyLoading" @click="refreshHistoryList">刷新</button>
          </div>
          <div v-if="historyLoading" class="agent-history-empty">加载中…</div>
          <div v-else-if="historyList.length" class="agent-history-list">
            <button
              v-for="item in historyList"
              :key="item.conversationNo"
              type="button"
              class="agent-history-item"
              :class="{ current: item.conversationNo === conversation?.conversationNo }"
              @click="switchConversation(item)"
            >
              <span class="agent-history-title">{{ item.title || '新对话' }}</span>
              <span class="agent-history-meta">
                <span v-if="item.status === 'WAITING_HUMAN'" class="agent-history-wait">待人工</span>
                <span v-else-if="item.status === 'HUMAN_SERVING'" class="agent-history-wait serving">人工接待中</span>
                {{ item.messageCount }} 条 · {{ item.updatedAt || '' }}
              </span>
            </button>
          </div>
          <div v-else class="agent-history-empty">暂无历史会话</div>
        </div>

        <div ref="bodyRef" class="agent-body">
          <div v-if="loadingHistory" class="agent-loading">正在加载会话…</div>
          <template v-else>
            <div v-if="!messages.length" class="agent-welcome">
              <div class="agent-welcome-mark"><Icon name="message-circle" :size="26" /></div>
              <h3>你好，我是 Aolo 智能客服</h3>
              <p>可以帮你查订单、物流与售后进度，也能推荐商品、解答优惠券和活动规则。</p>
              <div class="agent-quick-head">
                <span>猜你想问</span>
                <button class="agent-refresh" type="button" :disabled="sending" @click="pickQuickQuestions">换一批</button>
              </div>
              <div class="agent-quick">
                <button
                  v-for="q in quickQuestions"
                  :key="q"
                  type="button"
                  :disabled="sending"
                  @click="sendMessage(q)"
                >
                  {{ q }}
                </button>
              </div>
            </div>

            <div v-for="(m, idx) in messages" :key="m.id ?? `tmp-${idx}`" class="agent-row" :class="m.role.toLowerCase()">
              <template v-if="m.role === 'SYSTEM'">
                <div class="agent-system">{{ m.content }}</div>
              </template>
              <template v-else>
                <div v-if="m.role === 'ASSISTANT'" class="agent-bubble-mark">
                  <Icon name="headphones" :size="15" />
                </div>
                <div v-else-if="m.role === 'HUMAN'" class="agent-bubble-mark human">
                  <Icon name="user" :size="15" />
                </div>
                <div class="agent-bubble" :class="{ human: m.role === 'HUMAN' }">
                  <div v-if="m.role === 'HUMAN'" class="agent-human-tag">人工客服{{ m.operatorName ? ` · ${m.operatorName}` : '' }}</div>
                  <div v-if="m.pending && toolStatus" class="agent-toolstatus">{{ toolStatus }}</div>
                  <div v-if="m.pending && !m.content && !toolStatus" class="agent-typing"><i></i><i></i><i></i></div>
                  <div v-if="m.content" class="agent-text">{{ m.content }}<span v-if="m.pending" class="agent-cursor"></span></div>
                  <div v-if="m.links && m.links.length" class="agent-links">
                    <a
                      v-for="link in m.links"
                      :key="link.url"
                      :href="link.url"
                      class="agent-link"
                      @click="onLinkClick($event, link.url)"
                    >
                      {{ link.label }}
                      <Icon name="arrow-right" :size="13" />
                    </a>
                  </div>
                  <div v-if="m.sources && m.sources.length" class="agent-sources">
                    参考规则：{{ m.sources.map((s) => s.title).join('、') }}
                  </div>
                  <div v-if="m.role === 'ASSISTANT' && !m.pending && m.id && m.content" class="agent-feedback">
                    <span class="agent-feedback-tip">
                      {{ m.feedback === -1 && !m.feedbackReason ? '哪里不满意？点击选择原因' : '这个回答对您有帮助吗？' }}
                    </span>
                    <button
                      type="button"
                      class="agent-rate"
                      :class="{ active: m.feedback === 1 }"
                      :disabled="feedbackBusyId === m.id"
                      :aria-label="m.feedback === 1 ? '取消有用反馈' : '标记为有用'"
                      title="有用"
                      @click="onThumbUp(m)"
                    >
                      <Icon name="thumbs-up" :size="13" />
                    </button>
                    <button
                      type="button"
                      class="agent-rate"
                      :class="{ active: m.feedback === -1 }"
                      :disabled="feedbackBusyId === m.id"
                      :aria-label="m.feedback === -1 ? '取消没用反馈' : '标记为没用'"
                      title="没用"
                      @click="onThumbDown(m)"
                    >
                      <Icon name="thumbs-down" :size="13" />
                    </button>
                    <template v-if="m.feedback === -1 && !m.feedbackReason">
                      <button
                        v-for="r in NEGATIVE_REASONS"
                        :key="r.code"
                        type="button"
                        class="agent-reason-chip"
                        :disabled="feedbackBusyId === m.id"
                        @click="rateMessage(m, -1, r.code)"
                      >{{ r.label }}</button>
                    </template>
                    <template v-else>
                      <span v-if="m.feedback === 1" class="agent-feedback-done">感谢反馈</span>
                      <span v-else-if="m.feedback === -1" class="agent-feedback-done">已记录：{{ reasonLabel(m.feedbackReason) }}</span>
                      <button
                        v-if="m.feedback === -1 && !waiting"
                        type="button"
                        class="agent-handoff-link"
                        :disabled="sending"
                        @click="requestHandoff()"
                      >需要人工协助？转人工</button>
                    </template>
                  </div>
                </div>
              </template>
            </div>

            <div v-if="errorNote" class="agent-error">{{ errorNote }}</div>
          </template>
        </div>

        <footer class="agent-foot">
          <div class="agent-input-wrap">
            <el-input
              v-model="input"
              type="textarea"
              :autosize="{ minRows: 1, maxRows: 4 }"
              resize="none"
              maxlength="2000"
              placeholder="请输入您的问题，例如：我的订单到哪了"
              :disabled="sending"
              @keydown="onKeydown"
            />
            <button class="agent-send" type="button" :disabled="sending || !input.trim()" @click="sendMessage()">
              {{ sending ? '回复中' : '发送' }}
            </button>
          </div>
          <div class="agent-foot-tip">Enter 发送，Shift + Enter 换行 · 回答由 AI 生成，仅供参考</div>
        </footer>
      </aside>
    </transition>
  </teleport>
</template>

<style scoped>
.agent-fab {
  position: fixed;
  right: 24px;
  bottom: 28px;
  z-index: 2400;
  display: inline-flex;
  align-items: center;
  gap: 8px;
  height: 44px;
  padding: 0 18px;
  border: none;
  border-radius: 999px;
  background: var(--accent);
  color: #fff;
  font-size: 14px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  box-shadow: 0 10px 24px -10px rgba(232, 85, 47, 0.65);
  transition: background 0.18s ease, transform 0.18s ease;
}
.agent-fab:hover { background: var(--accent-dark); transform: translateY(-1px); }

.agent-mask { position: fixed; inset: 0; z-index: 2500; background: rgba(21, 24, 28, 0.28); }

.agent-panel {
  position: fixed;
  top: 0;
  right: 0;
  bottom: 0;
  z-index: 2600;
  width: 408px;
  max-width: 100vw;
  display: flex;
  flex-direction: column;
  background: var(--surface);
  box-shadow: -18px 0 40px -24px rgba(21, 24, 28, 0.35);
}

.agent-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 14px 16px;
  border-bottom: 1px solid var(--border);
  background: #fff;
}
.agent-title { display: flex; align-items: center; gap: 10px; min-width: 0; }
.agent-avatar {
  width: 36px;
  height: 36px;
  border-radius: 50%;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: var(--accent-soft);
  color: var(--accent);
  flex: none;
}
.agent-title-text { display: flex; flex-direction: column; line-height: 1.25; min-width: 0; }
.agent-title-text b { font-size: 15px; color: var(--fg); white-space: nowrap; }
.agent-status { font-size: 12px; color: var(--green); margin-top: 2px; }
.agent-status.warn { color: var(--accent-dark); }
.agent-status.serving { color: #175cd3; }
.agent-avatar.serving { background: #e8f1ff; color: #175cd3; }
.agent-head-actions { display: flex; align-items: center; gap: 2px; flex: none; }
.agent-text-btn {
  border: none;
  background: transparent;
  color: var(--muted);
  font-size: 12.5px;
  font-family: inherit;
  padding: 6px 8px;
  border-radius: 8px;
  cursor: pointer;
  white-space: nowrap;
}
.agent-text-btn:hover { color: var(--accent); background: var(--accent-soft); }
.agent-text-btn.active { color: var(--accent); background: var(--accent-soft); }
.agent-text-btn:disabled { opacity: 0.5; cursor: not-allowed; }

.agent-history {
  flex: none;
  max-height: 260px;
  overflow-y: auto;
  padding: 8px 12px 10px;
  border-bottom: 1px solid var(--border);
  background: var(--surface-2);
}
.agent-history-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 0 2px 6px;
  font-size: 12px;
  color: var(--meta);
}
.agent-history-list { display: flex; flex-direction: column; gap: 6px; }
.agent-history-item {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: 2px;
  width: 100%;
  padding: 8px 10px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: #fff;
  text-align: left;
  font-family: inherit;
  cursor: pointer;
  transition: border-color 0.15s ease, background 0.15s ease;
}
.agent-history-item:hover { border-color: var(--accent); background: var(--accent-soft); }
.agent-history-item.current { border-color: var(--accent); background: var(--accent-soft); }
.agent-history-title {
  max-width: 100%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
  font-size: 13px;
  color: var(--fg);
}
.agent-history-meta { font-size: 11.5px; color: var(--meta); }
.agent-history-wait {
  display: inline-block;
  margin-right: 4px;
  padding: 0 5px;
  border-radius: 999px;
  background: #fdecea;
  color: #b42318;
  font-size: 10.5px;
  font-weight: 600;
}
.agent-history-wait.serving { background: #e8f1ff; color: #175cd3; }
.agent-history-empty { padding: 10px 2px; text-align: center; font-size: 12px; color: var(--meta); }
.agent-icon-btn {
  width: 30px;
  height: 30px;
  border: none;
  border-radius: 8px;
  background: transparent;
  color: var(--muted);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  cursor: pointer;
}
.agent-icon-btn:hover { background: #f2efe9; color: var(--fg); }

.agent-body {
  flex: 1;
  overflow-y: auto;
  padding: 16px;
  background: var(--surface-2);
  display: flex;
  flex-direction: column;
  gap: 12px;
}
.agent-loading { text-align: center; color: var(--muted); font-size: 13px; padding: 24px 0; }

.agent-welcome { text-align: center; padding: 18px 6px 6px; }
.agent-welcome-mark {
  width: 52px;
  height: 52px;
  margin: 0 auto 10px;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  display: flex;
  align-items: center;
  justify-content: center;
}
.agent-welcome h3 { margin: 0 0 6px; font-size: 16px; color: var(--fg); }
.agent-welcome p { margin: 0 auto 14px; max-width: 300px; font-size: 13px; color: var(--muted); line-height: 1.6; }
.agent-quick-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: 0 2px 8px;
  font-size: 12px;
  color: var(--meta);
}
.agent-refresh {
  border: none;
  background: transparent;
  color: var(--accent);
  font-size: 12px;
  font-family: inherit;
  padding: 2px 4px;
  border-radius: 6px;
  cursor: pointer;
}
.agent-refresh:hover { background: var(--accent-soft); }
.agent-refresh:disabled { opacity: 0.5; cursor: not-allowed; }
.agent-quick { display: flex; flex-wrap: wrap; justify-content: center; gap: 8px; }
.agent-quick button {
  border: 1px solid var(--border);
  background: #fff;
  color: var(--fg);
  font-size: 12.5px;
  font-family: inherit;
  padding: 7px 12px;
  border-radius: 999px;
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease, background 0.15s ease;
}
.agent-quick button:hover { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
.agent-quick button:disabled { opacity: 0.55; cursor: not-allowed; }

.agent-row { display: flex; align-items: flex-start; gap: 8px; }
.agent-row.user { justify-content: flex-end; }
.agent-row.system { justify-content: center; }
.agent-system {
  max-width: 92%;
  text-align: center;
  font-size: 12px;
  color: var(--meta);
  background: #f1eee8;
  padding: 4px 12px;
  border-radius: 999px;
  line-height: 1.5;
}
.agent-bubble-mark {
  width: 28px;
  height: 28px;
  border-radius: 50%;
  background: var(--accent-soft);
  color: var(--accent);
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex: none;
  margin-top: 2px;
}
.agent-bubble {
  max-width: 82%;
  padding: 10px 13px;
  font-size: 13.5px;
  line-height: 1.65;
  border-radius: 14px 14px 14px 4px;
  background: #fff;
  border: 1px solid var(--border);
  color: var(--fg);
  word-break: break-word;
}
.agent-bubble.human { background: #f2f7ff; border-color: #bfd6ff; }
.agent-bubble-mark.human { background: #e8f1ff; color: #175cd3; }
.agent-human-tag {
  display: inline-block;
  margin-bottom: 4px;
  padding: 0 6px;
  border-radius: 999px;
  background: #e8f1ff;
  color: #175cd3;
  font-size: 11px;
  font-weight: 600;
}
.agent-row.user .agent-bubble {
  background: var(--fg);
  border-color: var(--fg);
  color: #fff;
  border-radius: 14px 14px 4px 14px;
}
.agent-text { white-space: pre-wrap; }
.agent-toolstatus {
  font-size: 12px;
  color: var(--muted);
  margin-bottom: 4px;
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.agent-toolstatus::before {
  content: '';
  width: 10px;
  height: 10px;
  border-radius: 50%;
  border: 2px solid var(--border-strong);
  border-top-color: var(--accent);
  animation: agent-spin 0.8s linear infinite;
}
.agent-typing { display: inline-flex; gap: 4px; padding: 3px 0; }
.agent-typing i {
  width: 6px;
  height: 6px;
  border-radius: 50%;
  background: var(--meta);
  animation: agent-blink 1.2s infinite ease-in-out;
}
.agent-typing i:nth-child(2) { animation-delay: 0.2s; }
.agent-typing i:nth-child(3) { animation-delay: 0.4s; }
.agent-cursor {
  display: inline-block;
  width: 2px;
  height: 1em;
  margin-left: 2px;
  vertical-align: -2px;
  background: var(--accent);
  animation: agent-blink 1s infinite;
}
.agent-links { display: flex; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
.agent-link {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--accent-dark);
  font-size: 12.5px;
  font-family: inherit;
  padding: 6px 10px;
  border-radius: 8px;
  cursor: pointer;
  text-decoration: none;
}
.agent-link:hover { border-color: var(--accent); background: var(--accent-soft); }
.agent-sources { margin-top: 6px; font-size: 11.5px; color: var(--meta); line-height: 1.5; }
.agent-feedback {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 8px;
  padding-top: 7px;
  border-top: 1px dashed var(--border);
}
.agent-feedback-tip { font-size: 11.5px; color: var(--meta); }
.agent-rate {
  width: 26px;
  height: 26px;
  padding: 0;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  border: 1px solid var(--border);
  border-radius: 8px;
  background: #fff;
  color: var(--muted);
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease, background 0.15s ease;
}
.agent-rate:hover:not(:disabled) { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
.agent-rate.active { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
.agent-rate:disabled { opacity: 0.55; cursor: not-allowed; }
.agent-feedback-done { font-size: 11px; color: var(--meta); }
.agent-reason-chip {
  border: 1px solid var(--border);
  background: var(--surface-2);
  color: var(--fg);
  font-size: 11.5px;
  font-family: inherit;
  padding: 3px 8px;
  border-radius: 999px;
  cursor: pointer;
  transition: border-color 0.15s ease, color 0.15s ease, background 0.15s ease;
}
.agent-reason-chip:hover:not(:disabled) { border-color: var(--accent); color: var(--accent); background: var(--accent-soft); }
.agent-reason-chip:disabled { opacity: 0.55; cursor: not-allowed; }
.agent-handoff-link {
  border: none;
  background: transparent;
  color: var(--accent);
  font-size: 11.5px;
  font-family: inherit;
  padding: 2px 4px;
  border-radius: 6px;
  cursor: pointer;
}
.agent-handoff-link:hover { background: var(--accent-soft); }
.agent-handoff-link:disabled { opacity: 0.55; cursor: not-allowed; }
.agent-error { color: #b42318; font-size: 12.5px; text-align: center; padding: 2px 6px; }

.agent-foot { border-top: 1px solid var(--border); background: #fff; padding: 12px 14px 10px; }
.agent-input-wrap { display: flex; align-items: flex-end; gap: 8px; }
.agent-input-wrap :deep(.el-textarea__inner) {
  border-radius: 12px;
  border-color: var(--border);
  font-family: inherit;
  font-size: 13.5px;
  line-height: 1.5;
  padding: 9px 12px;
  box-shadow: none;
}
.agent-input-wrap :deep(.el-textarea__inner:focus) { border-color: var(--accent); }
.agent-send {
  height: 38px;
  padding: 0 16px;
  border: none;
  border-radius: 10px;
  background: var(--accent);
  color: #fff;
  font-size: 13.5px;
  font-weight: 600;
  font-family: inherit;
  cursor: pointer;
  flex: none;
}
.agent-send:hover { background: var(--accent-dark); }
.agent-send:disabled { opacity: 0.5; cursor: not-allowed; }
.agent-foot-tip { margin-top: 6px; font-size: 11.5px; color: var(--meta); text-align: center; }

.agent-fade-enter-active, .agent-fade-leave-active { transition: opacity 0.18s ease; }
.agent-fade-enter-from, .agent-fade-leave-to { opacity: 0; }
.agent-slide-enter-active, .agent-slide-leave-active { transition: transform 0.22s ease; }
.agent-slide-enter-from, .agent-slide-leave-to { transform: translateX(100%); }

@keyframes agent-blink {
  0%, 80%, 100% { opacity: 0.25; }
  40% { opacity: 1; }
}
@keyframes agent-spin { to { transform: rotate(360deg); } }

@media (max-width: 640px) {
  .agent-panel { width: 100vw; }
  .agent-fab { right: 14px; bottom: 84px; height: 40px; padding: 0 14px; font-size: 13px; }
}
</style>
