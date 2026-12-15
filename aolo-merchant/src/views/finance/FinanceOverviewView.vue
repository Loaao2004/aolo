<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import MIcon from '@/components/MIcon.vue'
import WithdrawDialog from '@/components/WithdrawDialog.vue'
import { useAuthStore } from '@/stores/auth'
import {
  FINANCE_WITHDRAW_PERMISSION,
  WALLET_LOG_TYPE_LABEL,
  WALLET_LOG_TYPE_TONE,
  getFinanceOverview,
  listWalletLogs,
  type FinanceOverview,
  type WalletLog,
} from '@/api/finance'
import { downloadXlsx } from '@/utils/download'
import { formatDateTime } from '@/utils/format'

const auth = useAuthStore()
const router = useRouter()
const canWithdraw = computed(() => auth.has(FINANCE_WITHDRAW_PERMISSION))

const overview = ref<FinanceOverview | null>(null)
const allLogs = ref<WalletLog[]>([])
const logs = ref<WalletLog[]>([])
const logTotal = ref(0)
const loading = ref(true)
const exporting = ref(false)
const withdrawOpen = ref(false)
const withdrawPreset = ref<'all' | ''>('')

function money(v?: number | null) {
  return `¥${Number(v ?? 0).toFixed(2)}`
}

async function load() {
  loading.value = true
  try {
    const [ov, first] = await Promise.all([
      getFinanceOverview(),
      listWalletLogs({ pageNum: 1, pageSize: 100 }),
    ])
    overview.value = ov || null
    const list = first.list || []
    logTotal.value = first.total || 0
    allLogs.value = [...list]
    const pages = Math.min(3, Math.ceil((first.total || 0) / 100))
    for (let p = 2; p <= pages; p++) {
      const res = await listWalletLogs({ pageNum: p, pageSize: 100 })
      allLogs.value.push(...(res.list || []))
    }
    logs.value = list.slice(0, 6)
  } catch { /* 拦截器已提示 */ } finally {
    loading.value = false
  }
}
onMounted(load)

/* ---------- 近 30 天收支趋势（SVG） ---------- */
const DAYS = 30
const W = 760
const H = 216
const PAD_L = 46
const PAD_R = 12
const PAD_T = 18
const PAD_B = 28
const plotW = W - PAD_L - PAD_R
const step = plotW / DAYS
const midY = (H - PAD_B + PAD_T) / 2
const halfH = (H - PAD_B - PAD_T) / 2
const BAR = Math.min(9, step * 0.38)
const r2 = (n: number) => Math.round(n * 100) / 100

function isoDay(d: Date) {
  const m = `${d.getMonth() + 1}`.padStart(2, '0')
  const day = `${d.getDate()}`.padStart(2, '0')
  return `${d.getFullYear()}-${m}-${day}`
}

interface TrendPoint { day: string; label: string; income: number; expense: number }

const trend = computed<TrendPoint[]>(() => {
  const buckets = new Map<string, { income: number; expense: number }>()
  const days: TrendPoint[] = []
  for (let i = DAYS - 1; i >= 0; i--) {
    const d = new Date()
    d.setHours(0, 0, 0, 0)
    d.setDate(d.getDate() - i)
    const key = isoDay(d)
    buckets.set(key, { income: 0, expense: 0 })
    days.push({ day: key, label: key.slice(5), income: 0, expense: 0 })
  }
  for (const l of allLogs.value) {
    const key = (l.createTime || '').slice(0, 10)
    const b = buckets.get(key)
    if (!b) continue
    const amt = Number(l.amount) || 0
    if (amt >= 0) b.income += amt
    else b.expense += -amt
  }
  for (const d of days) {
    const b = buckets.get(d.day)!
    d.income = r2(b.income)
    d.expense = r2(b.expense)
  }
  return days
})

const trendIncome = computed(() => r2(trend.value.reduce((s, p) => s + p.income, 0)))
const trendExpense = computed(() => r2(trend.value.reduce((s, p) => s + p.expense, 0)))

function niceCeil(v: number) {
  if (v <= 0) return 1
  const mag = Math.pow(10, Math.floor(Math.log10(v)))
  const n = v / mag
  const steps = [1, 1.2, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10]
  const s = steps.find((x) => n <= x + 1e-9) ?? 10
  return s * mag
}
const maxTrend = computed(() => {
  let m = 0
  for (const p of trend.value) m = Math.max(m, p.income, p.expense)
  return niceCeil(m)
})
function axisLabel(v: number) {
  if (v >= 10000) return `${(v / 10000).toFixed(v % 10000 === 0 ? 0 : 1)}万`
  return `${Math.round(v)}`
}
const cx = (i: number) => PAD_L + step * i + step / 2
const incomeY = (v: number) => midY - (v / maxTrend.value) * halfH
const expenseY = (v: number) => midY + (v / maxTrend.value) * halfH
const incomeX = (i: number) => cx(i) - BAR - 1
const expenseX = (i: number) => cx(i) + 1

/* ---------- 资金构成（环形） ---------- */
const RING_R = 46
const RING_C = 2 * Math.PI * RING_R
const composition = computed(() => {
  const o = overview.value
  const items = [
    { key: 'available', label: '可提现', amount: Number(o?.availableAmount ?? 0), color: 'var(--primary)' },
    { key: 'frozen', label: '冻结中', amount: Number(o?.frozenAmount ?? 0), color: '#c8a24a' },
    { key: 'pending', label: '待结算', amount: Number(o?.pendingSettlementAmount ?? 0), color: '#3a352f' },
  ]
  const total = items.reduce((s, i) => s + i.amount, 0)
  let acc = 0
  return {
    total,
    parts: items.map((i) => {
      const len = total > 0 ? (i.amount / total) * RING_C : 0
      const part = { ...i, len, offset: -acc }
      acc += len
      return part
    }),
  }
})

const quickLinks = [
  { path: '/finance/settlements', label: '结算单', desc: '按账期查看应结与打款', icon: 'bag' },
  { path: '/finance/withdrawals', label: '提现记录', desc: '查看申请进度与打款凭证', icon: 'credit-card' },
  { path: '/finance/commissions', label: '佣金明细', desc: '逐笔子订单的佣金状态', icon: 'tag' },
  { path: '/finance/logs', label: '资金流水', desc: '每一笔余额变动都留痕', icon: 'trending-up' },
]

function openWithdraw(preset: 'all' | '') {
  if (!canWithdraw.value) {
    ElMessage.warning('仅商家管理员可申请提现')
    return
  }
  if ((overview.value?.availableAmount ?? 0) < 1) {
    ElMessage.warning('可提现金额不足 ¥1.00，暂不可提现')
    return
  }
  withdrawPreset.value = preset
  withdrawOpen.value = true
}

async function exportStatement() {
  exporting.value = true
  try {
    await downloadXlsx('/merchant/settlements/export', {}, `商家对账单-${new Date().toISOString().slice(0, 10)}.xlsx`)
  } finally {
    exporting.value = false
  }
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">资金总览</h1>
      <p class="page-desc">已结算佣金进入可提现余额；提现申请由平台审核并打款。</p>
    </div>
    <div class="page-head-actions">
      <span v-if="loading" class="tag">加载中…</span>
      <button class="btn btn-outline btn-sm" type="button" :disabled="exporting" @click="exportStatement">
        <MIcon name="download" />{{ exporting ? '导出中…' : '导出对账单' }}
      </button>
      <button
        class="btn btn-primary btn-sm"
        :class="{ 'is-disabled': !canWithdraw }"
        type="button"
        :aria-disabled="!canWithdraw"
        :data-tip="canWithdraw ? '' : '仅商家管理员可申请提现'"
        @click="openWithdraw('')"
      >
        <MIcon name="wallet" />申请提现
      </button>
    </div>
  </div>

  <section class="kpi-grid fin-kpis" aria-label="资金指标">
    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">可提现金额</span>
        <span class="kpi-ic"><MIcon name="wallet" /></span>
      </div>
      <div class="kpi-value num"><span class="cur">¥</span>{{ (overview?.availableAmount ?? 0).toFixed(2) }}</div>
      <div class="kpi-foot">
        <span class="tag primary">可提现</span>
        {{ canWithdraw ? '可申请提现，或一键全部提现' : '当前角色仅可查看，提现需管理员' }}
      </div>
    </article>
    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">待结算金额</span>
        <span class="kpi-ic"><MIcon name="clock" /></span>
      </div>
      <div class="kpi-value num"><span class="cur">¥</span>{{ (overview?.pendingSettlementAmount ?? 0).toFixed(2) }}</div>
      <div class="kpi-foot">
        <span class="tag warn">账期结算中</span>
        平台审核并打款后自动入账
      </div>
    </article>
    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">累计收入</span>
        <span class="kpi-ic"><MIcon name="trending-up" /></span>
      </div>
      <div class="kpi-value num"><span class="cur">¥</span>{{ (overview?.totalIncome ?? 0).toFixed(2) }}</div>
      <div class="kpi-foot">
        本月入账 {{ money(overview?.monthIncome) }}
      </div>
    </article>
    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">累计提现</span>
        <span class="kpi-ic"><MIcon name="credit-card" /></span>
      </div>
      <div class="kpi-value num"><span class="cur">¥</span>{{ (overview?.totalWithdrawn ?? 0).toFixed(2) }}</div>
      <div class="kpi-foot">
        <a class="card-link" href="/finance/withdrawals" @click.prevent="router.push('/finance/withdrawals')">查看提现记录 <MIcon name="arrow-right" /></a>
      </div>
    </article>
  </section>

  <div class="dash-grid fin-grid">
    <div class="dash-col">
      <section class="card">
        <div class="card-head">
          <div class="card-title">近 30 天收支趋势<span>按资金流水发生日汇总</span></div>
          <div class="ft-legend">
            <span><i class="dot-in"></i>收入</span>
            <span><i class="dot-out"></i>支出</span>
          </div>
        </div>
        <div class="card-body">
          <div class="ft-summary">
            <div><span>近 30 天收入</span><b class="num amount">{{ money(trendIncome) }}</b></div>
            <div><span>近 30 天支出</span><b class="num amount">{{ money(trendExpense) }}</b></div>
            <div><span>流水笔数</span><b class="num">{{ logTotal }}</b></div>
          </div>
          <svg class="ft-svg" :viewBox="`0 0 ${W} ${H}`" role="img" aria-label="近 30 天收支趋势图" preserveAspectRatio="xMidYMid meet">
            <line :x1="PAD_L" :x2="W - PAD_R" :y1="midY - halfH" :y2="midY - halfH" class="ft-grid-line" />
            <line :x1="PAD_L" :x2="W - PAD_R" :y1="midY" :y2="midY" class="ft-zero" />
            <line :x1="PAD_L" :x2="W - PAD_R" :y1="midY + halfH" :y2="midY + halfH" class="ft-grid-line" />
            <text :x="PAD_L - 8" :y="midY - halfH + 4" text-anchor="end" class="ft-axis">+{{ axisLabel(maxTrend) }}</text>
            <text :x="PAD_L - 8" :y="midY + 4" text-anchor="end" class="ft-axis">0</text>
            <text :x="PAD_L - 8" :y="midY + halfH + 4" text-anchor="end" class="ft-axis">-{{ axisLabel(maxTrend) }}</text>
            <g v-for="(p, i) in trend" :key="p.day">
              <rect
                v-if="p.income > 0"
                :x="incomeX(i)"
                :y="incomeY(p.income)"
                :width="BAR"
                :height="Math.max(2, midY - incomeY(p.income))"
                rx="2"
                class="ft-bar-in"
              ><title>{{ p.day }} 收入 ¥{{ p.income.toFixed(2) }}</title></rect>
              <rect
                v-if="p.expense > 0"
                :x="expenseX(i)"
                :y="midY"
                :width="BAR"
                :height="Math.max(2, expenseY(p.expense) - midY)"
                rx="2"
                class="ft-bar-out"
              ><title>{{ p.day }} 支出 ¥{{ p.expense.toFixed(2) }}</title></rect>
              <text v-if="i % 5 === 0 || i === trend.length - 1" :x="cx(i)" :y="H - 8" text-anchor="middle" class="ft-axis">{{ p.label }}</text>
            </g>
          </svg>
          <p v-if="!loading && trendIncome === 0 && trendExpense === 0" class="ft-empty">近 30 天暂无收支记录，余额来自更早账期的历史结算。</p>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <div class="card-title">最近流水<span>共 {{ logTotal }} 笔</span></div>
          <a class="card-link" href="/finance/logs" @click.prevent="router.push('/finance/logs')">全部流水 <MIcon name="arrow-right" /></a>
        </div>
        <div v-if="logs.length" class="table-wrap">
          <table class="data" aria-label="最近资金流水">
            <thead>
              <tr>
                <th>发生时间</th>
                <th>类型</th>
                <th class="num">金额</th>
                <th class="num">变动后余额</th>
                <th class="col-hide-sm">关联单号</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="l in logs" :key="l.id">
                <td class="time-cell">{{ formatDateTime(l.createTime) }}</td>
                <td><span class="pill" :class="WALLET_LOG_TYPE_TONE[l.type] || 'gray'">{{ WALLET_LOG_TYPE_LABEL[l.type] || l.type }}</span></td>
                <td class="num amount" :class="l.amount >= 0 ? 'pos' : 'neg'">{{ l.amount >= 0 ? '+' : '−' }}¥{{ Math.abs(Number(l.amount)).toFixed(2) }}</td>
                <td class="num">{{ money(l.balanceAfter) }}</td>
                <td class="mono col-hide-sm">{{ l.refNo || '—' }}</td>
              </tr>
            </tbody>
          </table>
        </div>
        <div v-else class="empty">
          <MIcon name="trending-up" />
          <b>暂无资金流水</b>
          <p>结算单打款、提现申请与退款调整都会记录在这里。</p>
        </div>
        <div class="card-foot">
          <span>仅显示最近 6 笔</span>
          <a class="card-link" style="margin-left: auto" href="/finance/logs" @click.prevent="router.push('/finance/logs')">查看全部 <MIcon name="arrow-right" /></a>
        </div>
      </section>
    </div>

    <div class="dash-col">
      <section class="card">
        <div class="card-head">
          <div class="card-title">资金构成</div>
          <span class="tag">实时</span>
        </div>
        <div class="card-body comp">
          <svg class="comp-ring" viewBox="0 0 120 120" role="img" aria-label="资金构成环形图">
            <circle cx="60" cy="60" :r="RING_R" fill="none" stroke="var(--surface-warm)" stroke-width="14" />
            <g transform="rotate(-90 60 60)">
              <circle
                v-for="p in composition.parts"
                :key="p.key"
                cx="60"
                cy="60"
                :r="RING_R"
                fill="none"
                :stroke="p.color"
                stroke-width="14"
                :stroke-dasharray="`${p.len} ${Math.max(0, RING_C - p.len)}`"
                :stroke-dashoffset="p.offset"
              />
            </g>
            <text x="60" y="56" text-anchor="middle" class="comp-total">{{ money(overview?.availableAmount).replace('¥', '') }}</text>
            <text x="60" y="72" text-anchor="middle" class="comp-total-label">可提现（元）</text>
          </svg>
          <ul class="comp-legend">
            <li v-for="p in composition.parts" :key="p.key">
              <i :style="{ background: p.color }"></i>
              <span>{{ p.label }}</span>
              <b class="num">{{ money(p.amount) }}</b>
              <em class="num">{{ composition.total > 0 ? ((p.amount / composition.total) * 100).toFixed(1) : '0.0' }}%</em>
            </li>
          </ul>
        </div>
        <div class="card-foot">
          <MIcon name="info" />
          <span>可用余额可直接提现；待结算金额在平台审核打款后转入可用。</span>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <div class="card-title">快捷入口</div>
        </div>
        <div class="quick-list">
          <a v-for="q in quickLinks" :key="q.path" class="quick-item" :href="q.path" @click.prevent="router.push(q.path)">
            <span class="quick-ic"><MIcon :name="q.icon" /></span>
            <span class="quick-main"><b>{{ q.label }}</b><em>{{ q.desc }}</em></span>
            <MIcon name="chevron-right" />
          </a>
        </div>
      </section>

      <section class="card">
        <div class="card-head">
          <div class="card-title">提现规则</div>
          <MIcon name="shield" />
        </div>
        <ul class="rule-list">
          <li>单笔提现金额不低于 <b>¥1.00</b>，且不超过可提现余额，金额最多两位小数。</li>
          <li>同一时间最多存在 <b>1 笔</b>待审核的提现申请。</li>
          <li>提现申请需由 <b>商家管理员</b>发起（子账号需具备提现权限）。</li>
          <li>审核结果与打款进度会通过顶部通知铃告知。</li>
        </ul>
      </section>
    </div>
  </div>

  <WithdrawDialog v-model="withdrawOpen" :available="overview?.availableAmount ?? 0" :preset="withdrawPreset" @submitted="load" />
</template>

<style scoped>
.fin-kpis { margin-bottom: 16px; }
.fin-grid { gap: 16px; }
.ft-legend { display: flex; align-items: center; gap: 12px; font-size: 11.5px; color: var(--sub); }
.ft-legend span { display: inline-flex; align-items: center; gap: 5px; }
.ft-legend i { width: 8px; height: 8px; border-radius: 2px; display: inline-block; }
.ft-legend .dot-in { background: var(--primary); }
.ft-legend .dot-out { background: var(--ink-soft); opacity: .6; }
.ft-summary { display: flex; align-items: flex-end; gap: 28px; flex-wrap: wrap; margin-bottom: 4px; }
.ft-summary span { display: block; font-size: 11.5px; color: var(--muted); margin-bottom: 3px; }
.ft-summary b { font-family: var(--font-display); font-size: 22px; font-weight: 700; color: var(--ink); }
.ft-summary b.amount { font-family: inherit; font-size: 17px; }
.ft-svg { display: block; width: 100%; height: auto; margin-top: 6px; overflow: visible; }
.ft-grid-line { stroke: var(--border); stroke-width: 1; stroke-dasharray: 3 5; }
.ft-zero { stroke: var(--border-strong); stroke-width: 1; }
.ft-axis { font-size: 10.5px; fill: var(--muted); font-family: var(--font-sans); font-variant-numeric: tabular-nums; }
.ft-bar-in { fill: var(--primary); }
.ft-bar-out { fill: var(--ink-soft); opacity: .55; }
.ft-empty { margin: 10px 0 0; font-size: 12px; color: var(--muted); text-align: center; }
.pos { color: var(--success); }
.neg { color: var(--ink-soft); }
.comp { display: flex; align-items: center; gap: 18px; }
.comp-ring { width: 128px; height: 128px; flex: none; }
.comp-total { font-family: var(--font-display); font-size: 15px; font-weight: 700; fill: var(--ink); font-variant-numeric: tabular-nums; }
.comp-total-label { font-size: 7.5px; fill: var(--muted); }
.comp-legend { list-style: none; margin: 0; padding: 0; flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 10px; }
.comp-legend li { display: grid; grid-template-columns: 8px minmax(0, 1fr) auto auto; align-items: center; gap: 6px; font-size: 12px; color: var(--sub); }
.comp-legend i { width: 8px; height: 8px; border-radius: 2px; }
.comp-legend b { color: var(--ink); font-weight: 600; font-size: 12px; white-space: nowrap; }
.comp-legend em { font-style: normal; color: var(--muted); font-size: 11px; min-width: 42px; text-align: right; }
.card-foot .ic { width: 13px; height: 13px; flex: none; }
.quick-list { display: flex; flex-direction: column; padding: 4px 8px 8px; }
.quick-item { display: flex; align-items: center; gap: 10px; padding: 9px 8px; border-radius: 10px; color: var(--ink-soft); transition: background .14s; }
.quick-item:hover { background: var(--surface-warm); }
.quick-ic { width: 32px; height: 32px; flex: none; display: grid; place-items: center; border-radius: 10px; background: var(--primary-soft); color: var(--primary-deep); }
.quick-ic .ic { width: 15px; height: 15px; }
.quick-main { flex: 1; min-width: 0; display: block; }
.quick-main b { display: block; font-size: 13px; font-weight: 600; color: var(--ink); }
.quick-main em { display: block; font-style: normal; font-size: 11.5px; color: var(--muted); margin-top: 1px; }
.quick-item > .ic { width: 14px; height: 14px; color: var(--muted); }
.rule-list { margin: 0; padding: 14px 20px 16px 36px; list-style: disc; font-size: 12px; line-height: 1.85; color: var(--sub); }
.rule-list b { color: var(--ink); font-weight: 600; }
@media (max-width: 680px) {
  .ft-summary { gap: 16px; }
  .comp { flex-direction: column; align-items: stretch; }
  .comp-ring { margin: 0 auto; }
}
</style>
