<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { getAgentOverview, type AgentOverview, type AgentWaitingItem } from '@/api/agent'

const router = useRouter()
const loading = ref(false)
const data = ref<AgentOverview | null>(null)

async function load() {
  loading.value = true
  try {
    data.value = await getAgentOverview()
  } finally {
    loading.value = false
  }
}

const maxToolCount = computed(() => Math.max(1, ...(data.value?.toolStats || []).map((i) => i.count)))
const maxRagCount = computed(() => Math.max(1, ...(data.value?.ragSourceStats || []).map((i) => i.count)))
const totalTokens = computed(() => (data.value ? data.value.promptTokens + data.value.completionTokens : 0))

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
          <div class="stat-sub">用户已要求人工服务</div>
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
      </div>

      <!-- 待人工 + 模型厂商 -->
      <div class="two-col">
        <div class="panel-card">
          <div class="panel-head">
            <b>待人工会话</b>
            <button class="link" @click="goConversations('WAITING_HUMAN')">会话记录 →</button>
          </div>
          <div v-if="data.waitingConversations.length" class="wait-list">
            <div v-for="item in data.waitingConversations" :key="item.conversationNo" class="wait-item">
              <div class="wait-top">
                <span class="wait-pill"><i></i>用户已要求人工服务</span>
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
            <b>模型厂商状态</b>
            <button class="link" @click="goProviders">模型接入 →</button>
          </div>
          <el-table v-if="data.providers.length" :data="data.providers" size="small">
            <el-table-column label="名称" min-width="110">
              <template #default="{ row }"><span class="title">{{ row.name }}</span></template>
            </el-table-column>
            <el-table-column label="模型" min-width="120">
              <template #default="{ row }"><span class="mono">{{ row.model }}</span></template>
            </el-table-column>
            <el-table-column label="权重" width="60">
              <template #default="{ row }"><span class="mono">{{ row.weight }}</span></template>
            </el-table-column>
            <el-table-column label="状态" width="85">
              <template #default="{ row }">
                <span class="status-pill" :class="row.enabled ? 'ok' : 'draft'">{{ row.enabled ? '已启用' : '已停用' }}</span>
              </template>
            </el-table-column>
          </el-table>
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

.stat-grid { display: grid; grid-template-columns: repeat(6, minmax(0, 1fr)); gap: 10px; margin-bottom: 14px; }
.stat-card {
  padding: 12px 14px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 10px;
  background: #fff;
}
.stat-card.danger { border-color: #f5c2bd; background: #fef4f2; }
.stat-label { font-size: 12px; color: var(--muted); }
.stat-value { font-size: 24px; font-weight: 700; color: var(--ink, #15181c); line-height: 1.35; font-variant-numeric: tabular-nums; }
.stat-card.danger .stat-value { color: #b42318; }
.stat-sub { font-size: 11.5px; color: var(--muted); }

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

.bar-row { display: grid; grid-template-columns: 140px 1fr 36px; align-items: center; gap: 10px; margin-bottom: 8px; font-size: 12px; }
.bar-label { color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.bar-track { height: 8px; border-radius: 999px; background: #f1eee8; overflow: hidden; }
.bar-fill { height: 100%; border-radius: 999px; background: #15181c; opacity: 0.78; }
.bar-fill.rag { background: #e8552f; opacity: 0.8; }
.bar-count { text-align: right; color: var(--ink, #15181c); font-variant-numeric: tabular-nums; }

.empty-hint { padding: 16px 4px; text-align: center; color: var(--muted); font-size: 12.5px; }

@media (max-width: 1280px) {
  .stat-grid { grid-template-columns: repeat(3, minmax(0, 1fr)); }
  .cap-grid { grid-template-columns: 1fr; }
}
</style>
