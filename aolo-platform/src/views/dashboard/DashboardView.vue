<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import AppIcon from '@/components/AppIcon.vue'
import { getCategoryTree } from '@/api/category'
import type { Category } from '@/api/types'
import { useOverviewStore } from '@/stores/overview'

const overview = useOverviewStore()
const categories = ref<Category[]>([])
const refreshing = ref(false)

const dashboard = computed(() => overview.dashboard)

/* ---------- 日期与口径 ---------- */
const WEEK = ['周日', '周一', '周二', '周三', '周四', '周五', '周六']
const now = new Date()
const todayLabel = `${now.getFullYear()} 年 ${now.getMonth() + 1} 月 ${now.getDate()} 日（${WEEK[now.getDay()]}）`
const updatedAt = ref('—')

function markUpdated() {
  const d = new Date()
  const p = (n: number) => String(n).padStart(2, '0')
  updatedAt.value = `${p(d.getHours())}:${p(d.getMinutes())}`
}

/* ---------- KPI ---------- */
function money0(value?: number | null) {
  if (value === null || value === undefined) return '—'
  return Number(value).toLocaleString('zh-CN', { maximumFractionDigits: 0 })
}

const trend = computed(() => dashboard.value?.trend ?? [])

/** 趋势区间（后端当前只给 7 天）累计；不谎称「本月」，口径与 label 保持一致 */
const lastPoint = computed(() => trend.value[trend.value.length - 1])

/** 趋势区间（近 N 天）累计，与「本月」口径分开写，避免看着同一数字两处不同名 */
const rangeGmv = computed(() => trend.value.reduce((sum, point) => sum + point.salesAmount, 0))
const rangeOrders = computed(() => trend.value.reduce((sum, point) => sum + point.orderCount, 0))
const rangeAvg = computed(() => (trend.value.length ? Math.round(rangeGmv.value / trend.value.length) : 0))

/* ---------- 交易趋势（内联 SVG，无图表库） ---------- */
function niceCeil(value: number) {
  if (value <= 0) return 1
  const exponent = Math.floor(Math.log10(value))
  const base = Math.pow(10, exponent)
  for (const factor of [1, 2, 2.5, 5, 10]) {
    const candidate = factor * base
    if (value <= candidate * 4) return candidate * 4
  }
  return value
}

const chart = computed(() => {
  const points = trend.value
  if (!points.length) return null
  const W = 780
  const H = 214
  const L = 44
  const R = 8
  const T = 14
  const B = 26
  const innerW = W - L - R
  const innerH = H - T - B
  const peak = Math.max(...points.map((point) => point.salesAmount), 1)
  const maxSale = niceCeil(peak)
  const step = innerW / points.length
  const barW = Math.min(24, step * 0.5)
  const y = (value: number) => T + innerH - (value / maxSale) * innerH

  const bars = points.map((point, index) => {
    const cx = L + step * index + step / 2
    return {
      date: point.statDate.slice(5),
      fullDate: point.statDate,
      amount: point.salesAmount,
      orders: point.orderCount,
      x: cx - barW / 2,
      cx,
      y: y(point.salesAmount),
      height: Math.max(1, (point.salesAmount / maxSale) * innerH),
      isToday: index === points.length - 1,
    }
  })

  const grid = [0, 0.25, 0.5, 0.75, 1].map((ratio) => ({
    value: maxSale * ratio,
    y: y(maxSale * ratio),
  }))

  const ma = points
    .map((_point, index) => {
      if (index < 6) return null
      const window = points.slice(index - 6, index + 1)
      const avg = window.reduce((sum, item) => sum + item.salesAmount, 0) / window.length
      return { x: L + step * index + step / 2, y: y(avg) }
    })
    .filter((item): item is { x: number; y: number } => item !== null)

  return {
    W,
    H,
    maxSale,
    bars,
    grid,
    ma,
    line: ma.map((item) => `${item.x.toFixed(1)},${item.y.toFixed(1)}`).join(' '),
    baseY: T + innerH,
    axisLabel: (value: number) =>
      value >= 10000
        ? `${Number((value / 10000).toFixed(1))}万`
        : value === 0
          ? '0'
          : `${Math.round(value / 1000)}k`,
  }
})

const peakPoint = computed(() => trend.value.reduce((max, point) => (point.salesAmount > max.salesAmount ? point : max), trend.value[0]))
const lowPoint = computed(() => trend.value.reduce((min, point) => (point.salesAmount < min.salesAmount ? point : min), trend.value[0]))

/* ---------- 待办中心 ---------- */
const todos = computed(() => [
  { path: '/merchants', label: '商家入驻待审', desc: '24 小时内出结论', count: overview.merchantPending, tone: 'primary', icon: 'building' },
  { path: '/product-audits', label: '商品待审核', desc: '主图 / 极限词 / 类目', count: overview.productPending, tone: 'warn', icon: 'clipboard' },
  { path: '/after-sales', label: '售后待处理', desc: '仲裁与退款重试', count: overview.afterSalePending, tone: 'danger', icon: 'scale' },
  { path: '/penalties', label: '违规待处理', desc: '处罚与申诉', count: overview.penaltyPending, tone: 'ok', icon: 'ban' },
])

/* ---------- 类目结构 ---------- */
const categoryStat = computed(() => {
  const l1 = categories.value
  const l2 = l1.reduce((sum, item) => sum + (item.children?.length ?? 0), 0)
  const l3 = l1.reduce(
    (sum, item) => sum + (item.children ?? []).reduce((inner, child) => inner + (child.children?.length ?? 0), 0),
    0,
  )
  const top = [...l1].sort((a, b) => (b.children?.length ?? 0) - (a.children?.length ?? 0)).slice(0, 5)
  const max = Math.max(1, ...top.map((item) => item.children?.length ?? 0))
  return {
    total: l1.length + l2 + l3,
    levels: [
      { label: '一级类目', value: l1.length },
      { label: '二级类目', value: l2 },
      { label: '三级类目', value: l3 },
    ],
    top: top.map((item) => ({
      id: item.id,
      name: item.name,
      count: item.children?.length ?? 0,
      percent: Math.round(((item.children?.length ?? 0) / max) * 100),
    })),
  }
})

/* ---------- 治理动态 ---------- */
const ACTION_TONE: Record<string, { tone: string; icon: string }> = {
  APPROVE: { tone: 'ok', icon: 'check-circle' },
  PASS: { tone: 'ok', icon: 'check-circle' },
  REJECT: { tone: 'warn', icon: 'x-circle' },
  FORCE_OFF_SHELF: { tone: 'danger', icon: 'ban' },
  FREEZE: { tone: 'danger', icon: 'ban' },
}

function feedTone(action?: string) {
  return ACTION_TONE[action ?? ''] ?? { tone: '', icon: 'info' }
}

function relativeTime(value?: string) {
  if (!value) return '—'
  const time = new Date(value).getTime()
  if (Number.isNaN(time)) return value
  const diff = Date.now() - time
  if (diff < 60_000) return '刚刚'
  if (diff < 3_600_000) return `${Math.floor(diff / 60_000)} 分钟前`
  if (diff < 86_400_000) return `${Math.floor(diff / 3_600_000)} 小时前`
  if (diff < 172_800_000) return '昨天'
  return `${Math.floor(diff / 86_400_000)} 天前`
}

/* ---------- 数据加载 ---------- */
async function refresh() {
  refreshing.value = true
  try {
    await overview.load(true)
    categories.value = await getCategoryTree()
    markUpdated()
  } finally {
    refreshing.value = false
  }
}

onMounted(async () => {
  await overview.load()
  markUpdated()
  try {
    categories.value = await getCategoryTree()
  } catch {
    categories.value = []
  }
})

/* ---------- 导出日报（前端生成 CSV，无后端导出接口） ---------- */
function exportCsv() {
  const rows: string[][] = [['日期', '订单数', '销售额（元）']]
  trend.value.forEach((point) => rows.push([point.statDate, String(point.orderCount), point.salesAmount.toFixed(2)]))
  rows.push(['区间合计', String(rangeOrders.value), rangeGmv.value.toFixed(2)])
  const csv = rows.map((row) => row.join(',')).join('\r\n')
  const blob = new Blob([`\uFEFF${csv}`], { type: 'text/csv;charset=utf-8' })
  const url = URL.createObjectURL(blob)
  const link = document.createElement('a')
  link.href = url
  link.download = `aolo-dashboard-${now.getFullYear()}${String(now.getMonth() + 1).padStart(2, '0')}${String(now.getDate()).padStart(2, '0')}.csv`
  link.click()
  URL.revokeObjectURL(url)
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">数据看板</h1>
        <p class="page-sub">
          {{ todayLabel }} · 平台 {{ dashboard?.merchantTotal ?? 0 }} 家商户，{{
            dashboard?.merchantApproved ?? 0
          }}
          家营业中 · 数据更新 {{ updatedAt }}（T+0 口径）
        </p>
      </div>
      <div class="page-actions">
        <span class="tag">近 {{ trend.length || 14 }} 天</span>
        <button class="btn-outline" type="button" :disabled="refreshing" @click="refresh">
          <AppIcon name="trending-up" :size="14" />
          {{ refreshing ? '刷新中' : '刷新' }}
        </button>
        <button class="btn-outline" type="button" @click="exportCsv">
          <AppIcon name="download" :size="14" />
          导出日报
        </button>
      </div>
    </div>

    <!-- KPI -->
    <section class="kpi-grid" aria-label="核心指标">
      <article class="kpi is-accent">
        <div class="kpi-top">
          <span class="kpi-label">近 {{ trend.length || 7 }} 天 GMV</span>
          <span class="kpi-ic"><AppIcon name="wallet" :size="14" /></span>
        </div>
        <div class="kpi-value num"><span class="cur">¥</span>{{ money0(rangeGmv) }}</div>
        <div class="kpi-foot">
          <span class="tag primary">今日 ¥{{ money0(lastPoint?.salesAmount) }}</span>
          日均 ¥{{ money0(rangeAvg) }}<span class="foot-optional"> · 区间 {{ rangeOrders }} 单</span>
        </div>
      </article>

      <article class="kpi">
        <div class="kpi-top">
          <span class="kpi-label">今日订单</span>
          <span class="kpi-ic"><AppIcon name="truck" :size="14" /></span>
        </div>
        <div class="kpi-value num">{{ dashboard?.orderToday ?? 0 }}<span class="unit">单</span></div>
        <div class="kpi-foot">
          累计订单 {{ money0(dashboard?.orderTotal) }} 单<span class="foot-optional"> · 近 {{ trend.length || 7 }} 天 {{ rangeOrders }} 单</span>
        </div>
      </article>

      <article class="kpi">
        <div class="kpi-top">
          <span class="kpi-label">在营商家</span>
          <span class="kpi-ic"><AppIcon name="building" :size="14" /></span>
        </div>
        <div class="kpi-value num">{{ dashboard?.merchantApproved ?? 0 }}<span class="unit">家</span></div>
        <div class="kpi-foot">
          <span class="tag warn">待审核 {{ overview.merchantPending }}</span>
          累计商家 {{ dashboard?.merchantTotal ?? 0 }} 家<span class="foot-optional"> · 冻结 {{ dashboard?.merchantDisabled ?? 0 }}</span>
        </div>
      </article>

      <article class="kpi">
        <div class="kpi-top">
          <span class="kpi-label">待处理售后</span>
          <span class="kpi-ic"><AppIcon name="scale" :size="14" /></span>
        </div>
        <div class="kpi-value num">{{ overview.afterSalePending }}<span class="unit">单</span></div>
        <div class="kpi-foot">
          <span class="tag primary">待办合计 {{ overview.todoTotal }}</span>
          <span class="foot-optional">商家 / 商品 / 违规见待办中心</span>
        </div>
      </article>
    </section>

    <div class="dash-grid">
      <div class="dash-col">
        <!-- 交易趋势 -->
        <section class="card" aria-labelledby="trend-title">
          <div class="card-head">
            <h2 id="trend-title" class="card-title">
              交易趋势 <span>近 {{ trend.length || 14 }} 天 · 按主订单实付金额</span>
            </h2>
            <div class="legend">
              <span><i />每日 GMV</span>
              <span><i class="line" />7 日移动平均</span>
            </div>
          </div>
          <div class="card-body">
            <div class="chart-head">
              <div class="chart-sum">
                <b class="num">¥{{ money0(rangeGmv) }}</b>
                <span>
                  区间累计 · 日均 <b class="num">¥{{ money0(rangeAvg) }}</b> ·
                  <b class="num">{{ rangeOrders }}</b> 单
                </span>
              </div>
              <div class="sub chart-peak">
                <template v-if="peakPoint && lowPoint">
                  峰值 {{ peakPoint.statDate }} ¥{{ money0(peakPoint.salesAmount) }} · 谷值
                  {{ lowPoint.statDate }} ¥{{ money0(lowPoint.salesAmount) }}
                </template>
              </div>
            </div>

            <div v-if="chart" class="chart-wrap">
              <svg :viewBox="`0 0 ${chart.W} ${chart.H}`" role="img" aria-label="近 14 天平台 GMV 柱状图与 7 日移动平均线">
                <line
                  v-for="line in chart.grid"
                  :key="`g-${line.y}`"
                  class="chart-grid"
                  :x1="44"
                  :x2="chart.W - 8"
                  :y1="line.y"
                  :y2="line.y"
                />
                <text
                  v-for="line in chart.grid"
                  :key="`t-${line.y}`"
                  class="chart-axis"
                  :x="36"
                  :y="line.y + 3"
                  text-anchor="end"
                >
                  {{ chart.axisLabel(line.value) }}
                </text>

                <rect
                  v-for="bar in chart.bars"
                  :key="bar.fullDate"
                  class="chart-bar"
                  :class="{ 'is-today': bar.isToday }"
                  :x="bar.x"
                  :y="bar.y"
                  :width="Math.min(24, (chart.W - 52) / (chart.bars.length || 1) / 2)"
                  :height="bar.height"
                  rx="2"
                >
                  <title>{{ bar.fullDate }} ¥{{ money0(bar.amount) }} · {{ bar.orders }} 单</title>
                </rect>

                <text
                  v-for="bar in chart.bars"
                  :key="`d-${bar.fullDate}`"
                  class="chart-axis"
                  :x="bar.cx"
                  :y="chart.H - 8"
                  text-anchor="middle"
                >
                  {{ bar.date }}
                </text>

                <polyline v-if="chart.ma.length > 1" class="chart-line" :points="chart.line" />
                <circle v-for="(point, index) in chart.ma" :key="`m-${index}`" class="chart-dot" :cx="point.x" :cy="point.y" r="2.4" />
              </svg>
              <p class="chart-note">柱：每日 GMV　线：7 日移动平均（抹平周末波动）　单位：元</p>
            </div>
            <div v-else class="empty-state">
              <AppIcon name="trending-up" :size="28" />
              <b>暂无成交趋势数据</b>
              <span>近 14 天没有已支付订单统计</span>
            </div>
          </div>
        </section>

        <!-- 类目结构 -->
        <section class="card" aria-labelledby="category-title">
          <div class="card-head">
            <h2 id="category-title" class="card-title">类目结构 <span>三级分类体系</span></h2>
            <router-link class="card-link" to="/categories">
              分类管理
              <AppIcon name="arrow-right" :size="13" />
            </router-link>
          </div>
          <div class="card-body">
            <div class="level-row">
              <div v-for="level in categoryStat.levels" :key="level.label" class="level-cell">
                <b class="num">{{ level.value }}</b>
                <span>{{ level.label }}</span>
              </div>
              <div class="level-cell is-total">
                <b class="num">{{ categoryStat.total }}</b>
                <span>类目合计</span>
              </div>
            </div>

            <div class="share-list">
              <div v-for="item in categoryStat.top" :key="item.id" class="share-row">
                <span>{{ item.name }}</span>
                <div class="share-track"><i :style="{ width: `${item.percent}%` }" /></div>
                <span class="share-val num">{{ item.count }}</span>
              </div>
            </div>
            <div v-if="!categoryStat.top.length" class="empty-state is-compact">
              <b>暂无类目数据</b>
              <span>分类管理里新增一级类目后会出现在这里</span>
            </div>
            <div class="share-foot">
              <span>按一级类目下的二级类目数排序</span>
              <span>分类禁用后历史商品仍可访问</span>
            </div>
          </div>
        </section>
      </div>

      <div class="dash-col">
        <!-- 待办中心 -->
        <section class="card" aria-labelledby="todo-title">
          <div class="card-head">
            <h2 id="todo-title" class="card-title">待办中心</h2>
            <span class="tag primary">共 {{ overview.todoTotal }} 项</span>
          </div>
          <div class="card-body">
            <div class="todo-list">
              <router-link v-for="todo in todos" :key="todo.path" class="todo-item" :to="todo.path">
                <span class="todo-ic" :class="todo.tone">
                  <AppIcon :name="todo.icon" :size="14" />
                </span>
                <span class="todo-main">
                  <b>{{ todo.label }}</b>
                  <span>{{ todo.desc }}</span>
                </span>
                <span class="todo-num num" :class="todo.tone">{{ todo.count }}</span>
              </router-link>
            </div>
            <div class="drawer-hint">
              <AppIcon name="alert-triangle" :size="12" />
              商家入驻审核承诺 24 小时内出结论，超时将由系统升级到治理队列顶部。
            </div>
          </div>
        </section>

        <!-- 治理动态 -->
        <section class="card" aria-labelledby="feed-title">
          <div class="card-head">
            <h2 id="feed-title" class="card-title">治理动态</h2>
            <router-link class="card-link" to="/audit-history">
              审核历史
              <AppIcon name="arrow-right" :size="13" />
            </router-link>
          </div>
          <div class="card-body">
            <div v-if="overview.auditFeed.length" class="feed">
              <div v-for="row in overview.auditFeed" :key="`${row.bizType}-${row.bizId}-${row.createTime}`" class="feed-item">
                <span class="feed-ic" :class="feedTone(row.action).tone">
                  <AppIcon :name="feedTone(row.action).icon" :size="12" />
                </span>
                <div class="feed-main">
                  <b>{{ row.bizName || row.bizNo || row.bizType }}</b>
                  <span>{{ row.operatorName || '系统' }} · {{ row.remark || row.bizType }}</span>
                </div>
                <time>{{ relativeTime(row.createTime) }}</time>
              </div>
            </div>
            <div v-else class="empty-state is-compact">
              <b>暂无治理动态</b>
              <span>审核、处罚与裁决动作会记录在这里</span>
            </div>
          </div>
        </section>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page-actions .btn-outline {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  height: 34px;
  padding: 0 13px;
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--surface);
  color: var(--ink-soft);
  font-size: 12.5px;
  font-weight: 500;
  transition: border-color 0.16s, color 0.16s, background 0.16s;
}

.page-actions .btn-outline:hover:not(:disabled) {
  border-color: var(--primary);
  color: var(--primary-deep);
  background: var(--surface);
}

.page-actions .btn-outline:disabled {
  opacity: 0.6;
  cursor: not-allowed;
}

/* ---------- KPI ---------- */
.kpi-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 14px;
}

.kpi {
  position: relative;
  padding: 14px 16px 12px;
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: var(--radius-card);
  box-shadow: var(--shadow-sm);
  overflow: hidden;
}

.kpi::after {
  content: '';
  position: absolute;
  right: -30px;
  bottom: -36px;
  width: 92px;
  height: 92px;
  border-radius: 50%;
  background: radial-gradient(circle, rgba(227, 93, 47, 0.07), transparent 68%);
  pointer-events: none;
}

.kpi.is-accent {
  border-color: #eccdbd;
  background: linear-gradient(180deg, #fffdfb, #fdf6f1);
}

.kpi.is-accent::before {
  content: '';
  position: absolute;
  left: 0;
  top: 0;
  bottom: 0;
  width: 3px;
  background: var(--primary);
}

.kpi-top {
  display: flex;
  align-items: center;
  gap: 6px;
}

.kpi-label {
  font-size: 12px;
  color: var(--sub);
}

.kpi-ic {
  margin-left: auto;
  width: 26px;
  height: 26px;
  display: grid;
  place-items: center;
  border-radius: 7px;
  background: var(--surface-warm);
  border: 1px solid var(--border);
  color: var(--primary);
}

.kpi-value {
  display: flex;
  align-items: baseline;
  gap: 2px;
  margin: 8px 0 5px;
  font-family: var(--font-display);
  font-size: 27px;
  font-weight: 700;
  line-height: 1.05;
  letter-spacing: -0.02em;
}

.kpi-value .cur {
  font-size: 15px;
  font-weight: 600;
  color: var(--ink-soft);
  margin-right: 1px;
}

.kpi-value .unit {
  font-family: var(--font-sans);
  font-size: 11.5px;
  font-weight: 500;
  color: var(--muted);
  margin-left: 4px;
}

.kpi-foot {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 11px;
  color: var(--muted);
  flex-wrap: wrap;
}

.foot-optional {
  color: var(--muted);
}

/* ---------- 栅格 ---------- */
.dash-grid {
  display: grid;
  grid-template-columns: minmax(0, 1.55fr) minmax(0, 1fr);
  gap: 14px;
  align-items: start;
  margin-top: 14px;
}

.dash-col {
  display: flex;
  flex-direction: column;
  gap: 14px;
  min-width: 0;
}

.dash-col :deep(.card + .card) {
  margin-top: 0;
}

/* ---------- 图表 ---------- */
.legend {
  display: flex;
  align-items: center;
  gap: 12px;
  font-size: 11px;
  color: var(--sub);
}

.legend i {
  display: inline-block;
  width: 8px;
  height: 8px;
  border-radius: 2px;
  margin-right: 5px;
  background: var(--primary);
}

.legend i.line {
  width: 14px;
  height: 2px;
  border-radius: 2px;
  background: var(--gold);
  vertical-align: 2px;
}

.chart-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 14px;
  flex-wrap: wrap;
}

.chart-sum {
  display: flex;
  align-items: baseline;
  gap: 8px;
}

.chart-sum b {
  font-family: var(--font-display);
  font-size: 23px;
  font-weight: 700;
  letter-spacing: -0.02em;
}

.chart-sum span {
  font-size: 11.5px;
  color: var(--sub);
}

.chart-peak {
  font-size: 10.5px;
  color: var(--muted);
}

.chart-wrap {
  margin-top: 8px;
}

.chart-wrap svg {
  width: 100%;
  height: auto;
  display: block;
  overflow: visible;
}

.chart-axis {
  font-size: 9.5px;
  fill: var(--muted);
  font-family: var(--font-sans);
}

.chart-bar {
  fill: var(--primary);
  opacity: 0.8;
  transition: opacity 0.14s;
}

.chart-bar:hover {
  opacity: 1;
}

.chart-bar.is-today {
  opacity: 1;
  fill: var(--primary-deep);
}

.chart-line {
  fill: none;
  stroke: var(--gold);
  stroke-width: 1.8;
  stroke-linecap: round;
  stroke-linejoin: round;
}

.chart-dot {
  fill: #fff;
  stroke: var(--gold);
  stroke-width: 1.5;
}

.chart-grid {
  stroke: var(--border);
  stroke-width: 1;
  stroke-dasharray: 3 4;
}

.chart-note {
  margin-top: 2px;
  font-size: 10.5px;
  color: var(--muted);
  text-align: right;
}

/* ---------- 待办 ---------- */
.todo-list {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 8px;
}

.todo-item {
  display: flex;
  align-items: center;
  gap: 9px;
  padding: 10px;
  border: 1px solid var(--border);
  border-radius: 10px;
  background: var(--surface-warm);
  transition: border-color 0.14s, transform 0.14s, background 0.14s;
}

.todo-item:hover {
  border-color: var(--border-strong);
  background: #fff;
  transform: translateY(-1px);
}

.todo-ic {
  width: 28px;
  height: 28px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 7px;
  background: var(--surface);
  border: 1px solid var(--border);
  color: var(--primary);
}

.todo-ic.warn {
  color: var(--warning);
}

.todo-ic.danger {
  color: var(--danger);
}

.todo-ic.ok {
  color: var(--success);
}

.todo-main {
  min-width: 0;
}

.todo-main b {
  display: block;
  font-size: 11.5px;
  font-weight: 600;
  white-space: nowrap;
}

.todo-main span {
  display: block;
  font-size: 10px;
  color: var(--muted);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.todo-num {
  margin-left: auto;
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 700;
  line-height: 1;
}

.todo-num.primary {
  color: var(--primary);
}

.todo-num.warn {
  color: var(--warning);
}

.todo-num.danger {
  color: var(--danger);
}

.todo-num.ok {
  color: var(--success);
}

.drawer-hint {
  margin-top: 12px;
}

/* ---------- 类目结构 ---------- */
.level-row {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  padding-bottom: 12px;
  margin-bottom: 12px;
  border-bottom: 1px dashed var(--border);
}

.level-cell {
  display: flex;
  flex-direction: column;
  gap: 1px;
}

.level-cell b {
  font-family: var(--font-display);
  font-size: 19px;
  font-weight: 700;
  line-height: 1.1;
}

.level-cell span {
  font-size: 10.5px;
  color: var(--muted);
}

.level-cell.is-total b {
  color: var(--primary);
}

.share-list {
  display: flex;
  flex-direction: column;
  gap: 9px;
}

.share-row {
  display: grid;
  grid-template-columns: 78px minmax(0, 1fr) 34px;
  align-items: center;
  gap: 10px;
}

.share-row span:first-child {
  font-size: 11.5px;
  color: var(--ink-soft);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}

.share-track {
  height: 8px;
  border-radius: 3px;
  background: var(--surface-warm);
  overflow: hidden;
}

.share-track i {
  display: block;
  height: 100%;
  border-radius: inherit;
  background: var(--primary);
}

.share-row:nth-child(2) .share-track i {
  background: #e8855e;
}

.share-row:nth-child(3) .share-track i {
  background: var(--gold);
}

.share-row:nth-child(4) .share-track i {
  background: #b7791f;
  opacity: 0.8;
}

.share-row:nth-child(5) .share-track i {
  background: var(--border-strong);
}

.share-val {
  text-align: right;
  font-size: 11.5px;
  font-weight: 600;
}

.share-foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px dashed var(--border);
  font-size: 10.5px;
  color: var(--muted);
}

/* ---------- 治理动态 ---------- */
.feed {
  display: flex;
  flex-direction: column;
}

.feed-item {
  display: flex;
  align-items: flex-start;
  gap: 9px;
  padding: 8px 0;
  border-bottom: 1px dashed var(--border);
}

.feed-item:first-child {
  padding-top: 0;
}

.feed-item:last-child {
  border-bottom: 0;
  padding-bottom: 0;
}

.feed-ic {
  width: 24px;
  height: 24px;
  flex: none;
  display: grid;
  place-items: center;
  border-radius: 6px;
  background: var(--surface-warm);
  border: 1px solid var(--border);
  color: var(--primary);
}

.feed-ic.ok {
  color: var(--success);
}

.feed-ic.warn {
  color: var(--warning);
}

.feed-ic.danger {
  color: var(--danger);
}

.feed-main {
  min-width: 0;
  flex: 1;
}

.feed-main b {
  display: block;
  font-size: 11.5px;
  font-weight: 600;
  line-height: 1.45;
}

.feed-main span {
  display: block;
  font-size: 10px;
  color: var(--muted);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.feed-item time {
  flex: none;
  font-size: 9.5px;
  color: var(--muted);
  white-space: nowrap;
}

/* ---------- 空态 ---------- */
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 4px;
  padding: 36px 0;
  color: var(--muted);
  text-align: center;
}

.empty-state.is-compact {
  padding: 18px 0;
}

.empty-state b {
  font-size: 12.5px;
  color: var(--ink-soft);
}

.empty-state span {
  font-size: 10.5px;
}

/* ---------- 响应式 ---------- */
@media (max-width: 1279px) {
  .kpi-value {
    font-size: 24px;
  }

  /* 与 design §7 的 .col-hide-md 同义：1024–1279 收掉次要口径，保证 KPI 单行不折行 */
  .foot-optional {
    display: none;
  }

  .dash-grid {
    grid-template-columns: minmax(0, 1.35fr) minmax(0, 1fr);
  }
}

@media (max-width: 1023px) {
  .dash-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}

@media (max-width: 900px) {
  .kpi-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }

  .card-head {
    flex-wrap: wrap;
    row-gap: 4px;
  }
}

@media (max-width: 680px) {
  .kpi-grid,
  .todo-list {
    grid-template-columns: minmax(0, 1fr);
  }

  .level-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    row-gap: 10px;
  }

  .share-foot {
    flex-direction: column;
    align-items: flex-start;
    gap: 2px;
  }
}
</style>
