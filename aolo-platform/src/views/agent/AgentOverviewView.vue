<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getAgentOverview, getAgentTrend, type AgentOverview, type AgentTrend, type AgentWaitingItem } from '@/api/agent'

type TrendMetric = 'conversations' | 'messages' | 'assistantReplies' | 'toolCalls' | 'tokens'

const TREND_METRICS: { key: TrendMetric; label: string }[] = [
  { key: 'messages', label: '消息' },
  { key: 'conversations', label: '会话' },
  { key: 'assistantReplies', label: '助手回复' },
  { key: 'toolCalls', label: '工具调用' },
  { key: 'tokens', label: 'Token' },
]

const router = useRouter()
const loading = ref(false)
const data = ref<AgentOverview | null>(null)
const trend = ref<AgentTrend | null>(null)
const trendMetric = ref<TrendMetric>('messages')

const maxReasonCount = computed(() => Math.max(1, ...(data.value?.feedbackReasonStats || []).map((r) => r.count)))
const trendMax = computed(() => Math.max(1, ...(trend.value?.points || []).map((p) => Number(p[trendMetric.value]) || 0)))
const trendTotal = computed(() => (trend.value?.points || []).reduce((sum, p) => sum + (Number(p[trendMetric.value]) || 0), 0))

async function load() {
  loading.value = true
  try {
    const [overview, trendRes] = await Promise.all([getAgentOverview(), getAgentTrend(7)])
    data.value = overview
    trend.value = trendRes
  } finally {
    loading.value = false
  }
}

const maxToolCount = computed(() => Math.max(1, ...(data.value?.toolStats || []).map((i) => i.count)))
const maxRagCount = computed(() => Math.max(1, ...(data.value?.ragSourceStats || []).map((i) => i.count)))
const totalTokens = computed(() => (data.value ? data.value.promptTokens + data.value.completionTokens : 0))

function successRate(p: { successCount: number; failureCount: number }): string {
  const total = p.successCount + p.failureCount
  return total === 0 ? '—' : `${Math.round((p.successCount * 1000) / total) / 10}%`
}

function cooldownText(ms: number): string {
  return `${Math.max(1, Math.ceil(ms / 1000))}s`
}

function goConversation(keyword: string) {
  router.push({ path: '/agent/conversations', query: { keyword } })
}

function userLabel(item: { userType: string; buyerId?: number | null; guestId?: string | null }): string {
  if (item.userType === 'BUYER' || item.buyerId != null) return `买家 #${item.buyerId}`
  const gid = item.guestId || ''
  return gid ? `游客 ${gid.slice(0, 8)}` : '游客'
}

function waitingUser(item: AgentWaitingItem): string {
  return userLabel(item)
}

function goConversations(status?: string) {
  router.push({ path: '/agent/conversations', query: status ? { status } : {} })
}

function goKnowledge() {
  router.push('/agent/knowledge')
}

function goProviders() {
  router.push('/agent/providers')
}

onMounted(load)
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="page-head">
      <div>
        <h1>智能客服 · 运行总览</h1>
        <p class="page-sub">查看智能客服 Agent 的模型接入、工具协议（MCP / Function Calling）、RAG 知识库与运行指标。</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <template v-if="data">
      <!-- Agent 能力概览 -->
      <div class="cap-grid">
        <div class="cap-card">
          <div class="cap-head">
            <span class="cap-title">大模型接入</span>
            <span class="status-pill" :class="data.enabledProviderCount > 0 ? 'ok' : 'draft'">
              {{ data.enabledProviderCount > 0 ? `已启用 ${data.enabledProviderCount} 家` : '未启用厂商' }}
            </span>
          </div>
          <div class="cap-main">{{ data.providerCount }} <small>家厂商</small></div>
          <div class="cap-desc">
            <template v-if="data.providers.length">
              <span v-for="p in data.providers.slice(0, 3)" :key="p.id" class="cap-chip" :class="{ off: !p.enabled }">
                {{ p.name }} · {{ p.model }}
              </span>
            </template>
            <span v-else class="muted">尚未配置模型厂商</span>
          </div>
          <div class="cap-foot"><button class="link" @click="goProviders">管理模型接入 →</button></div>
        </div>

        <div class="cap-card">
          <div class="cap-head">
            <span class="cap-title">工具调用协议</span>
            <span class="status-pill" :class="data.mcpEnabled ? 'ok' : 'draft'">{{ data.mcpEnabled ? 'MCP 已启用' : '本地直连模式' }}</span>
          </div>
          <div class="cap-main">{{ data.toolCount }} <small>个只读工具</small></div>
          <div class="cap-desc">
            <span class="cap-chip">MCP · JSON-RPC 2.0</span>
            <span class="cap-chip">Function Calling 多轮循环</span>
            <span class="cap-chip">失败回退本地执行</span>
          </div>
          <div class="cap-foot muted">工具：商品 / 订单 / 售后 / 优惠券 / 秒杀等，全部只读</div>
        </div>

        <div class="cap-card">
          <div class="cap-head">
            <span class="cap-title">RAG 知识库</span>
            <span class="status-pill" :class="data.ragEnabled ? 'ok' : 'draft'">{{ data.ragEnabled ? 'RAG 已启用' : '未启用' }}</span>
          </div>
          <div class="cap-main">{{ data.kbDocumentCount }} <small>篇文档 / {{ data.kbChunkCount }} 个分块</small></div>
          <div class="cap-desc">
            <span class="cap-chip">领域词典 + BM25</span>
            <span class="cap-chip">TopK {{ data.ragTopK }}</span>
            <span class="cap-chip">阈值 {{ data.ragMinScore }}</span>
            <span class="cap-chip">命中标注参考规则</span>
          </div>
          <div class="cap-foot"><button class="link" @click="goKnowledge">查看知识库 →</button></div>
        </div>
      </div>

      <!-- 指标卡 -->
      <div class="stat-grid">
        <div class="stat-card">
          <div class="stat-label">会话总数</div>
          <div class="stat-value">{{ data.conversationTotal }}</div>
          <div class="stat-sub">今日新增 {{ data.conversationsToday }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">消息总数</div>
          <div class="stat-value">{{ data.messageTotal }}</div>
          <div class="stat-sub">今日消息 {{ data.messagesToday }}</div>
        </div>
        <div class="stat-card" :class="{ danger: data.waitingCount > 0 }">
          <div class="stat-label">待人工会话</div>
          <div class="stat-value">{{ data.waitingCount }}</div>
          <div class="stat-sub">用户已要求人工服务 · 人工接待中 {{ data.servingCount }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">助手回复数</div>
          <div class="stat-value">{{ data.assistantCount }}</div>
          <div class="stat-sub">平均耗时 {{ data.avgLatencyMs != null ? `${data.avgLatencyMs} ms` : '—' }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">工具调用次数</div>
          <div class="stat-value">{{ data.toolCallCount }}</div>
          <!-- eslint-disable-next-line vue/no-v-html -->
          <div class="stat-sub">{{ data.mcpEnabled ? 'MCP 协议执行（异常回退本地）' : '本地直连执行' }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">Token 消耗</div>
          <div class="stat-value">{{ totalTokens.toLocaleString() }}</div>
          <div class="stat-sub">输入 {{ data.promptTokens.toLocaleString() }} / 输出 {{ data.completionTokens.toLocaleString() }}</div>
        </div>
        <div class="stat-card">
          <div class="stat-label">回答满意度</div>
          <div class="stat-value">{{ data.feedbackRate != null ? `${data.feedbackRate}%` : '—' }}</div>
          <div class="stat-sub">有用 {{ data.feedbackUp }} · 没用 {{ data.feedbackDown }}（用户点赞 / 点踩）</div>
        </div>
        <div class="stat-card" :class="{ warn: data.ragMissCount > 0 }">
          <div class="stat-label">规则类提问未命中</div>
          <div class="stat-value">{{ data.ragMissCount }}</div>
          <div class="stat-sub">含领域词但未命中知识库，待补文档</div>
        </div>
      </div>

      <!-- 近 7 天趋势 -->
      <div class="panel-card trend-card">
        <div class="panel-head">
          <b>近 7 天运行趋势</b>
          <div class="trend-tabs">
            <button
              v-for="m in TREND_METRICS"
              :key="m.key"
              type="button"
              class="trend-tab"
              :class="{ active: trendMetric === m.key }"
              @click="trendMetric = m.key"
            >{{ m.label }}</button>
            <span class="meta trend-total">7 天合计 {{ trendTotal.toLocaleString() }}</span>
          </div>
        </div>
        <div v-if="trend && trend.points.length" class="trend-chart">
          <div v-for="p in trend.points" :key="p.date" class="trend-col" :title="`${p.date}：${p.label} 数据`">
            <div class="trend-value">{{ p[trendMetric] > 0 ? Number(p[trendMetric]).toLocaleString() : '' }}</div>
            <div class="trend-bar-wrap">
              <div
                class="trend-bar"
                :style="{ height: p[trendMetric] > 0 ? `${Math.max(4, (p[trendMetric] / trendMax) * 100)}%` : '0%' }"
              ></div>
            </div>
            <div class="trend-date">{{ p.label }}</div>
          </div>
          <div v-if="trendTotal === 0" class="trend-empty">近 7 天暂无数据</div>
        </div>
        <div v-else class="empty-hint">暂无趋势数据</div>
      </div>

      <!-- 待人工 + 模型厂商 -->
      <div class="two-col">
        <div class="panel-card">
          <div class="panel-head">
            <b>待人工会话</b>
            <button class="link" @click="goConversations('WAITING_HUMAN')">会话记录 →</button>
          </div>
          <div v-if="data.waitingConversations.length" class="wait-list">
            <div
              v-for="item in data.waitingConversations"
              :key="item.conversationNo"
              class="wait-item"
              :class="{ serving: item.status === 'HUMAN_SERVING' }"
            >
              <div class="wait-top">
                <span v-if="item.status === 'HUMAN_SERVING'" class="serving-pill">
                  <i></i>人工接待中{{ item.humanAgentName ? ` · ${item.humanAgentName}` : '' }}
                </span>
                <span v-else class="wait-pill"><i></i>用户已要求人工服务</span>
                <span class="meta">{{ item.handoffRequestedAt || item.updatedAt }}</span>
              </div>
              <div class="wait-title">{{ item.title || '新对话' }}</div>
              <div class="wait-sub">{{ waitingUser(item) }} · 会话 {{ item.conversationNo.slice(0, 12) }}…</div>
            </div>
          </div>
          <div v-else class="empty-hint">当前没有待人工会话</div>
        </div>

        <div class="panel-card">
          <div class="panel-head">
            <b>模型厂商健康度</b>
            <button class="link" @click="goProviders">模型接入 →</button>
          </div>
          <el-table v-if="data.providerHealth.length" :data="data.providerHealth" size="small">
            <el-table-column label="名称 / 模型" min-width="130">
              <template #default="{ row }">
                <div class="title">{{ row.name }}</div>
                <div class="meta mono">{{ row.model }} · 权重 {{ row.weight }}</div>
              </template>
            </el-table-column>
            <el-table-column label="成功 / 失败" width="92">
              <template #default="{ row }"><span class="mono">{{ row.successCount }} / {{ row.failureCount }}</span></template>
            </el-table-column>
            <el-table-column label="成功率" width="70">
              <template #default="{ row }"><span class="mono">{{ successRate(row) }}</span></template>
            </el-table-column>
            <el-table-column label="平均耗时" width="82">
              <template #default="{ row }">
                <span class="mono">{{ row.avgLatencyMs > 0 ? `${row.avgLatencyMs} ms` : '—' }}</span>
              </template>
            </el-table-column>
            <el-table-column label="状态" width="132">
              <template #default="{ row }">
                <span v-if="!row.enabled" class="status-pill draft">已停用</span>
                <span v-else-if="row.breakerOpen" class="breaker-pill" :title="row.lastError || ''">
                  熔断中 · 剩余 {{ cooldownText(row.cooldownRemainingMs) }}
                </span>
                <span v-else class="status-pill ok">正常</span>
              </template>
            </el-table-column>
          </el-table>
          <div v-if="data.providerHealth.length" class="panel-tip">
            连续失败 {{ data.providerFailureThreshold }} 次触发熔断，冷却 {{ data.providerCooldownSeconds }} 秒；冷却期内分流自动跳过该厂商，全部厂商熔断时兜底放行。
          </div>
          <div v-else class="empty-hint">尚未配置模型厂商</div>
        </div>
      </div>

      <!-- 工具排行 + RAG 命中排行 -->
      <div class="two-col">
        <div class="panel-card">
          <div class="panel-head"><b>工具调用排行</b></div>
          <template v-if="data.toolStats.length">
            <div v-for="item in data.toolStats" :key="item.toolName" class="bar-row">
              <span class="bar-label mono">{{ item.toolName }}</span>
              <div class="bar-track"><div class="bar-fill" :style="{ width: `${Math.max(6, (item.count / maxToolCount) * 100)}%` }"></div></div>
              <span class="bar-count">{{ item.count }}</span>
            </div>
          </template>
          <div v-else class="empty-hint">暂无工具调用记录</div>
        </div>

        <div class="panel-card">
          <div class="panel-head">
            <b>RAG 知识来源命中排行</b>
            <span class="meta">共 {{ data.ragReplyCount }} 条回答参考了知识库</span>
          </div>
          <template v-if="data.ragSourceStats.length">
            <div v-for="item in data.ragSourceStats" :key="item.title" class="bar-row">
              <span class="bar-label">{{ item.title }}</span>
              <div class="bar-track"><div class="bar-fill rag" :style="{ width: `${Math.max(6, (item.count / maxRagCount) * 100)}%` }"></div></div>
              <span class="bar-count">{{ item.count }}</span>
            </div>
          </template>
          <div v-else class="empty-hint">暂无 RAG 命中记录</div>
        </div>
      </div>

      <!-- RAG 未命中提问 + 点踩回答 -->
      <div class="two-col">
        <div class="panel-card">
          <div class="panel-head">
            <b>RAG 未命中提问</b>
            <span class="meta">有领域词但未命中知识库，共 {{ data.ragMissCount }} 次</span>
          </div>
          <div v-if="data.ragMissTop.length" class="miss-list">
            <div v-for="item in data.ragMissTop" :key="item.query" class="miss-item">
              <div class="miss-main">
                <div class="miss-query">{{ item.query }}</div>
                <div class="meta">最近一次：{{ item.lastAt || '—' }}</div>
              </div>
              <span class="miss-count">×{{ item.count }}</span>
            </div>
          </div>
          <div v-else class="empty-hint">暂无未命中提问，规则类问题都能命中知识库</div>
          <div class="panel-foot"><button class="link" @click="goKnowledge">去知识库补充文档 →</button></div>
        </div>

        <div class="panel-card">
          <div class="panel-head">
            <b>待优化问题（点踩回答）</b>
            <span class="meta">共 {{ data.feedbackDown }} 条点踩 · 最近 {{ data.negativeFeedbacks.length }} 条</span>
          </div>
          <div v-if="data.feedbackReasonStats.length" class="reason-stats">
            <div class="reason-stats-title">点踩原因分布</div>
            <div v-for="r in data.feedbackReasonStats" :key="r.reason" class="reason-row">
              <span class="reason-label">{{ r.label }}</span>
              <div class="reason-track">
                <div class="reason-fill" :style="{ width: `${Math.max(6, (r.count / maxReasonCount) * 100)}%` }"></div>
              </div>
              <span class="reason-count">{{ r.count }}</span>
            </div>
          </div>
          <div v-if="data.negativeFeedbacks.length" class="neg-list">
            <div v-for="item in data.negativeFeedbacks" :key="item.messageId" class="neg-item">
              <div class="neg-top">
                <span class="neg-pill">没用</span>
                <span class="neg-reason">{{ item.feedbackReasonLabel || '未选原因' }}</span>
                <span class="meta">{{ item.createdAt || '—' }}{{ item.providerName ? ` · ${item.providerName}` : '' }}</span>
                <button class="link" @click="goConversation(item.conversationNo)">查看会话 →</button>
              </div>
              <div class="neg-q">问：{{ item.question || '（未找到对应提问）' }}</div>
              <div class="neg-a">答：{{ item.answer || '' }}</div>
            </div>
          </div>
          <div v-else class="empty-hint">暂无点踩回答</div>
        </div>
      </div>

      <!-- 最近会话 -->
      <div class="table-card">
        <div class="panel-head table-head">
          <b>最近会话</b>
          <button class="link" @click="goConversations()">全部会话记录 →</button>
        </div>
        <el-table :data="data.recentConversations" row-key="conversationNo">
          <el-table-column label="会话号" width="170">
            <template #default="{ row }"><span class="mono">{{ row.conversationNo.slice(0, 16) }}…</span></template>
          </el-table-column>
          <el-table-column label="用户" width="120">
            <template #default="{ row }">{{ userLabel(row) }}</template>
          </el-table-column>
          <el-table-column label="首问摘要" min-width="200" show-overflow-tooltip>
            <template #default="{ row }"><div class="title">{{ row.title || '新对话' }}</div></template>
          </el-table-column>
          <el-table-column label="状态" width="170">
            <template #default="{ row }">
              <span v-if="row.status === 'WAITING_HUMAN'" class="wait-pill"><i></i>用户已要求人工服务</span>
              <span v-else-if="row.status === 'HUMAN_SERVING'" class="serving-pill"><i></i>人工接待中</span>
              <span v-else class="status-pill ok">进行中</span>
            </template>
          </el-table-column>
          <el-table-column label="消息数" width="75">
            <template #default="{ row }"><span class="mono">{{ row.messageCount }}</span></template>
          </el-table-column>
          <el-table-column label="最近厂商" width="120">
            <template #default="{ row }">{{ row.lastProviderName || '—' }}</template>
          </el-table-column>
          <el-table-column label="更新时间" width="165">
            <template #default="{ row }"><span class="meta">{{ row.updatedAt || '—' }}</span></template>
          </el-table-column>
        </el-table>
        <div v-if="!data.recentConversations.length" class="empty-hint">暂无会话记录</div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; max-width: 780px; line-height: 1.6; }

.cap-grid { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 12px; margin-bottom: 14px; }
.cap-card {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 14px 16px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 10px;
  background: var(--surface-2, #fbfaf8);
}
.cap-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.cap-title { font-size: 13px; font-weight: 600; color: var(--ink, #15181c); }
.cap-main { font-size: 22px; font-weight: 700; color: var(--ink, #15181c); line-height: 1.2; }
.cap-main small { font-size: 12px; font-weight: 400; color: var(--muted); margin-left: 4px; }
.cap-desc { display: flex; flex-wrap: wrap; gap: 6px; min-height: 24px; }
.cap-chip {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 999px;
  border: 1px solid var(--line, #e6e4df);
  background: #fff;
  color: var(--ink, #15181c);
  font-size: 11.5px;
}
.cap-chip.off { color: var(--muted); text-decoration: line-through; }
.cap-foot { font-size: 12px; margin-top: auto; }

.stat-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin-bottom: 14px; }
.stat-card {
  padding: 12px 14px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 10px;
  background: #fff;
}
.stat-card.danger { border-color: #f5c2bd; background: #fef4f2; }
.stat-card.warn { border-color: #f0d9b5; background: #fffaf0; }
.stat-label { font-size: 12px; color: var(--muted); }
.stat-value { font-size: 24px; font-weight: 700; color: var(--ink, #15181c); line-height: 1.35; font-variant-numeric: tabular-nums; }
.stat-card.danger .stat-value { color: #b42318; }
.stat-sub { font-size: 11.5px; color: var(--muted); }

.trend-card { margin-bottom: 14px; }
.trend-tabs { display: flex; align-items: center; gap: 6px; flex-wrap: wrap; }
.trend-tab {
  border: 1px solid var(--line, #e6e4df);
  background: #fff;
  border-radius: 999px;
  padding: 2px 10px;
  font-size: 12px;
  color: var(--muted);
  cursor: pointer;
  font-family: inherit;
  transition: background 0.15s ease, color 0.15s ease, border-color 0.15s ease;
}
.trend-tab:hover { border-color: var(--ink, #15181c); color: var(--ink, #15181c); }
.trend-tab.active { background: var(--ink, #15181c); border-color: var(--ink, #15181c); color: #fff; }
.trend-total { margin-left: 4px; }
.trend-chart {
  position: relative;
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 10px;
  height: 148px;
  padding: 2px 4px 0;
}
.trend-col {
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: flex-end;
  height: 100%;
  gap: 4px;
  min-width: 0;
}
.trend-value { font-size: 11px; color: var(--muted); min-height: 14px; font-variant-numeric: tabular-nums; }
.trend-bar-wrap { flex: 1; width: 100%; display: flex; align-items: flex-end; }
.trend-bar {
  width: 100%;
  max-width: 46px;
  margin: 0 auto;
  border-radius: 6px 6px 2px 2px;
  background: linear-gradient(180deg, #f07a4f, #e8552f);
  transition: height 0.25s ease;
}
.trend-date { font-size: 11.5px; color: var(--muted); white-space: nowrap; }
.trend-empty {
  position: absolute;
  inset: 0;
  display: flex;
  align-items: center;
  justify-content: center;
  color: var(--muted);
  font-size: 12.5px;
  background: rgba(255, 255, 255, 0.72);
}

.two-col { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; margin-bottom: 14px; }
.panel-card {
  padding: 14px 16px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 10px;
  background: #fff;
  min-height: 120px;
}
.panel-head { display: flex; align-items: center; justify-content: space-between; gap: 8px; margin-bottom: 10px; font-size: 13.5px; }
.panel-head b { color: var(--ink, #15181c); }
.table-head { padding: 12px 16px 0; margin-bottom: 6px; }

.wait-list { display: flex; flex-direction: column; gap: 10px; }
.wait-item { padding: 10px 12px; border-radius: 8px; background: #fef4f2; border: 1px solid #f5c2bd; }
.wait-top { display: flex; align-items: center; justify-content: space-between; gap: 8px; }
.wait-title { margin-top: 6px; font-size: 13px; color: var(--ink, #15181c); font-weight: 600; }
.wait-sub { margin-top: 3px; font-size: 12px; color: var(--muted); }
.wait-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 9px;
  border-radius: 999px;
  background: #fdecea;
  color: #b42318;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.wait-pill i { width: 6px; height: 6px; border-radius: 50%; background: #d92d20; flex: none; }
.wait-item.serving { background: #f2f7ff; border-color: #bfd6ff; }
.serving-pill {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 2px 9px;
  border-radius: 999px;
  background: #e8f1ff;
  color: #175cd3;
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.serving-pill i { width: 6px; height: 6px; border-radius: 50%; background: #175cd3; flex: none; }

.bar-row { display: grid; grid-template-columns: 140px 1fr 36px; align-items: center; gap: 10px; margin-bottom: 8px; font-size: 12px; }
.bar-label { color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bar-track { height: 8px; border-radius: 999px; background: #f1eee8; overflow: hidden; }
.bar-fill { height: 100%; border-radius: 999px; background: #15181c; opacity: 0.78; }
.bar-fill.rag { background: #e8552f; opacity: 0.8; }
.bar-count { text-align: right; color: var(--ink, #15181c); font-variant-numeric: tabular-nums; }

.breaker-pill {
  display: inline-flex;
  align-items: center;
  padding: 2px 8px;
  border-radius: 999px;
  background: #fff4e5;
  color: #b54708;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
}
.panel-tip { margin-top: 8px; font-size: 11.5px; color: var(--muted); line-height: 1.6; }
.panel-foot { margin-top: 8px; font-size: 12px; }

.miss-list { display: flex; flex-direction: column; gap: 8px; }
.miss-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding: 8px 10px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 8px;
  background: var(--surface-2, #fbfaf8);
}
.miss-main { min-width: 0; }
.miss-query { font-size: 13px; color: var(--ink, #15181c); word-break: break-word; }
.miss-count { flex: none; font-size: 12px; font-weight: 700; color: #b54708; font-variant-numeric: tabular-nums; }

.reason-stats { margin-bottom: 10px; padding: 8px 10px; border: 1px solid var(--line, #e6e4df); border-radius: 8px; background: var(--surface-2, #fbfaf8); }
.reason-stats-title { font-size: 12px; color: var(--muted); margin-bottom: 6px; }
.reason-row { display: grid; grid-template-columns: 64px 1fr 28px; align-items: center; gap: 8px; margin-bottom: 5px; font-size: 12px; }
.reason-row:last-child { margin-bottom: 0; }
.reason-label { color: var(--ink, #15181c); }
.reason-track { height: 6px; border-radius: 999px; background: #f1eee8; overflow: hidden; }
.reason-fill { height: 100%; border-radius: 999px; background: #b42318; opacity: 0.72; }
.reason-count { text-align: right; color: var(--muted); font-variant-numeric: tabular-nums; }
.neg-reason {
  padding: 1px 7px;
  border-radius: 999px;
  background: #fff4e5;
  color: #b54708;
  font-size: 11px;
  font-weight: 600;
  white-space: nowrap;
  flex: none;
}
.neg-list { display: flex; flex-direction: column; gap: 10px; }
.neg-item { padding: 9px 11px; border: 1px solid #f5c2bd; border-radius: 8px; background: #fef7f6; }
.neg-top { display: flex; align-items: center; gap: 8px; margin-bottom: 5px; }
.neg-top .link { margin-left: auto; }
.neg-pill {
  padding: 1px 8px;
  border-radius: 999px;
  background: #fdecea;
  color: #b42318;
  font-size: 11.5px;
  font-weight: 600;
  flex: none;
}
.neg-q { font-size: 12.5px; color: var(--ink, #15181c); font-weight: 600; line-height: 1.55; word-break: break-word; }
.neg-a {
  margin-top: 3px;
  font-size: 12px;
  color: var(--muted);
  line-height: 1.55;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  word-break: break-word;
}

.empty-hint { padding: 16px 4px; text-align: center; color: var(--muted); font-size: 12.5px; }

@media (max-width: 1280px) {
  .stat-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .cap-grid { grid-template-columns: 1fr; }
}
</style>
