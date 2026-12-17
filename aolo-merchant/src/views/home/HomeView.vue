<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { getDistribution, getMerchantDashboard, type Distribution, type DistributionItem, type MerchantDashboard, type ShareDimension } from '@/api/dashboard'
import { listMerchantOrders } from '@/api/orders'
import { useAuthStore } from '@/stores/auth'
import { getTodoCounts } from '@/api/notifications'
import { listAfterSales } from '@/api/after-sales'
import type { MerchantOrder } from '@/api/order-types'
import MIcon from '@/components/MIcon.vue'
import { downloadXlsx } from '@/utils/download'
import { watch } from 'vue'

const auth = useAuthStore()
const dash = ref<MerchantDashboard | null>(null)
const orders = ref<MerchantOrder[]>([])
const todo = ref({ pendingProducts: 0, toShipOrders: 0, total: 0 })
const afterSalePending = ref(0)
const share = ref<Distribution | null>(null)
const shareDim = ref<ShareDimension>('ORDER_STATUS')
const shareLoading = ref(false)
const exportingTrend = ref(false)
const SHARE_COLORS = ['#e35d2f', '#c8a24a', '#3e7c59', '#b7791f', '#9c968c', '#c0392b']
const DONUT_R = 62
const DONUT_C = 2 * Math.PI * DONUT_R
const shareSegs = computed(() => {
  let offset = 0
  return (share.value?.items ?? []).map((it, i) => {
    const len = Math.max(((it.ratio || 0) / 100) * DONUT_C - 1.5, 0)
    const seg = { name: it.name, color: SHARE_COLORS[i % SHARE_COLORS.length], dash: `${len} ${DONUT_C - len}`, offset: -offset }
    offset += (it.ratio || 0) / 100 * DONUT_C
    return seg
  })
})
const shareTotal = computed(() => share.value?.totalAmount ?? 0)

const today = new Date()
const dateLabel = `${today.getFullYear()} 年 ${today.getMonth() + 1} 月 ${today.getDate()} 日（周${'日一二三四五六'[today.getDay()]}）`

const trend = computed(() => dash.value?.trend ?? [])
const todaySales = computed(() => dash.value?.salesToday ?? 0)
const prevSales = computed(() => (trend.value.length > 1 ? trend.value[trend.value.length - 2].salesAmount : 0))
const deltaPct = computed(() => (prevSales.value > 0 ? ((todaySales.value - prevSales.value) / prevSales.value) * 100 : 0))
const avgSales = computed(() => (trend.value.length ? trend.value.reduce((s, p) => s + p.salesAmount, 0) / trend.value.length : 0))
const totalSales = computed(() => trend.value.reduce((s, p) => s + p.salesAmount, 0))
const spark = computed(() => {
  const t = trend.value
  if (t.length < 2) return ''
  const max = Math.max(...t.map((p) => p.salesAmount), 1)
  const min = Math.min(...t.map((p) => p.salesAmount))
  const span = Math.max(max - min, 1)
  return t.map((p, i) => `${((i / (t.length - 1)) * 100).toFixed(1)},${(26 - ((p.salesAmount - min) / span) * 22).toFixed(1)}`).join(' ')
})

const W = 760
const H = 208
const PAD_L = 40
const PAD_R = 10
const PAD_T = 12
const PAD_B = 26
const innerW = W - PAD_L - PAD_R
const innerH = H - PAD_T - PAD_B
const maxSale = computed(() => Math.max(16000, ...trend.value.map((x) => x.salesAmount), 1))
const step = computed(() => (trend.value.length ? innerW / trend.value.length : innerW))
const barW = computed(() => Math.min(26, step.value * 0.52))
const y = (v: number) => PAD_T + innerH - (v / maxSale.value) * innerH

const svg = computed(() => {
  if (!trend.value.length) return ''
  const parts: string[] = []
  ;[0, 0.25, 0.5, 0.75, 1].forEach((f) => {
    const v = maxSale.value * f
    parts.push(`<line class="chart-grid" x1="${PAD_L}" x2="${W - PAD_R}" y1="${y(v)}" y2="${y(v)}"/>`)
    parts.push(`<text class="chart-axis" x="${PAD_L - 8}" y="${y(v) + 3}" text-anchor="end">${v === 0 ? '0' : Math.round(v / 1000) + 'k'}</text>`)
  })
  trend.value.forEach((p, i) => {
    const cx = PAD_L + step.value * i + step.value / 2
    const h = (p.salesAmount / maxSale.value) * innerH
    const isToday = i === trend.value.length - 1
    parts.push(`<rect class="chart-bar${isToday ? ' is-today' : ''}" x="${cx - barW.value / 2}" y="${y(p.salesAmount)}" width="${barW.value}" height="${h}" rx="3"><title>${p.statDate} ¥${p.salesAmount.toFixed(2)} · ${p.orderCount} 单</title></rect>`)
    parts.push(`<text class="chart-axis" x="${cx}" y="${H - 8}" text-anchor="middle">${p.statDate.slice(5)}</text>`)
  })
  const pts: Array<[number, number]> = []
  trend.value.forEach((_p, i) => {
    const win = trend.value.slice(Math.max(0, i - 6), i + 1)
    const ma = win.reduce((s2, x) => s2 + x.salesAmount, 0) / win.length
    pts.push([PAD_L + step.value * i + step.value / 2, y(ma)])
  })
  if (pts.length) {
    if (pts.length > 1) {
      const base = PAD_T + innerH
      parts.push(`<polygon class="chart-area" points="${pts[0][0]},${base} ${pts.map((p) => p.join(',')).join(' ')} ${pts[pts.length - 1][0]},${base}"/>`)
    }
    parts.push(`<polyline class="chart-line" points="${pts.map((p) => p.join(',')).join(' ')}"/>`)
    pts.forEach((p) => parts.push(`<circle class="chart-dot" cx="${p[0]}" cy="${p[1]}" r="2.6"/>`))
  }
  return `<svg viewBox="0 0 ${W} ${H}" xmlns="http://www.w3.org/2000/svg" preserveAspectRatio="xMidYMid meet">${parts.join('')}</svg>`
})

const statusTone: Record<string, string> = {
  UNPAID: 'gray', PAID: 'success', TO_SHIP: 'warn', SHIPPED: 'primary',
  COMPLETED: 'success', CANCELLED: 'gray', CLOSED: 'gray', REFUNDED: 'gray',
}
const statusLabel: Record<string, string> = {
  UNPAID: '待支付', PAID: '已支付', TO_SHIP: '待发货', SHIPPED: '已发货',
  COMPLETED: '已完成', CANCELLED: '已取消', CLOSED: '已关闭', REFUNDED: '已退款',
}

function shareName(it: DistributionItem) {
  if (shareDim.value !== 'ORDER_STATUS') return it.name
  return statusLabel[String(it.key)] || it.name
}

function firstItem(o: MerchantOrder) {
  return o.items?.[0]
}

async function exportTrend() {
  exportingTrend.value = true
  try {
    await downloadXlsx('/merchant/dashboard/export', { days: 30 }, `商家经营日报-${new Date().toISOString().slice(0, 10)}.xlsx`)
  } finally {
    exportingTrend.value = false
  }
}

async function loadShare() {
  shareLoading.value = true
  try {
    share.value = await getDistribution({ days: 30, dimension: shareDim.value })
  } catch {
    share.value = null
  } finally {
    shareLoading.value = false
  }
}

watch(shareDim, () => { void loadShare() })

onMounted(async () => {
  try {
    dash.value = await getMerchantDashboard()
    const page = await listMerchantOrders({ pageNum: 1, pageSize: 6 })
    orders.value = page.list || []
    todo.value = await getTodoCounts()
    afterSalePending.value = (await listAfterSales({ status: 'PENDING_MERCHANT', pageNum: 1, pageSize: 1 })).total || 0
    await loadShare()
  } catch { /* interceptor 已提示 */ }
})
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">工作台</h1>
      <p class="page-desc">早上好，{{ auth.store?.storeName || '商家' }}。今天是 {{ dateLabel }}，有 {{ dash?.orderToShip ?? 0 }} 单待发货、{{ afterSalePending }} 单售后待处理。</p>
    </div>
    <div class="page-head-actions">
      <span class="tag">数据实时</span>
      <button class="btn btn-outline btn-sm" type="button" :disabled="exportingTrend" @click="exportTrend">
        <MIcon name="download" />
        {{ exportingTrend ? '导出中…' : '导出趋势' }}
      </button>
    </div>
  </div>

  <section class="kpi-grid" aria-label="核心指标">
    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">今日销售额</span>
        <span class="kpi-ic"><MIcon name="wallet" /></span>
      </div>
      <div class="kpi-value num"><span class="cur">¥</span>{{ todaySales.toFixed(2) }}</div>
      <svg v-if="spark" class="kpi-spark" viewBox="0 0 100 28" preserveAspectRatio="none" aria-hidden="true"><polyline :points="spark" /></svg>
      <div class="kpi-foot">
        <span class="delta" :class="deltaPct >= 0 ? 'up' : 'down'">
          <MIcon :name="deltaPct >= 0 ? 'trending-up' : 'trending-down'" />{{ Math.abs(deltaPct).toFixed(1) }}%
        </span>
        较前一日 · {{ dash?.orderToday ?? 0 }} 单
      </div>
    </article>

    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">待发货</span>
        <span class="kpi-ic"><MIcon name="truck" /></span>
      </div>
      <div class="kpi-value num">{{ dash?.orderToShip ?? 0 }}<span class="unit">单</span></div>
      <div class="kpi-foot">
        <span class="tag warn">48h 内发出</span>
        超时会影响流量位
      </div>
    </article>

    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">进行中售后</span>
        <span class="kpi-ic"><MIcon name="refresh-ccw" /></span>
      </div>
      <div class="kpi-value num">{{ afterSalePending }}<span class="unit">单</span></div>
      <div class="kpi-foot">
        <span class="tag primary">待处理 {{ afterSalePending }}</span>
        及时处理可提升体验分
      </div>
    </article>

    <article class="kpi">
      <div class="kpi-top">
        <span class="kpi-label">在售商品</span>
        <span class="kpi-ic"><MIcon name="package" /></span>
      </div>
      <div class="kpi-value num">{{ dash?.productOnSale ?? 0 }}<span class="unit">件</span></div>
      <div class="kpi-foot">
        <span class="tag">待审核 {{ todo.pendingProducts }}</span>
        全部 {{ dash?.productTotal ?? 0 }} 件
      </div>
    </article>
  </section>

  <div class="dash-grid">
    <div class="dash-col">
      <section class="card" aria-labelledby="trend-title">
        <div class="card-head">
          <div>
            <h2 id="trend-title" class="card-title">近 {{ trend.length }} 天销售趋势 <span>含未发货订单实付金额</span></h2>
          </div>
          <div class="legend">
            <span><i></i>每日销售额</span>
            <span><i class="line"></i>7 日移动平均</span>
          </div>
        </div>
        <div class="card-body">
          <div class="chart-head">
            <div class="chart-sum">
              <b class="num">¥{{ totalSales.toFixed(2) }}</b>
              <span>累计 · 日均 <b class="num">¥{{ avgSales.toFixed(2) }}</b></span>
            </div>
            <div class="sub">{{ trend.length ? `最近 ${trend[trend.length - 1].statDate}` : '暂无数据' }}</div>
          </div>
          <div v-if="svg" class="chart-wrap" role="img" aria-label="销售趋势柱状图" v-html="svg"></div>
          <div v-else class="empty"><MIcon name="trending-up" /><b>暂无趋势数据</b><p>产生订单后这里会展示每日销售额</p></div>
          <p class="chart-note">柱：每日销售额　线：7 日移动平均（用于抹平周末波动）</p>
        </div>
      </section>

      <section class="card" aria-labelledby="recent-title">
        <div class="card-head">
          <h2 id="recent-title" class="card-title">最近订单</h2>
          <a class="card-link" href="/orders" @click.prevent="$router.push('/orders')">
            全部订单
            <MIcon name="arrow-right" />
          </a>
        </div>
        <div class="table-wrap">
          <table class="data">
            <thead>
              <tr>
                <th>子订单号</th>
                <th>商品</th>
                <th>买家</th>
                <th class="num">实付</th>
                <th>状态</th>
                <th>下单时间</th>
                <th>操作</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="o in orders" :key="o.subOrderNo" :class="{ 'is-blocked': o.shippingBlocked }">
                <td class="no-wrap"><span class="order-no">{{ o.subOrderNo }}</span></td>
                <td>
                  <div v-if="firstItem(o)" class="cell-prod">
                    <img class="thumb" :src="firstItem(o)!.productImage || ''" :alt="firstItem(o)!.productName" />
                    <div>
                      <div class="prod-name">{{ firstItem(o)!.productName }}</div>
                      <div class="prod-spec">{{ firstItem(o)!.skuSpec || '默认规格' }} × {{ firstItem(o)!.quantity }}</div>
                    </div>
                  </div>
                </td>
                <td class="no-wrap">{{ o.receiverName || '—' }}</td>
                <td class="num amount"><span class="cur">¥</span>{{ (o.payAmount ?? 0).toFixed(2) }}</td>
                <td><span class="pill" :class="statusTone[o.status] || 'gray'">{{ statusLabel[o.status] || o.status }}</span></td>
                <td class="time-cell">{{ (o.createTime || '').slice(5, 16) }}</td>
                <td>
                  <div class="row-actions">
                    <button
                      v-if="o.status === 'TO_SHIP'"
                      class="link-btn sep"
                      :class="{ 'is-disabled': o.shippingBlocked }"
                      :aria-disabled="o.shippingBlocked ? 'true' : 'false'"
                      :data-tip="o.shippingBlocked ? '存在进行中的售后，不能发货' : ''"
                      type="button"
                    >发货</button>
                    <a class="link-btn" href="/orders" @click.prevent="$router.push('/orders')">详情</a>
                  </div>
                </td>
              </tr>
              <tr v-if="!orders.length">
                <td colspan="7"><div class="empty">暂无订单</div></td>
              </tr>
            </tbody>
          </table>
        </div>
      </section>
    </div>

    <div class="dash-col">
      <section class="card share-card" aria-labelledby="share-title">
        <div class="card-head">
          <h2 id="share-title" class="card-title">订单构成</h2>
          <div class="seg" role="tablist" aria-label="构成维度">
            <button type="button" role="tab" :aria-selected="shareDim === 'ORDER_STATUS'" :class="{ 'is-active': shareDim === 'ORDER_STATUS' }" @click="shareDim = 'ORDER_STATUS'">状态</button>
            <button type="button" role="tab" :aria-selected="shareDim === 'CATEGORY'" :class="{ 'is-active': shareDim === 'CATEGORY' }" @click="shareDim = 'CATEGORY'">分类</button>
          </div>
        </div>
        <div class="card-body">
          <div v-if="share && share.items.length" class="share-body">
            <div class="donut">
              <svg viewBox="0 0 200 200" role="img" :aria-label="shareDim === 'CATEGORY' ? '近 30 天各分类销售额占比' : '近 30 天订单状态占比'">
                <circle cx="100" cy="100" :r="DONUT_R" fill="none" stroke="#f1ece4" stroke-width="22" />
                <circle
                  v-for="s in shareSegs"
                  :key="s.name"
                  cx="100"
                  cy="100"
                  :r="DONUT_R"
                  fill="none"
                  :stroke="s.color"
                  stroke-width="22"
                  :stroke-dasharray="s.dash"
                  :stroke-dashoffset="s.offset"
                  transform="rotate(-90 100 100)"
                />
              </svg>
              <div class="donut-center">
                <b class="num">{{ shareDim === 'CATEGORY' ? '¥' + shareTotal.toFixed(0) : shareTotal + ' 单' }}</b>
                <span>近 {{ share.days }} 天</span>
              </div>
            </div>
            <ul class="share-legend">
              <li v-for="(it, i) in share.items.slice(0, 6)" :key="it.key">
                <i :style="{ background: SHARE_COLORS[i % SHARE_COLORS.length] }" />
                <span class="nm">{{ shareName(it) }}</span>
                <b class="num">{{ shareDim === 'CATEGORY' ? '¥' + it.amount.toFixed(2) : it.amount + ' 单' }}</b>
                <em class="num">{{ it.ratio.toFixed(1) }}%</em>
              </li>
            </ul>
          </div>
          <div v-else class="empty">
            <b>{{ shareLoading ? '加载中…' : '暂无构成数据' }}</b>
            <p>{{ shareLoading ? '正在获取近 30 天数据' : '有成交后自动生成' }}</p>
          </div>
        </div>
      </section>

      <section class="card" aria-labelledby="todo-title">
        <div class="card-head">
          <h2 id="todo-title" class="card-title">今日待办</h2>
          <span class="tag gold">共 {{ todo.total + afterSalePending }} 项</span>
        </div>
        <div class="card-body">
          <div class="todo-list">
            <a class="todo-item" href="/orders" @click.prevent="$router.push('/orders')">
              <span class="todo-ic warn"><MIcon name="truck" /></span>
              <span class="todo-main">
                <b>待发货订单</b>
                <span>请在工作时间内尽早发出</span>
              </span>
              <span class="todo-num warn num">{{ todo.toShipOrders }}</span>
            </a>
            <a class="todo-item" href="/after-sales" @click.prevent="$router.push('/after-sales')">
              <span class="todo-ic"><MIcon name="refresh-ccw" /></span>
              <span class="todo-main">
                <b>待处理售后</b>
                <span>买家在等待商家响应</span>
              </span>
              <span class="todo-num primary num">{{ afterSalePending }}</span>
            </a>
            <a class="todo-item" href="/products" @click.prevent="$router.push('/products')">
              <span class="todo-ic danger"><MIcon name="package" /></span>
              <span class="todo-main">
                <b>待审核商品</b>
                <span>平台审核通过后自动上架</span>
              </span>
              <span class="todo-num danger num">{{ todo.pendingProducts }}</span>
            </a>
          </div>
        </div>
      </section>

      <section class="card" aria-labelledby="health-title">
        <div class="card-head">
          <h2 id="health-title" class="card-title">店铺状态与提醒</h2>
          <a class="card-link" href="/store" @click.prevent="$router.push('/store')">
            店铺设置
            <MIcon name="arrow-right" />
          </a>
        </div>
        <div class="card-body">
          <div class="health-score">
            <div class="score-ring">
              <svg viewBox="0 0 100 100" aria-hidden="true">
                <circle class="ring-bg" cx="50" cy="50" r="40"></circle>
                <circle class="ring-fg" cx="50" cy="50" r="40" stroke-dasharray="251.2" :stroke-dashoffset="afterSalePending ? 150.7 : 25.1"></circle>
              </svg>
              <div class="ring-txt"><b>{{ afterSalePending ? '待' : '好' }}</b><span>{{ afterSalePending ? afterSalePending + ' 单' : '健康' }}</span></div>
            </div>
            <div class="health-meta">
              <b>{{ afterSalePending ? '有售后待处理' : '运营状态良好' }}</b>
              <p>{{ afterSalePending ? '请尽快在上方售后管理处理，处理越快体验分越高。' : '当前没有积压的售后与审核，保持 48h 发货率即可稳定流量位。' }}</p>
            </div>
          </div>

          <div class="health-metrics">
            <div class="metric"><span>在售商品</span><b class="num">{{ dash?.productOnSale ?? 0 }}</b></div>
            <div class="metric"><span>今日订单</span><b class="num">{{ dash?.orderToday ?? 0 }}</b></div>
            <div class="metric"><span>累计销售</span><b class="num">¥{{ (dash?.salesTotal ?? 0).toFixed(2) }}</b></div>
            <div class="metric"><span>待处理售后</span><b class="num">{{ afterSalePending }}</b></div>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
