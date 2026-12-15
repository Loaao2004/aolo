<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import MIcon from '@/components/MIcon.vue'
import {
  COMMISSION_STATUS_LABEL,
  COMMISSION_STATUS_TONE,
  COMMISSION_TABS,
  listMerchantCommissions,
} from '@/api/commissions'
import type { CommissionRecord } from '@/api/order-types'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const rows = ref<CommissionRecord[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = 10
const status = ref('')
const loading = ref(false)

const pages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

async function load() {
  loading.value = true
  try {
    const res = await listMerchantCommissions({
      status: status.value || undefined,
      pageNum: page.value,
      pageSize,
    })
    rows.value = res.list || []
    total.value = res.total || 0
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}
onMounted(load)

function pick(v: string) {
  if (status.value === v) return
  status.value = v
  page.value = 1
  load()
}

function go(p: number) {
  if (p < 1 || p > pages.value || p === page.value) return
  page.value = p
  load()
}

function rateText(rate?: number | null) {
  const r = Number(rate ?? 0) * 100
  return `${Number.isInteger(r) ? r : r.toFixed(1)}%`
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">佣金明细</h1>
      <p class="page-desc">平台按子订单实付金额的固定比例收取佣金。确认收货后进入结算，退款冲减的佣金标记为已冲销。</p>
    </div>
    <div class="page-head-actions">
      <button class="btn btn-outline btn-sm" type="button" @click="router.push('/finance/settlements')">
        <MIcon name="bag" />结算单
      </button>
      <button class="btn btn-outline btn-sm" type="button" @click="router.push('/finance')">
        <MIcon name="wallet" />资金总览
      </button>
    </div>
  </div>

  <section class="card">
    <div class="card-head cm-head">
      <div class="tabs cm-tabs" role="tablist" aria-label="佣金状态">
        <button
          v-for="t in COMMISSION_TABS"
          :key="t.value"
          class="tab"
          :class="{ 'is-active': status === t.value }"
          type="button"
          role="tab"
          :aria-selected="status === t.value"
          @click="pick(t.value)"
        >{{ t.label }}</button>
      </div>
      <span class="cm-hint"><MIcon name="info" />佣金 = 订单金额 × 费率；结算单打款后余额才可提现</span>
    </div>

    <div v-if="rows.length" class="table-wrap">
      <table class="data" aria-label="佣金明细列表">
        <thead>
          <tr>
            <th>子订单号</th>
            <th>入账时间</th>
            <th class="num">订单金额</th>
            <th class="num">费率</th>
            <th class="num">平台佣金</th>
            <th>状态</th>
            <th>结算时间</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="c in rows" :key="c.id">
            <td class="mono cm-no">{{ c.orderSubNo }}</td>
            <td class="time-cell">{{ formatDateTime(c.createTime) }}</td>
            <td class="num">{{ formatMoney(c.orderAmount) }}</td>
            <td class="num rate">{{ rateText(c.rate) }}</td>
            <td class="num amount">{{ formatMoney(c.commissionAmount) }}</td>
            <td><span class="pill" :class="COMMISSION_STATUS_TONE[c.status] || 'gray'">{{ COMMISSION_STATUS_LABEL[c.status] || c.status }}</span></td>
            <td class="time-cell muted">{{ c.settleTime ? formatDateTime(c.settleTime) : '—' }}</td>
          </tr>
        </tbody>
      </table>
    </div>
    <div v-else-if="!loading" class="empty">
      <MIcon name="tag" />
      <b>暂无佣金记录</b>
      <p>订单支付后生成佣金，确认收货（或发货 7 天自动确认）后进入账期结算。</p>
    </div>
    <div v-else class="empty"><p>正在加载佣金明细…</p></div>

    <div class="card-foot">
      <span class="pager-total">共 {{ total }} 笔 · 每页 {{ pageSize }} 笔</span>
      <div class="pager">
        <button class="page-btn" type="button" :disabled="page <= 1" aria-label="上一页" @click="go(page - 1)">‹</button>
        <button class="page-btn is-active" type="button" aria-current="page">{{ page }}</button>
        <span class="muted">/ {{ pages }}</span>
        <button class="page-btn" type="button" :disabled="page >= pages" aria-label="下一页" @click="go(page + 1)">›</button>
      </div>
    </div>
  </section>
</template>

<style scoped>
.cm-head { align-items: center; gap: 12px; flex-wrap: wrap; }
.cm-tabs { flex-wrap: wrap; }
.cm-tabs .tab { padding: 6px 10px; font-size: 12px; }
.cm-hint { margin-left: auto; display: inline-flex; align-items: center; gap: 4px; font-size: 11.5px; color: var(--muted); }
.cm-hint .ic { width: 13px; height: 13px; }
.cm-no { font-size: 12px; white-space: nowrap; }
.time-cell { white-space: nowrap; font-size: 12px; }
.amount { font-weight: 700; color: var(--ink); }
.rate { color: var(--sub); }
.muted { color: var(--muted); font-size: 12px; }
.card-foot { display: flex; align-items: center; gap: 10px; }
.card-foot .pager { margin-left: auto; }
@media (max-width: 680px) {
  .cm-head { align-items: stretch; flex-direction: column; }
  .cm-tabs { overflow-x: auto; flex-wrap: nowrap; }
  .cm-tabs .tab { flex: none; }
  .cm-hint { margin-left: 0; white-space: normal; align-items: flex-start; }
  .card-foot { flex-wrap: wrap; }
  .card-foot .pager { margin-left: 0; }
}
</style>
