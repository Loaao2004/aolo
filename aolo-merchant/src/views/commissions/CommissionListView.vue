<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { Coin, Refresh } from '@element-plus/icons-vue'
import { COMMISSION_STATUS_LABEL, listMerchantCommissions } from '@/api/commissions'
import type { CommissionRecord } from '@/api/order-types'
import { formatDateTime, formatMoney } from '@/utils/format'

const loading = ref(false)
const rows = ref<CommissionRecord[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const status = ref('')

const tabs = [
  { value: '', label: '全部' },
  { value: 'PENDING', label: '待结算' },
  { value: 'SETTLED', label: '已结算' },
]

async function load() {
  loading.value = true
  try {
    const res = await listMerchantCommissions({
      status: status.value || undefined,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

onMounted(load)

function pick(value: string) {
  status.value = value
  pageNum.value = 1
  load()
}

function refresh() {
  pageNum.value = 1
  load()
}

function percent(rate: number) {
  if (rate === null || rate === undefined) return '—'
  return `${(Number(rate) * 100).toFixed(1)}%`
}
</script>

<template>
  <div class="page">
    <div class="page-head" style="display: flex; align-items: flex-end; justify-content: space-between">
      <div>
        <h1>佣金记录</h1>
        <p>订单支付后按平台佣金比例生成，结算由平台操作，本页只读。</p>
      </div>
      <el-button :icon="Refresh" @click="refresh">刷新</el-button>
    </div>

    <div class="filters">
      <div class="chips">
        <button v-for="tab in tabs" :key="tab.value" class="f-chip" :class="{ on: status === tab.value }" @click="pick(tab.value)">
          {{ tab.label }}
        </button>
      </div>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" style="width: 100%">
        <el-table-column label="子订单号" min-width="182">
          <template #default="{ row }"><span class="mono">{{ row.orderSubNo }}</span></template>
        </el-table-column>
        <el-table-column label="店铺" min-width="140">
          <template #default="{ row }">{{ row.storeName || '—' }}</template>
        </el-table-column>
        <el-table-column label="订单金额" width="110">
          <template #default="{ row }"><span class="money">{{ formatMoney(row.orderAmount) }}</span></template>
        </el-table-column>
        <el-table-column label="佣金比例" width="88">
          <template #default="{ row }">{{ percent(row.rate) }}</template>
        </el-table-column>
        <el-table-column label="佣金" width="100">
          <template #default="{ row }"><span class="money">{{ formatMoney(row.commissionAmount) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="92">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === 'SETTLED' ? 'ok' : 'warn'">
              {{ COMMISSION_STATUS_LABEL[row.status] || row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="结算时间" width="158">
          <template #default="{ row }"><span class="mono sub">{{ formatDateTime(row.settleTime) }}</span></template>
        </el-table-column>
        <el-table-column label="生成时间" width="158">
          <template #default="{ row }"><span class="mono sub">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <template #empty>
          <div class="empty">
            <el-icon :size="26"><Coin /></el-icon>
            <span>暂无佣金记录，订单支付后会自动生成</span>
          </div>
        </template>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="refresh"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.filters { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.chips { display: flex; gap: 8px; }
.f-chip { border: 1px solid var(--border); background: #fff; color: var(--muted); border-radius: 999px; padding: 6px 14px; font-size: 12.5px; cursor: pointer; }
.f-chip.on { background: var(--fg); color: #fff; border-color: var(--fg); }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 11.5px; }
.sub { color: var(--meta); font-size: 12px; }
.money { color: var(--accent-deep); font-weight: 600; }
.pager { padding: 12px 14px; display: flex; justify-content: flex-end; }
.empty { display: flex; flex-direction: column; align-items: center; gap: 8px; color: var(--meta); padding: 30px 0; font-size: 13px; }
</style>
