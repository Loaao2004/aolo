<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  acceptHumanConversation,
  endHumanConversation,
  getConversationDetail,
  listConversations,
  replyHumanConversation,
  type PlatformConversationDetail,
  type PlatformConversationItem,
} from '@/api/agent'

const route = useRoute()
const auth = useAuthStore()
const initialStatus = typeof route.query.status === 'string' ? route.query.status : 'ALL'
const initialKeyword = typeof route.query.keyword === 'string' ? route.query.keyword : ''
const rows = ref<PlatformConversationItem[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const status = ref(['WAITING_HUMAN', 'HUMAN_SERVING', 'ACTIVE'].includes(initialStatus) ? initialStatus : 'ALL')
const keyword = ref(initialKeyword)
const loading = ref(false)

const detail = reactive({
  open: false,
  loading: false,
  data: null as PlatformConversationDetail | null,
})

const humanBusy = ref(false)
const replyText = ref('')
const replySending = ref(false)
const operatorName = computed(() => auth.user?.username || '平台客服')
const detailStatus = computed(() => detail.data?.conversation.status || '')

async function load() {
  loading.value = true
  try {
    const res = await listConversations({
      status: status.value === 'ALL' ? undefined : status.value,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function applyStatus(v: string) {
  status.value = v
  pageNum.value = 1
  load()
}

function search() {
  pageNum.value = 1
  load()
}

function userLabel(row: PlatformConversationItem): string {
  if (row.userType === 'BUYER' || row.buyerId != null) return `买家 #${row.buyerId}`
  const gid = row.guestId || ''
  return gid ? `游客 ${gid.slice(0, 8)}` : '游客'
}

function rowClassName({ row }: { row: PlatformConversationItem }) {
  if (row.status === 'WAITING_HUMAN') return 'row-waiting'
  if (row.status === 'HUMAN_SERVING') return 'row-serving'
  return ''
}

function statusLabel(raw?: string | null): string {
  if (raw === 'WAITING_HUMAN') return '用户已要求人工服务'
  if (raw === 'HUMAN_SERVING') return '人工接待中'
  return '进行中'
}

const FEEDBACK_REASON_LABELS: Record<string, string> = {
  WRONG_INTENT: '答非所问',
  INACCURATE: '信息不准',
  NOT_FOUND: '没查到',
  OTHER: '其他',
}

function feedbackReasonLabel(code?: string | null): string {
  if (!code) return ''
  return FEEDBACK_REASON_LABELS[code] || code
}

function roleLabel(role: string): string {
  if (role === 'USER') return '用户'
  if (role === 'ASSISTANT') return '智能客服'
  if (role === 'HUMAN') return '人工客服'
  if (role === 'SYSTEM') return '系统'
  if (role === 'TOOL') return '工具调用'
  return role
}

function prettyJson(raw?: string | null): string {
  if (!raw) return ''
  try {
    return JSON.stringify(JSON.parse(raw), null, 2)
  } catch {
    return raw
  }
}

async function openDetail(row: PlatformConversationItem) {
  detail.open = true
  detail.loading = true
  detail.data = null
  replyText.value = ''
  try {
    detail.data = await getConversationDetail(row.conversationNo)
  } finally {
    detail.loading = false
  }
}

async function refreshDetail() {
  if (!detail.data) return
  const conversationNo = detail.data.conversation.conversationNo
  detail.loading = true
  try {
    detail.data = await getConversationDetail(conversationNo)
    load()
  } finally {
    detail.loading = false
  }
}

async function startHuman() {
  if (!detail.data || humanBusy.value) return
  humanBusy.value = true
  try {
    detail.data = await acceptHumanConversation(detail.data.conversation.conversationNo, operatorName.value)
    ElMessage.success('已开始人工接待，买家端会收到接入提示')
    load()
  } catch (e) {
    ElMessage.error((e as Error)?.message || '开始人工接待失败')
    await refreshDetail()
  } finally {
    humanBusy.value = false
  }
}

async function sendHumanReply() {
  if (!detail.data || replySending.value || humanBusy.value) return
  const content = replyText.value.trim()
  if (!content) {
    ElMessage.warning('请输入回复内容')
    return
  }
  replySending.value = true
  try {
    detail.data = await replyHumanConversation(detail.data.conversation.conversationNo, content, operatorName.value)
    replyText.value = ''
    load()
  } catch (e) {
    ElMessage.error((e as Error)?.message || '发送失败')
    await refreshDetail()
  } finally {
    replySending.value = false
  }
}

async function stopHuman() {
  if (!detail.data || humanBusy.value) return
  humanBusy.value = true
  try {
    detail.data = await endHumanConversation(detail.data.conversation.conversationNo, operatorName.value)
    ElMessage.success('已结束人工接待，会话恢复智能客服')
    load()
  } catch (e) {
    ElMessage.error((e as Error)?.message || '结束人工接待失败')
    await refreshDetail()
  } finally {
    humanBusy.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1>智能客服 · 会话记录</h1>
        <p class="page-sub">查看全部买家与游客的提问记录；用户要求人工的会话会标红并显示“用户已要求人工服务”，平台人工客服可直接接入接待并回复买家。</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <div class="filter-row">
      <div class="chip-row">
        <button class="f-chip" :class="{ 'is-active': status === 'ALL' }" @click="applyStatus('ALL')">全部</button>
        <button class="f-chip" :class="{ 'is-active': status === 'WAITING_HUMAN' }" @click="applyStatus('WAITING_HUMAN')">
          用户已要求人工服务
        </button>
        <button class="f-chip" :class="{ 'is-active': status === 'HUMAN_SERVING' }" @click="applyStatus('HUMAN_SERVING')">
          人工接待中
        </button>
        <button class="f-chip" :class="{ 'is-active': status === 'ACTIVE' }" @click="applyStatus('ACTIVE')">进行中</button>
      </div>
      <div class="search-box">
        <el-input
          v-model="keyword"
          placeholder="搜索会话号 / 提问关键词"
          clearable
          style="width: 260px"
          @keyup.enter="search"
          @clear="search"
        />
        <el-button type="primary" @click="search">搜索</el-button>
      </div>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" row-key="conversationNo" :row-class-name="rowClassName">
        <el-table-column label="会话号" width="170">
          <template #default="{ row }"><span class="mono">{{ row.conversationNo.slice(0, 16) }}…</span></template>
        </el-table-column>
        <el-table-column label="用户" width="130">
          <template #default="{ row }">{{ userLabel(row) }}</template>
        </el-table-column>
        <el-table-column label="首问摘要" min-width="220" show-overflow-tooltip>
          <template #default="{ row }">
            <div class="title">{{ row.title || '新对话' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="200">
          <template #default="{ row }">
            <span v-if="row.status === 'WAITING_HUMAN'" class="wait-pill">
              <i></i>用户已要求人工服务
            </span>
            <span v-else-if="row.status === 'HUMAN_SERVING'" class="serving-pill">
              <i></i>人工接待中{{ row.humanAgentName ? ` · ${row.humanAgentName}` : '' }}
            </span>
            <span v-else class="status-pill ok">进行中</span>
          </template>
        </el-table-column>
        <el-table-column label="消息数" width="80">
          <template #default="{ row }"><span class="mono">{{ row.messageCount }}</span></template>
        </el-table-column>
        <el-table-column label="最近厂商" width="130">
          <template #default="{ row }">{{ row.lastProviderName || '—' }}</template>
        </el-table-column>
        <el-table-column label="更新时间" width="170">
          <template #default="{ row }"><span class="meta">{{ row.updatedAt || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="90" fixed="right">
          <template #default="{ row }">
            <button class="link" @click="openDetail(row)">查看</button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <span class="muted">共 {{ total }} 个会话</span>
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          @current-change="load"
          @size-change="load"
        />
      </div>
    </div>

    <el-drawer v-model="detail.open" :title="'会话详情'" size="600px" class="agent-detail-drawer">
      <div v-loading="detail.loading" class="detail-wrap">
        <template v-if="detail.data">
          <div v-if="detail.data.conversation.status === 'WAITING_HUMAN'" class="waiting-banner">
            <div class="banner-left">
              <span class="wait-pill"><i></i>用户已要求人工服务</span>
              <span class="banner-time">请求时间：{{ detail.data.conversation.handoffRequestedAt || '—' }}</span>
            </div>
            <el-button type="primary" size="small" :loading="humanBusy" @click="startHuman">开始人工接待</el-button>
          </div>
          <div v-else-if="detail.data.conversation.status === 'HUMAN_SERVING'" class="serving-banner">
            <div class="banner-left">
              <span class="serving-pill"><i></i>人工接待中 · {{ detail.data.conversation.humanAgentName || '人工客服' }}</span>
              <span class="banner-time">接入时间：{{ detail.data.conversation.humanStartedAt || '—' }}</span>
            </div>
            <el-button size="small" :loading="humanBusy" @click="stopHuman">结束人工接待</el-button>
          </div>

          <div class="detail-meta">
            <div><span class="k">会话号</span><span class="v mono">{{ detail.data.conversation.conversationNo }}</span></div>
            <div><span class="k">用户</span><span class="v">{{ userLabel(detail.data.conversation) }}</span></div>
            <div><span class="k">状态</span><span class="v">{{ statusLabel(detail.data.conversation.status) }}{{ detail.data.conversation.humanAgentName && detail.data.conversation.status === 'HUMAN_SERVING' ? `（${detail.data.conversation.humanAgentName}）` : '' }}</span></div>
            <div><span class="k">最近厂商</span><span class="v">{{ detail.data.conversation.lastProviderName || '—' }}</span></div>
            <div><span class="k">最近更新</span><span class="v">{{ detail.data.conversation.updatedAt || '—' }}</span></div>
            <div><span class="k">消息数</span><span class="v">{{ detail.data.conversation.messageCount }}</span></div>
          </div>

          <!-- 人工坐席回复区：待人工自动接入；人工接待中直接回复；智能客服接待中不可人工回复 -->
          <div v-if="detailStatus === 'WAITING_HUMAN' || detailStatus === 'HUMAN_SERVING'" class="human-reply">
            <div class="human-reply-head">
              <b>人工客服回复</b>
              <span class="meta">
                {{ detailStatus === 'WAITING_HUMAN' ? '发送后自动接入人工接待；买家端约 2 秒内收到' : '买家端约 2 秒内收到回复；结束接待后由智能客服继续接待' }}
              </span>
            </div>
            <el-input
              v-model="replyText"
              type="textarea"
              :rows="3"
              maxlength="2000"
              show-word-limit
              resize="none"
              placeholder="输入人工回复内容，例如：您好，我是人工客服，正在为您核实订单…"
              @keydown.ctrl.enter="sendHumanReply"
            />
            <div class="human-reply-foot">
              <span class="meta">当前坐席：{{ operatorName }} · Ctrl + Enter 发送</span>
              <div class="human-reply-actions">
                <el-button v-if="detailStatus === 'WAITING_HUMAN'" :loading="humanBusy" @click="startHuman">仅接入不回复</el-button>
                <el-button type="primary" :loading="replySending || humanBusy" :disabled="!replyText.trim()" @click="sendHumanReply">
                  发送回复
                </el-button>
              </div>
            </div>
          </div>
          <div v-else class="human-reply-tip">
            当前由智能客服接待中。买家点击“转人工”或发送“转人工”后，可在此接入人工客服并直接回复。
          </div>

          <div v-if="detail.data.summary" class="detail-summary">
            <span class="k">上下文摘要</span>
            <p>{{ detail.data.summary }}</p>
          </div>

          <div class="timeline">
            <div v-for="m in detail.data.messages" :key="m.id" class="tl-item" :class="m.role.toLowerCase()">
              <div class="tl-head">
                <span class="tl-role">{{ roleLabel(m.role) }}</span>
                <span class="tl-time">{{ m.createdAt || '' }}</span>
              </div>

              <template v-if="m.role === 'TOOL'">
                <el-collapse class="tool-collapse">
                  <el-collapse-item :title="`调用工具：${m.toolName || '未知'}（点击展开参数与结果）`">
                    <div class="tool-block">
                      <div class="tool-label">参数</div>
                      <pre>{{ prettyJson(m.toolArgs) }}</pre>
                      <div class="tool-label">结果</div>
                      <pre>{{ prettyJson(m.toolResult || m.content) }}</pre>
                    </div>
                  </el-collapse-item>
                </el-collapse>
              </template>
              <template v-else>
                <div class="tl-bubble" :class="m.role.toLowerCase()">
                  <div class="tl-text">{{ m.content }}</div>
                  <div v-if="m.links && m.links.length" class="tl-links">
                    <span v-for="l in m.links" :key="l.url" class="tl-link">{{ l.label }}（{{ l.url }}）</span>
                  </div>
                  <div v-if="m.sources && m.sources.length" class="tl-sources">
                    参考知识库：{{ m.sources.map((s) => s.title).join('、') }}
                  </div>
                  <div v-if="m.role === 'ASSISTANT' && (m.providerName || m.model)" class="tl-usage">
                    {{ m.providerName || '—' }} · {{ m.model || '—' }}
                    <template v-if="m.latencyMs != null"> · {{ m.latencyMs }} ms</template>
                    <template v-if="m.status === 'ERROR'"> · 回复异常</template>
                    <span v-if="m.feedback" class="tl-feedback" :class="m.feedback > 0 ? 'up' : 'down'">
                      · 用户反馈：{{ m.feedback > 0 ? '有用' : (m.feedbackReason ? `没用（${feedbackReasonLabel(m.feedbackReason)}）` : '没用') }}
                    </span>
                  </div>
                  <div v-if="m.role === 'HUMAN'" class="tl-usage">
                    {{ m.operatorName || '人工客服' }} · 人工坐席回复
                  </div>
                </div>
              </template>
            </div>
            <div v-if="!detail.data.messages.length" class="empty-hint">该会话暂无消息</div>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; max-width: 760px; line-height: 1.6; }
.filter-row { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.search-box { display: flex; align-items: center; gap: 8px; }
.wait-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 999px;
  background: #fdecea;
  color: #b42318;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.wait-pill i { width: 6px; height: 6px; border-radius: 50%; background: #d92d20; flex: none; }
.serving-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 3px 10px;
  border-radius: 999px;
  background: #e8f1ff;
  color: #175cd3;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.serving-pill i { width: 6px; height: 6px; border-radius: 50%; background: #175cd3; flex: none; }
.table-card :deep(.row-waiting td) { background: #fef4f2 !important; }
.table-card :deep(.row-serving td) { background: #f5f9ff !important; }
.detail-wrap { min-height: 200px; }
.waiting-banner,
.serving-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  margin-bottom: 12px;
  border: 1px solid #f5c2bd;
  border-radius: 10px;
  background: #fef4f2;
}
.serving-banner { border-color: #bfd6ff; background: #f2f7ff; }
.banner-left { display: flex; align-items: center; flex-wrap: wrap; gap: 8px; min-width: 0; }
.banner-time { font-size: 12px; color: #b42318; }
.serving-banner .banner-time { color: #175cd3; }
.human-reply {
  padding: 12px;
  margin-bottom: 14px;
  border: 1px solid #bfd6ff;
  border-radius: 10px;
  background: #f8fbff;
}
.human-reply-head { display: flex; align-items: baseline; flex-wrap: wrap; gap: 8px; margin-bottom: 8px; font-size: 13px; }
.human-reply-head b { color: var(--ink, #15181c); }
.human-reply-foot { display: flex; align-items: center; justify-content: space-between; flex-wrap: wrap; gap: 8px; margin-top: 8px; }
.human-reply-actions { display: flex; gap: 8px; }
.human-reply-tip {
  padding: 9px 12px;
  margin-bottom: 14px;
  border: 1px dashed var(--line, #e6e4df);
  border-radius: 10px;
  background: var(--surface-2, #fbfaf8);
  font-size: 12.5px;
  color: var(--muted);
}
.detail-meta {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 8px 16px;
  padding: 12px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 10px;
  background: var(--surface-2, #fbfaf8);
  margin-bottom: 14px;
}
.detail-meta > div { display: flex; gap: 8px; font-size: 12.5px; min-width: 0; }
.detail-meta .k { color: var(--muted); flex: none; width: 56px; }
.detail-meta .v { color: var(--ink, #15181c); word-break: break-all; }
.detail-summary {
  padding: 10px 12px;
  margin-bottom: 14px;
  border: 1px solid #f0d9b5;
  border-radius: 10px;
  background: #fffaf0;
}
.detail-summary .k { font-size: 12px; color: #b54708; font-weight: 600; }
.detail-summary p { margin: 4px 0 0; font-size: 12.5px; line-height: 1.65; color: var(--ink, #15181c); word-break: break-word; }

.timeline { display: flex; flex-direction: column; gap: 12px; }
.tl-item { display: flex; flex-direction: column; gap: 4px; }
.tl-item.user { align-items: flex-end; }
.tl-head { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--muted); }
.tl-role { font-weight: 600; color: var(--ink, #15181c); }
.tl-time { color: var(--muted); }
.tl-bubble {
  max-width: 88%;
  padding: 9px 12px;
  border-radius: 10px;
  border: 1px solid var(--line, #e6e4df);
  background: #fff;
  font-size: 13px;
  line-height: 1.65;
  color: var(--ink, #15181c);
}
.tl-bubble.user { background: #15181c; border-color: #15181c; color: #fff; }
.tl-bubble.system { background: #f4f1eb; color: var(--muted); font-size: 12.5px; }
.tl-bubble.human { background: #f2f7ff; border-color: #bfd6ff; }
.tl-text { white-space: pre-wrap; word-break: break-word; }
.tl-usage { margin-top: 6px; font-size: 11.5px; color: var(--muted); }
.tl-feedback.up { color: #067647; }
.tl-feedback.down { color: #b42318; font-weight: 600; }
.tl-links { margin-top: 6px; display: flex; flex-wrap: wrap; gap: 6px; }
.tl-link {
  display: inline-block;
  padding: 2px 8px;
  border-radius: 6px;
  background: #f4f1eb;
  color: var(--muted);
  font-size: 11.5px;
}
.tl-sources { margin-top: 5px; font-size: 11.5px; color: var(--muted); }
.tl-item.tool { width: 100%; }
.tool-collapse { width: 100%; border: 1px dashed var(--line, #e6e4df); border-radius: 8px; background: #fbfaf8; }
.tool-collapse :deep(.el-collapse-item__header) { background: transparent; font-size: 12.5px; color: var(--muted); padding: 0 10px; height: 34px; line-height: 34px; }
.tool-collapse :deep(.el-collapse-item__wrap) { background: transparent; }
.tool-collapse :deep(.el-collapse-item__content) { padding: 0 10px 10px; }
.tool-block pre {
  margin: 4px 0 8px;
  padding: 8px;
  max-height: 180px;
  overflow: auto;
  border-radius: 6px;
  background: #f4f1eb;
  font-size: 11.5px;
  line-height: 1.5;
  white-space: pre-wrap;
  word-break: break-all;
}
.tool-label { font-size: 11.5px; color: var(--muted); }
.empty-hint { padding: 18px 4px; text-align: center; color: var(--muted); font-size: 13px; }
</style>
