<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import MIcon from '@/components/MIcon.vue'
import {
  SETTLEMENT_STATUS_LABEL,
  SETTLEMENT_STATUS_TONE,
  getSettlementDetail,
  listSettlements,
  type SettlementBill,
  type SettlementDetail,
} from '@/api/finance'
import { downloadXlsx } from '@/utils/download'
import { formatDate, formatDateTime, formatMoney } from '@/utils/format'

const list = ref<SettlementBill[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const activeStatus = ref('')
const period = ref<[string, string] | undefined>(undefined)
const loading = ref(false)
const exporting = ref(false)

const TABS = [{ value: '', label: '全部结算单' }, ...Object.entries(SETTLEMENT_STATUS_LABEL).map(([value, label]) => ({ value, label }))]

const detailOpen = ref(false)
const detailLoading = ref(false)
const detail = ref<SettlementDetail | null>(null)

const pages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

function params() {
  return {
    status: activeStatus.value || undefined,
    periodStart: period.value?.[0] || undefined,
    periodEnd: period.value?.[1] || undefined,
  }
}

async function load() {
  loading.value = true
  try {
    const res = await listSettlements({ ...params(), pageNum: page.value, pageSize })
    list.value = res.list || []
    total.value = res.total || 0
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}

function pickStatus(v: string) {
  if (activeStatus.value === v) return
  activeStatus.value = v
  page.value = 1
  load()
}

function onPeriod() {
  page.value = 1
  load()
}

function reset() {
  activeStatus.value = ''
  period.value = undefined
  page.value = 1
  load()
}

function go(p: number) {
  if (p < 1 || p > pages.value || p === page.value) return
  page.value = p
  load()
}

async function openDetail(row: SettlementBill) {
  detailOpen.value = true
  detailLoading.value = true
  detail.value = null
  try {
    const res = await getSettlementDetail(row.id)
    detail.value = res && typeof res === 'object' && 'id' in res ? res : null
    if (!detail.value) {
      detail.value = { ...row, items: [] } as SettlementDetail
    }
  } catch { /* 拦截器已提示 */ } finally {
    detailLoading.value = false
  }
}

async function exportStatement() {
  exporting.value = true
  try {
    const p = params()
    const range = p.periodStart || p.periodEnd ? `${p.periodStart || '不限'}_${p.periodEnd || '不限'}` : '全部账期'
    await downloadXlsx('/merchant/settlements/export', {
      periodStart: p.periodStart,
      periodEnd: p.periodEnd,
    }, `商家对账单-${range}.xlsx`)
  } finally {
    exporting.value = false
  }
}

function money(v?: number | null) {
  return formatMoney(Number(v ?? 0))
}

onMounted(load)
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">结算单</h1>
      <p class="page-desc">按账期汇总已结算订单的佣金。平台审核通过并打款后，应结金额会自动记入可提现余额。</p>
    </div>
    <div class="page-head-actions">
      <button class="btn btn-outline btn-sm" type="button" :disabled="exporting" @click="exportStatement">
        <MIcon name="download" />{{ exporting ? '导出中…' : '导出对账单' }}
      </button>
      <button class="btn btn-outline btn-sm" type="button" @click="$router.push('/finance')">
        <MIcon name="wallet" />资金总览
      </button>
    </div>
  </div>

  <section class="card">
    <div class="card-head st-head">
      <div class="tabs st-tabs" role="tablist" aria-label="结算单状态">
        <button
          v-for="t in TABS"
          :key="t.value"
          class="tab"
          :class="{ 'is-active': activeStatus === t.value }"
          type="button"
          role="tab"
          :aria-selected="activeStatus === t.value"
          @click="pickStatus(t.value)"
        >{{ t.label }}</button>
      </div>
      <div class="st-filters">
        <el-date-picker
          v-model="period"
          type="daterange"
          value-format="YYYY-MM-DD"
          range-separator="至"
          start-placeholder="账期开始日期"
          end-placeholder="账期结束日期"
          size="small"
          :clearable="true"
          @change="onPeriod"
        />
        <button v-if="activeStatus || period" class="link-btn" type="button" @click="reset">重置筛选</button>
      </div>
    </div>

    <div v-if="list.length" class="table-wrap">
      <table class="data" aria-label="结算单列表">
        <thead>
          <tr>
            <th>结算单号</th>
            <th>账期</th>
            <th class="num">订单数</th>
            <th class="num">订单总额</th>
            <th class="num">佣金</th>
            <th class="num">应结金额</th>
            <th>状态</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="b in list" :key="b.id">
            <td>
              <b class="mono bill-no">{{ b.billNo }}</b>
              <em class="sub-time">生成于 {{ formatDateTime(b.createTime) }}</em>
            </td>
            <td class="time-cell">{{ formatDate(b.periodStart) }} ~ {{ formatDate(b.periodEnd) }}</td>
            <td class="num">{{ b.orderCount }}</td>
            <td class="num">{{ money(b.orderAmount) }}</td>
            <td class="num">{{ money(b.commissionAmount) }}</td>
            <td class="num amount">{{ money(b.payableAmount ?? b.settlementAmount) }}</td>
            <td><span class="pill" :class="SETTLEMENT_STATUS_TONE[b.status] || 'gray'">{{ SETTLEMENT_STATUS_LABEL[b.status] || b.status }}</span></td>
            <td><button class="link-btn" type="button" @click="openDetail(b)">查看明细</button></td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-else-if="!loading" class="empty">
      <MIcon name="bag" />
      <b>暂无结算单</b>
      <p>订单确认收货后按账期生成结算单，平台审核并打款后入账。</p>
    </div>
    <div v-else class="empty"><p>正在加载结算单…</p></div>

    <div class="card-foot">
      <span class="pager-total">共 {{ total }} 张 · 每页 {{ pageSize }} 张</span>
      <div class="pager">
        <button class="page-btn" type="button" :disabled="page <= 1" aria-label="上一页" @click="go(page - 1)">‹</button>
        <button class="page-btn is-active" type="button" aria-current="page">{{ page }}</button>
        <span class="muted">/ {{ pages }}</span>
        <button class="page-btn" type="button" :disabled="page >= pages" aria-label="下一页" @click="go(page + 1)">›</button>
      </div>
    </div>
  </section>

  <el-dialog v-model="detailOpen" title="结算单详情" width="min(760px, 94vw)" align-center>
    <template v-if="detail">
      <div class="dt-head">
        <div>
          <div class="dt-no mono">{{ detail.billNo }}</div>
          <div class="dt-period">账期 {{ formatDate(detail.periodStart) }} ~ {{ formatDate(detail.periodEnd) }} · {{ detail.orderCount }} 笔订单</div>
        </div>
        <span class="pill" :class="SETTLEMENT_STATUS_TONE[detail.status] || 'gray'">{{ SETTLEMENT_STATUS_LABEL[detail.status] || detail.status }}</span>
      </div>

      <div class="dt-grid">
        <div><span>订单总额</span><b class="num">{{ money(detail.orderAmount) }}</b></div>
        <div><span>平台佣金</span><b class="num">{{ money(detail.commissionAmount) }}</b></div>
        <div><span>调整金额</span><b class="num">{{ money(detail.adjustmentAmount) }}</b></div>
        <div><span>应结金额</span><b class="num dt-pay">{{ money(detail.payableAmount ?? detail.settlementAmount) }}</b></div>
      </div>

      <div class="dt-meta">
        <div><span>生成时间</span><b>{{ formatDateTime(detail.createTime) }}</b></div>
        <div v-if="detail.auditTime"><span>审核时间</span><b>{{ formatDateTime(detail.auditTime) }}</b></div>
        <div v-if="detail.paidTime"><span>打款时间</span><b>{{ formatDateTime(detail.paidTime) }}</b></div>
        <div v-if="detail.payVoucher"><span>打款凭证号</span><b class="mono">{{ detail.payVoucher }}</b></div>
        <div v-if="detail.auditRemark" class="wide"><span>审核备注</span><b>{{ detail.auditRemark }}</b></div>
      </div>

      <h3 class="dt-sub">结算明细 <em>{{ detail.items?.length || 0 }} 笔</em></h3>
      <div v-if="detail.items?.length" class="dt-table">
        <table class="data" aria-label="结算明细">
          <thead>
            <tr><th>子订单号</th><th class="num">订单金额</th><th class="num">佣金</th><th class="num">应结金额</th></tr>
          </thead>
          <tbody>
            <tr v-for="it in detail.items" :key="it.id">
              <td class="mono">{{ it.orderSubNo }}</td>
              <td class="num">{{ money(it.orderAmount) }}</td>
              <td class="num">{{ money(it.commissionAmount) }}</td>
              <td class="num">{{ money(it.settlementAmount) }}</td>
            </tr>
          </tbody>
        </table>
      </div>
      <p v-else class="dt-none">该结算单暂无明细行。</p>
    </template>
    <div v-else class="dt-loading">{{ detailLoading ? '正在加载明细…' : '未能加载结算单详情' }}</div>
    <template #footer>
      <button class="btn btn-outline btn-sm" type="button" @click="detailOpen = false">关闭</button>
    </template>
  </el-dialog>
</template>

<style scoped>
.st-head { align-items: center; gap: 12px; flex-wrap: wrap; }
.st-tabs { flex-wrap: wrap; }
.st-tabs .tab { padding: 6px 10px; font-size: 12px; }
.st-filters { display: flex; align-items: center; gap: 8px; margin-left: auto; flex-wrap: wrap; }
.st-filters :deep(.el-date-editor) { --el-date-editor-width: 260px; }
.bill-no { display: block; font-size: 12.5px; font-weight: 600; color: var(--ink); }
.sub-time { display: block; font-style: normal; font-size: 11px; color: var(--muted); margin-top: 2px; }
.time-cell { white-space: nowrap; }
.amount { font-weight: 700; color: var(--ink); }
.card-foot { display: flex; align-items: center; gap: 10px; }
.card-foot .pager { margin-left: auto; }
.muted { color: var(--muted); font-size: 12px; }
.dt-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 12px; margin-bottom: 14px; }
.dt-no { font-size: 15px; font-weight: 700; color: var(--ink); }
.dt-period { font-size: 12px; color: var(--sub); margin-top: 3px; }
.dt-grid { display: grid; grid-template-columns: repeat(4, minmax(0, 1fr)); gap: 10px; margin-bottom: 14px; }
.dt-grid > div { background: var(--surface-warm); border: 1px solid var(--border); border-radius: 10px; padding: 10px 12px; }
.dt-grid span { display: block; font-size: 11px; color: var(--muted); margin-bottom: 3px; }
.dt-grid b { font-size: 14px; color: var(--ink); font-weight: 600; }
.dt-grid b.dt-pay { color: var(--primary); font-size: 16px; }
.dt-meta { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 6px 18px; font-size: 12px; margin-bottom: 16px; }
.dt-meta > div { display: flex; gap: 10px; }
.dt-meta > div.wide { grid-column: 1 / -1; }
.dt-meta span { width: 78px; flex: none; color: var(--muted); }
.dt-meta b { color: var(--ink-soft); font-weight: 500; word-break: break-all; }
.dt-sub { font-size: 13px; font-weight: 600; margin: 0 0 8px; color: var(--ink); }
.dt-sub em { font-style: normal; font-weight: 400; font-size: 11.5px; color: var(--muted); margin-left: 6px; }
.dt-table { border: 1px solid var(--border); border-radius: 10px; overflow-x: auto; }
.dt-table table.data { min-width: 480px; }
.dt-none, .dt-loading { color: var(--muted); font-size: 12.5px; padding: 16px 0; text-align: center; }
@media (max-width: 680px) {
  .st-head { align-items: stretch; flex-direction: column; }
  .st-tabs { overflow-x: auto; flex-wrap: nowrap; }
  .st-tabs .tab { flex: none; }
  .st-filters { margin-left: 0; }
  .st-filters :deep(.el-date-editor) { width: 100%; max-width: none; flex: 1 1 220px; }
  .dt-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); }
  .dt-meta { grid-template-columns: 1fr; }
  .card-foot { flex-wrap: wrap; }
  .card-foot .pager { margin-left: 0; }
}
</style>
