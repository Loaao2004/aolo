<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  getCommissionRule,
  listCommissionRecords,
  settleCommissionRecord,
  updateCommissionRule,
} from '@/api/commission'
import type { CommissionRecord, CommissionRule } from '@/api/types'
import { COMMISSION_STATUS, formatDateTime, formatMoney } from '@/utils/format'

type Filter = 'ALL' | 'PENDING' | 'SETTLED'

const rule = ref<CommissionRule | null>(null)
const ruleLoading = ref(false)
const percent = ref<number>(5)
const saving = ref(false)

const filter = ref<Filter>('ALL')
const loading = ref(false)
const rows = ref<CommissionRecord[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })

const tabs: Array<{ key: Filter; label: string }> = [
  { key: 'ALL', label: '全部' },
  { key: 'PENDING', label: '待结算' },
  { key: 'SETTLED', label: '已结算' },
]

const ruleActive = computed(() => rule.value?.status === 'NORMAL')

async function loadRule() {
  ruleLoading.value = true
  try {
    rule.value = await getCommissionRule()
    percent.value = Math.round(Number(rule.value.rate) * 1000) / 10
  } finally {
    ruleLoading.value = false
  }
}

async function saveRule() {
  const value = Number(percent.value)
  if (!Number.isFinite(value) || value < 0 || value > 100) {
    ElMessage.warning('佣金比例需在 0 到 100 之间')
    return
  }
  saving.value = true
  try {
    await updateCommissionRule(Math.round(value * 10) / 1000)
    ElMessage.success('佣金比例已更新')
    await loadRule()
  } finally {
    saving.value = false
  }
}

async function load() {
  loading.value = true
  try {
    const result = await listCommissionRecords({
      status: filter.value === 'ALL' ? undefined : filter.value,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = result.list
    page.total = result.total
  } finally {
    loading.value = false
  }
}

function pickFilter(key: Filter) {
  filter.value = key
  page.pageNum = 1
  load()
}

async function settle(row: CommissionRecord) {
  try {
    await ElMessageBox.confirm(
      `结算「${row.orderSubNo}」的佣金 ${formatMoney(row.commissionAmount)}？结算后记录不可撤回。`,
      '结算佣金',
      { confirmButtonText: '确认结算', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  await settleCommissionRecord(row.id)
  ElMessage.success('已结算')
  await load()
}

onMounted(async () => {
  await Promise.all([loadRule(), load()])
})
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Commission</span>
        <h1 class="page-title">佣金管理</h1>
      </div>
    </header>

    <div class="grid">
      <section class="card rule-card" v-loading="ruleLoading">
        <p class="section-label">平台佣金规则</p>
        <div class="rate-line">
          <el-input-number v-model="percent" :min="0" :max="100" :step="0.5" :precision="1" controls-position="right" />
          <span class="rate-unit">%</span>
        </div>
        <p class="rule-hint">按子订单实付金额计提，支付成功时自动生成记录</p>
        <div class="field-row">
          <span class="field-k">规则状态</span>
          <span class="status-pill" :class="ruleActive ? 'normal' : 'disabled'">
            <span class="dot" />{{ ruleActive ? '生效中' : rule?.status ?? '未配置' }}
          </span>
        </div>
        <div class="field-row">
          <span class="field-k">生效时间</span>
          <span class="mono muted">{{ formatDateTime(rule?.effectiveTime) }}</span>
        </div>
        <el-button type="primary" style="width: 100%; margin-top: 18px" :loading="saving" @click="saveRule">
          保存比例
        </el-button>
        <p class="rule-warn">修改只影响之后新支付的订单，历史记录按生成时比例保留。</p>
      </section>

      <section class="table-card">
        <div class="chip-row">
          <button
            v-for="tab in tabs"
            :key="tab.key"
            class="f-chip"
            :class="{ 'is-active': filter === tab.key }"
            @click="pickFilter(tab.key)"
          >
            {{ tab.label }}
          </button>
        </div>
        <el-table v-loading="loading" :data="rows" row-key="id">
          <el-table-column label="子订单 / 店铺" min-width="210">
            <template #default="{ row }">
              <div class="cell-stack">
                <span class="mono strong">{{ row.orderSubNo }}</span>
                <span class="meta">{{ row.storeName }} · {{ formatDateTime(row.createTime) }}</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="订单金额" width="105" align="right">
            <template #default="{ row }"><span class="mono nowrap">{{ formatMoney(row.orderAmount) }}</span></template>
          </el-table-column>
          <el-table-column label="佣金 / 比例" width="115" align="right">
            <template #default="{ row }">
              <div class="cell-stack end">
                <span class="mono accent nowrap">{{ formatMoney(row.commissionAmount) }}</span>
                <span class="meta">{{ (Number(row.rate) * 100).toFixed(1) }}%</span>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="100" align="center">
            <template #default="{ row }">
              <span class="status-pill" :class="row.status === 'SETTLED' ? 'settled' : 'pending'">
                <span class="dot" />{{ COMMISSION_STATUS[row.status] ?? row.status }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="80" align="center">
            <template #default="{ row }">
              <el-button v-if="row.status !== 'SETTLED'" link type="primary" @click="settle(row)">结算</el-button>
              <span v-else class="meta">—</span>
            </template>
          </el-table-column>
          <template #empty>
            <el-empty description="暂无佣金记录" :image-size="80" />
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
      </section>
    </div>
  </div>
</template>

<style scoped>
.grid {
  display: grid;
  grid-template-columns: 340px minmax(0, 1fr);
  gap: 16px;
  margin-top: 20px;
  align-items: stretch;
}

.grid .table-card {
  margin-top: 0;
  display: flex;
  flex-direction: column;
  min-height: 0;
}

.chip-row {
  height: 56px;
  padding: 0 16px;
  border-bottom: 1px solid var(--border);
  flex: none;
}

.card {
  padding: 22px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--surface);
}

.rate-line {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 6px;
}

.rate-unit {
  font-family: var(--font-display);
  font-size: 22px;
  color: var(--muted);
}

.rule-hint {
  margin: 8px 0 20px;
  font-size: 12px;
  color: var(--meta);
}

.field-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 10px 0;
  border-top: 1px solid var(--border);
  font-size: 13px;
}

.rule-warn {
  margin: 16px 0 0;
  font-size: 11px;
  line-height: 1.6;
  color: var(--meta);
}

.meta {
  font-size: 11px;
  color: var(--meta);
}

.cell-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cell-stack.end {
  align-items: flex-end;
}

.strong {
  font-weight: 600;
  color: var(--fg);
}

.nowrap {
  white-space: nowrap;
}

.meta {
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

@media (max-width: 1200px) {
  .grid {
    grid-template-columns: 1fr;
  }
}
</style>
