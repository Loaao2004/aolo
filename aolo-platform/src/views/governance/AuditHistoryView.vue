<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { listAuditHistory, type AuditHistoryRow } from '@/api/governance'
import { formatDateTime } from '@/utils/format'

type BizType = 'MERCHANT' | 'PRODUCT'

const bizType = ref<BizType>('MERCHANT')
const keyword = ref('')
const action = ref('')
const loading = ref(false)
const rows = ref<AuditHistoryRow[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })

const actionLabel: Record<string, string> = {
  APPROVE: '审核通过',
  REJECT: '审核驳回',
  FORCE_OFF_SHELF: '违规强制下架',
}

function actionTone(actionKey: string) {
  if (actionKey === 'APPROVE') return 'approved'
  if (actionKey === 'REJECT' || actionKey === 'FORCE_OFF_SHELF') return 'rejected'
  return 'pending'
}

async function load() {
  loading.value = true
  try {
    const result = await listAuditHistory({
      bizType: bizType.value,
      action: action.value.trim() || undefined,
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

function switchType(type: BizType) {
  bizType.value = type
  page.pageNum = 1
  load()
}

function search() {
  page.pageNum = 1
  load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Review</span>
        <h1 class="page-title">审核历史</h1>
        <p class="page-sub">商家审核、商品审核与违规下架的操作留痕，仅记录上线后的新操作。</p>
      </div>
    </header>

    <div class="toolbar-row">
      <div class="chip-row">
        <button class="f-chip" :class="{ 'is-active': bizType === 'MERCHANT' }" @click="switchType('MERCHANT')">商家审核</button>
        <button class="f-chip" :class="{ 'is-active': bizType === 'PRODUCT' }" @click="switchType('PRODUCT')">商品审核</button>
      </div>
      <div class="toolbar-actions">
        <el-input
          v-model="action"
          placeholder="动作（如 APPROVE / REJECT / FORCE_OFF_SHELF）"
          clearable
          style="width: 300px"
          @keyup.enter="search"
          @clear="search"
        />
        <el-input
          v-model="keyword"
          placeholder="编号 / 名称关键字"
          clearable
          style="width: 200px"
          @keyup.enter="search"
          @clear="search"
        />
        <el-button @click="search">查询</el-button>
      </div>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" row-key="bizId">
        <el-table-column label="业务" min-width="220">
          <template #default="{ row }">
            <div class="cell-stack">
              <span class="strong">{{ row.bizName || row.bizNo || `#${row.bizId}` }}</span>
              <span class="mono meta">{{ row.bizNo }} · ID {{ row.bizId }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="动作" width="150" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="actionTone(row.action)">{{ actionLabel[row.action] ?? row.action }}</span>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="260">
          <template #default="{ row }">
            <span class="muted remark">{{ row.remark || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作人" width="140">
          <template #default="{ row }"><span>{{ row.operatorName || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="时间" width="170" align="center">
          <template #default="{ row }"><span class="mono muted">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无审核历史" :image-size="80" />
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
  </div>
</template>

<style scoped>
.page-sub {
  margin: 6px 0 0;
  color: var(--muted);
  font-size: 13px;
}

.toolbar-actions {
  display: flex;
  gap: 8px;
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

.remark {
  font-size: 13px;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}
</style>
