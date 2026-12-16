<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  AFTER_SALE_ACTION_LABEL,
  AFTER_SALE_STATUS_LABEL,
  AFTER_SALE_TYPE_LABEL,
  approveAfterSale,
  confirmAfterSaleReceipt,
  getAfterSale,
  getSlaConfig,
  listAfterSales,
  rejectAfterSale,
} from '@/api/after-sales'
import type { AfterSaleDetail, AfterSaleListItem, AfterSaleSlaConfig } from '@/api/after-sales'
import MIcon from '@/components/MIcon.vue'
import { downloadXlsx } from '@/utils/download'

const tabs = [
  { value: '', label: '全部' },
  { value: 'PENDING_MERCHANT', label: '待处理' },
  { value: 'WAIT_BUYER_RETURN', label: '待买家退货' },
  { value: 'BUYER_RETURNED', label: '待确认收货' },
  { value: 'REFUNDING', label: '退款中' },
  { value: 'COMPLETED', label: '已完成' },
  { value: 'MERCHANT_REJECTED', label: '已拒绝' },
]
const tone: Record<string, string> = {
  PENDING_MERCHANT: 'warn', WAIT_BUYER_RETURN: 'warn', BUYER_RETURNED: 'warn',
  MERCHANT_RECEIVED: 'ok', REFUNDING: 'ok', REFUND_FAILED: 'bad',
  COMPLETED: 'ok', MERCHANT_REJECTED: 'bad', PLATFORM_PENDING: 'warn',
  PLATFORM_REJECTED: 'bad', CANCELLED: 'gray',
}
const typeTone: Record<string, string> = { REFUND_ONLY: 'primary', RETURN_REFUND: 'gold' }

const route = useRoute()
const rows = ref<AfterSaleListItem[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10
const keyword = ref('')
const status = ref('')
const exporting = ref(false)
const loading = ref(false)
const counts = reactive<Record<string, number>>({})

const selectedNo = ref('')
const detail = ref<AfterSaleDetail | null>(null)
const detailLoading = ref(false)
const remark = ref('')
const acting = ref(false)
const pageCount = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))

/** SLA 阈值来自平台配置（GET /merchant/after-sales/sla-config），页面不再本地推算时效 */
const sla = ref<Pick<AfterSaleSlaConfig, 'warnHours' | 'overdueHours'>>({ warnHours: 24, overdueHours: 48 })
type SlaRow = Pick<AfterSaleListItem, 'status' | 'pendingHours' | 'slaLevel' | 'latestStatusTime'>

async function loadSlaConfig() {
  try {
    const cfg = await getSlaConfig()
    if (cfg && Number.isFinite(Number(cfg.warnHours)) && Number.isFinite(Number(cfg.overdueHours))) {
      sla.value = { warnHours: Number(cfg.warnHours), overdueHours: Number(cfg.overdueHours) }
    }
  } catch { /* 读取失败沿用默认阈值展示文案，不影响列表 */ }
}

function isWaiting(row: SlaRow) {
  return (row.status === 'PENDING_MERCHANT' || row.status === 'PLATFORM_PENDING') && row.pendingHours != null
}

function slaLevel(row: SlaRow): 'normal' | 'warn' | 'overdue' {
  const l = String(row.slaLevel || 'NORMAL').toLowerCase()
  return l === 'overdue' || l === 'warn' ? l : 'normal'
}

function slaThreshold(row: SlaRow) {
  return slaLevel(row) === 'overdue' ? sla.value.overdueHours : sla.value.warnHours
}

/** 卡片左下角时效文案：仅进行中的待处理售后按后端 pendingHours/slaLevel 展示 */
function slaState(row: SlaRow): { label: string; text: string; idle: boolean } {
  if (!isWaiting(row)) {
    return { label: '处理进度', text: AFTER_SALE_STATUS_LABEL[row.status] || row.status, idle: true }
  }
  const lv = slaLevel(row)
  return {
    label: lv === 'overdue' ? '已超时' : lv === 'warn' ? '即将超时' : '等待处理',
    text: `已等待 ${Number(row.pendingHours ?? 0).toFixed(1)} 小时`,
    idle: false,
  }
}

function slaHint(row: SlaRow) {
  if (!isWaiting(row)) return ''
  const lv = slaLevel(row)
  if (lv === 'overdue') return `按平台 SLA：待处理满 ${sla.value.overdueHours} 小时为超时`
  if (lv === 'warn') return `按平台 SLA：待处理满 ${sla.value.warnHours} 小时开始预警`
  return `按平台 SLA：待处理满 ${sla.value.warnHours} 小时预警、满 ${sla.value.overdueHours} 小时超时`
}

async function loadCounts() {
  const res = await Promise.all(
    ['', 'PENDING_MERCHANT', 'WAIT_BUYER_RETURN', 'BUYER_RETURNED', 'REFUNDING', 'COMPLETED', 'MERCHANT_REJECTED'].map(async (s) => {
      const r = await listAfterSales({ status: s || undefined, pageNum: 1, pageSize: 1 })
      return [s, r.total || 0] as const
    }),
  )
  res.forEach(([s, n]) => { counts[s] = n })
}

async function load() {
  loading.value = true
  try {
    const res = await listAfterSales({
      status: status.value || undefined,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = res.list || []
    total.value = res.total || 0
    const keep = rows.value.some((r) => r.afterSaleNo === selectedNo.value)
    if (!keep) select(rows.value.find((r) => r.status === 'PENDING_MERCHANT')?.afterSaleNo || rows.value[0]?.afterSaleNo || '')
    else if (selectedNo.value) loadDetail(selectedNo.value)
  } finally {
    loading.value = false
  }
}

async function loadDetail(no: string) {
  if (!no) { detail.value = null; return }
  detailLoading.value = true
  try {
    detail.value = await getAfterSale(no)
    remark.value = ''
  } catch {
    detail.value = null
  } finally {
    detailLoading.value = false
  }
}

function select(no: string) {
  selectedNo.value = no
  loadDetail(no)
}

function pick(value: string) {
  status.value = value
  pageNum.value = 1
  load()
}

function search() {
  pageNum.value = 1
  load()
}

function goPage(n: number) {
  if (n < 1 || n > pageCount.value) return
  pageNum.value = n
  load()
}

const detailItems = computed(() => detail.value?.items || [])
const goodsAmount = computed(() => detailItems.value.reduce((sum, it) => sum + (it.price * it.quantity), 0))
const logs = computed(() => (detail.value?.logs || []).slice().sort((a, b) => a.createTime.localeCompare(b.createTime)))

async function exportAfterSales() {
  exporting.value = true
  try {
    await downloadXlsx(
      '/merchant/after-sales/export',
      { status: status.value, keyword: keyword.value.trim() },
      `商家售后-${new Date().toISOString().slice(0, 10)}.xlsx`,
    )
  } finally {
    exporting.value = false
  }
}

async function approve() {
  if (!detail.value) return
  acting.value = true
  try {
    await approveAfterSale(detail.value.afterSaleNo, { remark: remark.value.trim() || undefined })
    ElMessage.success('已同意退款')
    await Promise.all([loadCounts(), load()])
  } finally {
    acting.value = false
  }
}

async function reject() {
  if (!detail.value) return
  let reason = remark.value.trim()
  if (!reason) {
    try {
      const r = await ElMessageBox.prompt('请填写拒绝原因，将同步给买家', '拒绝售后', {
        confirmButtonText: '确认拒绝', cancelButtonText: '取消', inputPlaceholder: '例如：商品已拆封使用，影响二次销售',
      })
      reason = String(r.value || '').trim()
    } catch { return }
  }
  if (!reason) { ElMessage.warning('请填写拒绝原因'); return }
  acting.value = true
  try {
    await rejectAfterSale(detail.value.afterSaleNo, { remark: reason })
    ElMessage.success('已拒绝售后')
    await Promise.all([loadCounts(), load()])
  } finally {
    acting.value = false
  }
}

async function confirmReceipt() {
  if (!detail.value) return
  acting.value = true
  try {
    await confirmAfterSaleReceipt(detail.value.afterSaleNo, { remark: remark.value.trim() || undefined })
    ElMessage.success('已确认收货')
    await Promise.all([loadCounts(), load()])
  } finally {
    acting.value = false
  }
}

onMounted(async () => {
  const no = String(route.query.afterSaleNo || '')
  if (no) keyword.value = no
  await Promise.all([loadSlaConfig(), loadCounts(), load()])
  if (no) {
    const hit = rows.value.find((r) => r.afterSaleNo === no)
    if (hit) select(hit.afterSaleNo)
  }
})
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">售后管理</h1>
      <p class="page-desc">售后按子订单处理。待处理时效按平台 SLA 展示：满 {{ sla.warnHours }} 小时预警、满 {{ sla.overdueHours }} 小时超时；超过 7 天未响应将自动同意退款。</p>
    </div>
    <div class="page-head-actions">
      <span v-if="counts.PENDING_MERCHANT" class="tag warn">
        {{ counts.PENDING_MERCHANT }} 单待处理
      </span>
      <button class="btn btn-outline btn-sm" type="button" :disabled="exporting" @click="exportAfterSales">
        <MIcon name="download" />{{ exporting ? '导出中…' : '导出售后' }}
      </button>
      <el-popover placement="bottom-end" :width="300" trigger="click">
        <template #reference>
          <button class="btn btn-outline btn-sm" type="button"><MIcon name="help-circle" />售后规则</button>
        </template>
        <div class="rules">
          <p><b>仅退款</b>：未发货或未收到货时买家可直接申请，商家同意后原路退款。</p>
          <p><b>退货退款</b>：买家先寄回商品，商家确认收货后再退款；拒收/运费争议可申请平台介入。</p>
          <p><b>处理时效</b>：待处理满 {{ sla.warnHours }} 小时预警、满 {{ sla.overdueHours }} 小时超时（当前平台 SLA 配置），预警与超时会提醒并计入商家体验考核。</p>
          <p><b>超时自动同意</b>：待处理超过 7 天未响应，平台自动同意退款并打款（独立于上方的 SLA 时效提醒）。</p>
        </div>
      </el-popover>
    </div>
  </div>

  <div class="toolbar" style="padding: 0 0 16px; border-bottom: 0">
    <div class="tabs" role="tablist" aria-label="售后状态">
      <button
        v-for="t in tabs"
        :key="t.value"
        class="tab"
        :class="{ 'is-active': status === t.value }"
        role="tab"
        :aria-selected="status === t.value"
        type="button"
        @click="pick(t.value)"
      >{{ t.label }} <em>{{ counts[t.value] ?? 0 }}</em></button>
    </div>
    <div class="toolbar-end">
      <label class="search-field">
        <MIcon name="search" />
        <input v-model="keyword" type="search" placeholder="售后单号 / 订单号 / 买家" aria-label="搜索售后单" @keyup.enter="search" />
      </label>
    </div>
  </div>

  <div class="as-layout">
    <div class="as-list">
      <article
        v-for="row in rows"
        :key="row.afterSaleNo"
        class="as-card"
        :class="{ 'is-active': row.afterSaleNo === selectedNo }"
        @click="select(row.afterSaleNo)"
      >
        <div class="as-head">
          <span class="as-no">{{ row.afterSaleNo }}</span>
          <span class="tag" :class="typeTone[row.type] || 'primary'">{{ AFTER_SALE_TYPE_LABEL[row.type] || row.type }}</span>
          <span class="pill" :class="tone[row.status] || 'gray'">{{ AFTER_SALE_STATUS_LABEL[row.status] || row.status }}</span>
          <span class="spacer"></span>
          <time>申请于 {{ (row.createTime || '').slice(5, 16) }}</time>
        </div>

        <div class="as-product">
          <img class="thumb" :src="row.items?.[0]?.productImage || ''" :alt="row.items?.[0]?.productName || '商品'" />
          <div class="as-prod-main">
            <b>{{ row.items?.[0]?.productName || '商品' }}</b>
            <span>{{ row.items?.[0]?.skuSpec || '默认规格' }} × {{ row.items?.[0]?.quantity || 1 }}<template v-if="(row.itemCount || 1) > 1">，共 {{ row.itemCount }} 件</template></span>
          </div>
          <div class="as-prod-price">
            <span>退款金额</span>
            <b class="num">¥{{ (row.refundAmount ?? 0).toFixed(2) }}</b>
          </div>
        </div>

        <dl class="as-meta">
          <div><dt>关联主订单</dt><dd class="mono">{{ row.orderNo }}</dd></div>
          <div><dt>子订单</dt><dd class="mono">{{ row.subOrderNo }}</dd></div>
          <div><dt>买家</dt><dd>会员 #{{ row.memberId }}</dd></div>
          <div><dt>售后原因</dt><dd>{{ row.reason }}</dd></div>
        </dl>

        <div class="as-foot">
          <span
            class="countdown sla"
            :class="[`is-${slaLevel(row)}`, { 'is-idle': slaState(row).idle }]"
            :data-tip="slaHint(row)"
            data-tip-pos="top"
          >
            <MIcon name="clock" />{{ slaState(row).label }} <b v-if="!slaState(row).idle">{{ slaState(row).text }}</b><template v-else> · {{ slaState(row).text }}</template>
            <em v-if="isWaiting(row) && slaLevel(row) !== 'normal'" class="sla-limit">阈值 {{ slaThreshold(row) }}h</em>
          </span>
          <span class="spacer"></span>
          <template v-if="row.status === 'PENDING_MERCHANT'">
            <button class="btn btn-sm btn-outline" type="button" @click.stop="select(row.afterSaleNo); reject()">拒绝</button>
            <button class="btn btn-sm btn-primary" type="button" @click.stop="select(row.afterSaleNo)">处理</button>
          </template>
          <button v-else-if="row.status === 'BUYER_RETURNED'" class="btn btn-sm btn-primary" type="button" @click.stop="select(row.afterSaleNo); confirmReceipt()">确认收货</button>
          <button class="btn btn-sm btn-ghost" type="button" @click.stop="select(row.afterSaleNo)">查看详情</button>
        </div>
      </article>

      <div v-if="!rows.length" class="empty card" style="padding: 48px 0">
        <MIcon name="rotate-ccw" />
        <b>暂无售后单</b>
        <p>有新的售后申请时会出现在这里</p>
      </div>

      <div v-if="total > pageSize" class="card-foot">
        <span>共 {{ total }} 条 · 第 {{ pageNum }} / {{ pageCount }} 页</span>
        <nav class="pager" aria-label="分页">
          <button class="page-btn" type="button" :disabled="pageNum <= 1" aria-label="上一页" @click="goPage(pageNum - 1)">‹</button>
          <button class="page-btn" :class="{ 'is-active': true }" type="button">{{ pageNum }}</button>
          <button class="page-btn" type="button" :disabled="pageNum >= pageCount" aria-label="下一页" @click="goPage(pageNum + 1)">›</button>
        </nav>
      </div>
    </div>

    <aside class="as-panel card" aria-labelledby="panel-title">
      <template v-if="detail">
        <div class="panel-head">
          <div>
            <div id="panel-title" class="panel-no">{{ detail.afterSaleNo }}</div>
            <div class="panel-sub">{{ AFTER_SALE_TYPE_LABEL[detail.type] }} · 申请于 {{ (detail.createTime || '').slice(5, 16) }}</div>
          </div>
          <span class="pill" :class="tone[detail.status] || 'gray'">{{ AFTER_SALE_STATUS_LABEL[detail.status] }}</span>
        </div>

        <div v-if="isWaiting(detail)" class="sla-banner" :class="`is-${slaLevel(detail)}`" role="status">
          <MIcon name="clock" />
          <b>{{ slaState(detail).label }}</b>
          <span>{{ slaState(detail).text }}</span>
          <span class="sla-banner-note">{{ slaLevel(detail) === 'normal' ? `满 ${sla.warnHours}h 预警 / 满 ${sla.overdueHours}h 超时` : `已触及 ${slaThreshold(detail)}h 阈值` }}</span>
        </div>

        <div class="panel-body">
          <div class="panel-block">
            <div class="panel-label">买家申请</div>
            <div class="panel-kv"><span>买家</span><b>会员 #{{ detail.memberId }}</b></div>
            <div class="panel-kv"><span>售后原因</span><b>{{ detail.reason }}</b></div>
            <div v-if="detail.description" class="panel-quote">{{ detail.description }}</div>
            <div v-if="detail.images?.length" class="as-images">
              <img v-for="(img, i) in detail.images" :key="i" :src="img" alt="买家凭证" />
            </div>
          </div>

          <div class="panel-block">
            <div class="panel-label">售后商品</div>
            <div v-for="it in detailItems" :key="it.orderItemId" class="as-product" style="margin-top: 8px">
              <img class="thumb" :src="it.productImage || ''" :alt="it.productName" />
              <div class="as-prod-main">
                <b>{{ it.productName }}</b>
                <span>{{ it.skuSpec || '默认规格' }} × {{ it.quantity }}</span>
              </div>
              <div class="as-prod-price">
                <span>退款金额</span>
                <b class="num">¥{{ (it.refundAmount ?? 0).toFixed(2) }}</b>
              </div>
            </div>
          </div>

          <div class="panel-block">
            <div class="panel-label">金额明细</div>
            <div class="panel-kv"><span>商品金额</span><b>¥{{ goodsAmount.toFixed(2) }}</b></div>
            <div class="panel-kv"><span>运费</span><b>¥0.00</b></div>
            <div class="panel-kv"><span>优惠分摊</span><b>¥0.00</b></div>
            <div class="panel-kv total"><span>退款合计</span><b>¥{{ (detail.refundAmount ?? 0).toFixed(2) }}</b></div>
          </div>

          <div v-if="detail.returnLogisticsNo" class="panel-block">
            <div class="panel-label">退货物流</div>
            <div class="panel-kv"><span>物流</span><b>{{ detail.returnLogisticsCompany }} {{ detail.returnLogisticsNo }}</b></div>
            <div v-if="detail.returnTime" class="panel-kv"><span>退货时间</span><b>{{ detail.returnTime.slice(5, 16) }}</b></div>
          </div>

          <div class="panel-block">
            <div class="panel-label">处理进度</div>
            <div class="panel-timeline">
              <div v-for="(log, i) in logs" :key="i" class="tl-item" :class="{ 'is-active': i === logs.length - 1 }">
                <b>{{ AFTER_SALE_ACTION_LABEL[log.action] || log.action }}<template v-if="log.remark"> · {{ log.remark }}</template></b>
                <time>{{ (log.createTime || '').slice(5, 16) }}</time>
              </div>
            </div>
          </div>

          <div class="panel-block">
            <div class="panel-label">商家备注</div>
            <textarea v-model="remark" class="textarea" style="margin-top: 6px; min-height: 64px" placeholder="填写处理说明，将同步给买家" />
          </div>

          <div class="panel-block">
            <div class="panel-actions">
              <template v-if="detail.status === 'PENDING_MERCHANT'">
                <button class="btn btn-primary btn-block" type="button" :disabled="acting" @click="approve">
                  <MIcon name="check-circle" />同意退款 ¥{{ (detail.refundAmount ?? 0).toFixed(2) }}
                </button>
                <button class="btn btn-outline btn-block" type="button" :disabled="acting" @click="reject">
                  <MIcon name="x" />拒绝申请
                </button>
              </template>
              <template v-else-if="detail.status === 'BUYER_RETURNED'">
                <button class="btn btn-primary btn-block" type="button" :disabled="acting" @click="confirmReceipt">
                  <MIcon name="package" />确认收到退货
                </button>
              </template>
              <template v-else>
                <span class="pill" :class="tone[detail.status] || 'gray'">{{ AFTER_SALE_STATUS_LABEL[detail.status] }}</span>
              </template>
              <button v-if="detail.status === 'PENDING_MERCHANT'" class="btn btn-outline btn-block is-disabled" type="button" aria-disabled="true" data-tip="仅退款无需确认收货" data-tip-pos="bottom">
                <MIcon name="package" />确认收到退货
              </button>
            </div>
            <div class="panel-note">
              <MIcon name="clock" />售后处理进度会同步给买家，超时未响应平台将自动同意退款。
            </div>
          </div>
        </div>
      </template>
      <div v-else class="empty" style="padding: 60px 0">
        <MIcon name="rotate-ccw" />
        <b>选择一条售后单</b>
        <p>右侧展示处理详情与操作</p>
      </div>
    </aside>
  </div>
</template>

<style scoped>
.rules { font-size: 12.5px; color: var(--sub); line-height: 1.8; }
.rules p { margin: 0 0 8px; }
.rules b { color: var(--ink); }
.as-images { display: flex; flex-wrap: wrap; gap: 6px; margin-top: 8px; }
.as-images img { width: 64px; height: 64px; border-radius: 8px; object-fit: cover; border: 1px solid var(--border); }
.as-panel .empty { display: flex; flex-direction: column; align-items: center; gap: 6px; color: var(--muted); }
.as-panel .empty .ic { width: 28px; height: 28px; }
.as-panel .empty b { color: var(--ink-soft); font-size: 13px; }

/* SLA 时效（后端 pendingHours / slaLevel） */
.countdown.sla.is-normal { color: var(--sub); }
.countdown.sla.is-warn { color: var(--warning); background: var(--warning-soft); padding: 3px 9px; border-radius: 999px; }
.countdown.sla.is-overdue { color: var(--danger); background: var(--danger-soft); padding: 3px 9px; border-radius: 999px; }
.countdown.sla.is-idle { background: transparent; padding: 0; }
.countdown.sla .sla-limit { font-style: normal; font-family: var(--font-mono); font-size: 10.5px; opacity: .78; margin-left: 2px; }
.sla-banner {
  display: flex; align-items: center; flex-wrap: wrap; gap: 6px 8px;
  margin: 0 18px 12px; padding: 9px 12px; border-radius: var(--radius-sm);
  background: var(--surface-warm); color: var(--sub); font-size: 12px;
  border: 1px solid var(--border);
}
.sla-banner .ic { width: 14px; height: 14px; }
.sla-banner b { font-weight: 600; }
.sla-banner-note { margin-left: auto; font-size: 11px; color: var(--muted); }
.sla-banner.is-warn { color: var(--warning); background: var(--warning-soft); border-color: rgba(183, 121, 31, .22); }
.sla-banner.is-overdue { color: var(--danger); background: var(--danger-soft); border-color: rgba(192, 57, 43, .24); }
.sla-banner.is-warn .sla-banner-note, .sla-banner.is-overdue .sla-banner-note { color: inherit; opacity: .8; }
@media (max-width: 680px) {
  .sla-banner { margin: 0 14px 10px; }
  .sla-banner-note { margin-left: 0; width: 100%; }
}
</style>
