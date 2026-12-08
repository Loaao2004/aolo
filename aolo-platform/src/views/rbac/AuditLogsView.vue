<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { listAuditLogs, type AuditLog } from '@/api/rbac'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const rows = ref<AuditLog[]>([])
const keyword = ref('')
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })

const detail = reactive({ open: false, row: null as AuditLog | null })

const methodTone: Record<string, string> = {
  POST: 'pending',
  PUT: 'pending',
  PATCH: 'pending',
  DELETE: 'rejected',
}

function prettyBody(body: string) {
  if (!body) return '—'
  try {
    return JSON.stringify(JSON.parse(body), null, 2)
  } catch {
    return body
  }
}

async function load() {
  loading.value = true
  try {
    const result = await listAuditLogs({
      keyword: keyword.value.trim() || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = result.list
    page.total = result.total
  } finally {
    loading.value = false
  }
}

function search() {
  page.pageNum = 1
  load()
}

function openDetail(row: AuditLog) {
  detail.row = row
  detail.open = true
}

onMounted(load)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Audit</span>
        <h1 class="page-title">审计日志</h1>
        <p class="page-sub">平台写操作（POST/PUT/DELETE/PATCH）自动留痕，密码字段已脱敏。</p>
      </div>
      <div class="page-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索账号 / 路径 / 动作"
          clearable
          style="width: 240px"
          @keyup.enter="search"
          @clear="search"
        />
        <el-button :loading="loading" @click="search">查询</el-button>
      </div>
    </header>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" row-key="id" @row-click="openDetail">
        <el-table-column label="时间" width="170">
          <template #default="{ row }"><span class="mono muted">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="操作人" width="150">
          <template #default="{ row }">
            <div class="cell-stack">
              <span class="strong">{{ row.username }}</span>
              <span class="mono meta">{{ row.roleKey }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="方法" width="90" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="methodTone[row.method] ?? 'ok'">{{ row.method }}</span>
          </template>
        </el-table-column>
        <el-table-column label="路径" min-width="260">
          <template #default="{ row }"><span class="mono path">{{ row.path }}</span></template>
        </el-table-column>
        <el-table-column label="动作" width="130">
          <template #default="{ row }"><span class="mono muted">{{ row.action }}</span></template>
        </el-table-column>
        <el-table-column label="结果" width="100" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="row.statusCode === 200 ? 'ok' : 'bad'">{{ row.statusCode }}</span>
          </template>
        </el-table-column>
        <el-table-column label="耗时" width="90" align="right">
          <template #default="{ row }"><span class="mono muted">{{ row.durationMs }} ms</span></template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无审计记录" :image-size="80" />
        </template>
      </el-table>

      <div v-if="page.total > 0" class="pager">
        <el-pagination
          v-model:current-page="page.pageNum"
          v-model:page-size="page.pageSize"
          :total="page.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="page.pageNum = 1; load()"
        />
      </div>
    </div>

    <el-drawer v-model="detail.open" title="审计详情" size="520px">
      <template v-if="detail.row">
        <div class="kv">
          <div class="kv-row"><span>时间</span><b class="mono">{{ formatDateTime(detail.row.createTime) }}</b></div>
          <div class="kv-row"><span>操作人</span><b>{{ detail.row.username }}（{{ detail.row.roleKey }}）</b></div>
          <div class="kv-row"><span>请求</span><b class="mono">{{ detail.row.method }} {{ detail.row.path }}</b></div>
          <div class="kv-row"><span>动作</span><b class="mono">{{ detail.row.action }}</b></div>
          <div class="kv-row"><span>结果</span><b>{{ detail.row.statusCode }}{{ detail.row.errorMsg ? ` · ${detail.row.errorMsg}` : '' }}</b></div>
          <div class="kv-row"><span>IP / 耗时</span><b class="mono">{{ detail.row.ip }} · {{ detail.row.durationMs }} ms</b></div>
        </div>
        <p class="section-label">请求体（敏感字段脱敏）</p>
        <pre class="code-block">{{ prettyBody(detail.row.requestBody) }}</pre>
      </template>
    </el-drawer>
  </div>
</template>

<style scoped>
.page-sub {
  margin: 6px 0 0;
  color: var(--muted);
  font-size: 13px;
}

.cell-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.strong {
  font-weight: 600;
  color: var(--fg);
}

.meta {
  font-size: 11px;
  color: var(--meta);
}

.path {
  font-size: 12px;
  word-break: break-all;
}

.kv {
  display: grid;
  gap: 10px;
  margin-bottom: 18px;
}

.kv-row {
  display: flex;
  justify-content: space-between;
  gap: 16px;
  font-size: 13px;
  color: var(--muted);
  padding-bottom: 10px;
  border-bottom: 1px dashed var(--border);
}

.kv-row b {
  color: var(--fg);
  font-weight: 600;
  text-align: right;
  word-break: break-all;
}

.section-label {
  font-size: 11px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--meta);
  margin: 0 0 8px;
}

.code-block {
  margin: 0;
  padding: 14px;
  border-radius: var(--radius-sm);
  background: #14171a;
  color: #e6e9ec;
  font-family: var(--font-mono);
  font-size: 12px;
  line-height: 1.6;
  white-space: pre-wrap;
  word-break: break-all;
  max-height: 420px;
  overflow: auto;
}
</style>
