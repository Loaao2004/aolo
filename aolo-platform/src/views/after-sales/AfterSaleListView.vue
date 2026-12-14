<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  AFTER_SALE_ACTION_LABEL,
  AFTER_SALE_STATUS_LABEL,
  AFTER_SALE_TYPE_LABEL,
  REFUND_STATUS_LABEL,
  arbitrateAfterSale,
  getAfterSale,
  listAfterSales,
  retryRefund,
  type AfterSaleDetail,
  type AfterSaleListItem,
} from '@/api/after-sales'
import { formatDateTime, formatMoney } from '@/utils/format'

const loading = ref(false)
const rows = ref<AfterSaleListItem[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const filter = ref('')
const keyword = ref('')

const drawer = ref(false)
const detail = ref<AfterSaleDetail | null>(null)
const detailLoading = ref(false)

const dialog = ref(false)
const action = ref<'APPROVE' | 'REJECT'>('APPROVE')
const remark = ref('')
const acting = ref(false)

const chips = [
  { key: '', label: '全部' },
  { key: 'PENDING_MERCHANT', label: '待商家处理' },
  { key: 'WAIT_BUYER_RETURN', label: '待买家退货' },
  { key: 'BUYER_RETURNED', label: '待商家收货' },
  { key: 'PLATFORM_PENDING', label: '平台介入' },
  { key: 'REFUND_FAILED', label: '退款失败' },
  { key: 'COMPLETED', label: '已完成' },
]

function statusClass(status: string) {
  if (['COMPLETED', 'MERCHANT_RECEIVED'].includes(status)) return 'approved'
  if (['REFUND_FAILED', 'MERCHANT_REJECTED', 'PLATFORM_REJECTED'].includes(status)) return 'rejected'
  if (['PENDING_MERCHANT', 'WAIT_BUYER_RETURN', 'BUYER_RETURNED', 'PLATFORM_PENDING'].includes(status)) return 'pending'
  return 'draft'
}

/** MM-DD HH:mm：列表只给到分钟，年份放 title 里 */
function shortTime(value?: string | null) {
  if (!value) return '—'
  const text = formatDateTime(value)
  return text === '—' ? text : text.slice(5)
}

/**
 * 列表主行文案（T-1214-12）：
 * 裁决过 → 「裁决 · 时间」；平台介入中 → 「介入 · 时间」；其余 → 「更新 · 时间」。
 * 时间取后端 latestStatusTime（= update_time，缺省回退 create_time），前端不自行按 createTime 排序。
 */
function statusMoment(row: AfterSaleListItem) {
  if (row.platformAuditTime) return `裁决 · ${shortTime(row.platformAuditTime)}`
  const latest = shortTime(row.latestStatusTime || row.updateTime || row.createTime)
  if (row.status === 'PLATFORM_PENDING') return `介入 · ${latest}`
  return `更新 · ${latest}`
}

function statusMomentTitle(row: AfterSaleListItem) {
  return `${statusMoment(row)}　申请于 ${formatDateTime(row.createTime)}　最新 ${formatDateTime(
    row.latestStatusTime || row.updateTime || row.createTime,
  )}`
}

async function load() {
  loading.value = true
  try {
    const res = await listAfterSales({
      status: filter.value || undefined,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    rows.value = res.list || []
    total.value = res.total || 0
  } finally {
    loading.value = false
  }
}

function pick(key: string) {
  filter.value = key
  pageNum.value = 1
  load()
}

function search() {
  pageNum.value = 1
  load()
}

async function open(row: AfterSaleListItem) {
  drawer.value = true
  detailLoading.value = true
  detail.value = null
  try {
    detail.value = await getAfterSale(row.afterSaleNo)
  } finally {
    detailLoading.value = false
  }
}

function openArbitrate(next: 'APPROVE' | 'REJECT') {
  action.value = next
  remark.value = ''
  dialog.value = true
}

async function submitArbitrate() {
  if (!detail.value) return
  if (action.value === 'REJECT' && !remark.value.trim()) {
    ElMessage.warning('驳回需要填写理由')
    return
  }
  acting.value = true
  try {
    await arbitrateAfterSale(detail.value.afterSaleNo, { action: action.value, remark: remark.value.trim() || undefined })
    ElMessage.success(action.value === 'APPROVE' ? '已支持买家' : '已驳回')
    dialog.value = false
    await Promise.all([load(), open({ ...detail.value })])
  } finally {
    acting.value = false
  }
}

async function retry() {
  if (!detail.value) return
  acting.value = true
  try {
    await retryRefund(detail.value.afterSaleNo)
    ElMessage.success('已重试退款')
    await Promise.all([load(), open({ ...detail.value })])
  } finally {
    acting.value = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <p class="eyebrow">AFTER SALES</p>
        <h1 class="page-title">售后监管</h1>
        <p class="page-sub">只读跟进售后与退款；平台介入用于商家拒绝后的仲裁。</p>
      </div>
      <button class="btn btn-ghost" @click="load">刷新</button>
    </div>

    <div class="toolbar">
      <div class="f-chips">
        <button v-for="c in chips" :key="c.key" class="f-chip" :class="{ 'is-active': filter === c.key }" @click="pick(c.key)">
          {{ c.label }}
        </button>
      </div>
      <div class="search">
        <input v-model="keyword" class="search-input" placeholder="搜索售后单号 / 订单号" @keyup.enter="search" />
        <button class="btn btn-ghost" @click="search">搜索</button>
      </div>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" class="w-full" @row-click="open">
        <el-table-column label="售后单" min-width="185">
          <template #default="{ row }">
            <div class="mono strong">{{ row.afterSaleNo }}</div>
            <div class="meta">{{ row.orderNo }}</div>
          </template>
        </el-table-column>
        <el-table-column label="最新状态 / 申请时间" min-width="190">
          <template #default="{ row }">
            <div class="time-main" :title="statusMomentTitle(row)">{{ statusMoment(row) }}</div>
            <div class="meta">申请于 {{ shortTime(row.createTime) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="105">
          <template #default="{ row }">{{ AFTER_SALE_TYPE_LABEL[row.type] || row.type }}</template>
        </el-table-column>
        <el-table-column label="店铺" min-width="150" show-overflow-tooltip>
          <template #default="{ row }">{{ row.storeName || '—' }}</template>
        </el-table-column>
        <el-table-column label="原因" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.reason || '—' }}</template>
        </el-table-column>
        <el-table-column label="退款金额" width="120" align="right">
          <template #default="{ row }"><span class="amount">{{ formatMoney(row.refundAmount) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <span class="status-pill" :class="statusClass(row.status)">
              {{ AFTER_SALE_STATUS_LABEL[row.status] || row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="80" align="center">
          <template #default>
            <span class="link">查看</span>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <el-pagination
          v-model:current-page="pageNum"
          :page-size="pageSize"
          :total="total"
          layout="prev, pager, next, total"
          background
          @current-change="load"
        />
      </div>
    </div>

    <el-drawer v-model="drawer" size="560px" :title="detail?.afterSaleNo || '售后详情'">
      <div v-loading="detailLoading" class="drawer-body">
        <template v-if="detail">
          <div class="drawer-top">
            <span class="status-pill" :class="statusClass(detail.status)">
              {{ AFTER_SALE_STATUS_LABEL[detail.status] || detail.status }}
            </span>
            <span class="amount big">{{ formatMoney(detail.refundAmount) }}</span>
          </div>

          <div class="kv"><span>订单号</span><b class="mono">{{ detail.orderNo }}</b></div>
          <div class="kv"><span>子订单</span><b class="mono">{{ detail.subOrderNo }}</b></div>
          <div class="kv"><span>店铺</span><b>{{ detail.storeName }}</b></div>
          <div class="kv"><span>类型</span><b>{{ AFTER_SALE_TYPE_LABEL[detail.type] || detail.type }}</b></div>
          <div class="kv"><span>原因</span><b>{{ detail.reason || '—' }}</b></div>
          <div class="kv"><span>申请时间</span><b>{{ formatDateTime(detail.createTime) }}</b></div>
          <div class="kv"><span>商家处理时间</span><b>{{ formatDateTime(detail.merchantAuditTime) }}</b></div>
          <div class="kv"><span>平台介入时间</span><b>{{ formatDateTime(detail.platformAuditTime) }}</b></div>
          <div v-if="detail.description" class="kv"><span>补充说明</span><b>{{ detail.description }}</b></div>

          <div class="block-title">售后商品</div>
          <div v-for="item in detail.items" :key="item.orderItemId" class="item-row">
            <img :src="item.productImage || '/logo.svg'" alt="" />
            <div class="item-main">
              <div class="item-name">{{ item.productName }}</div>
              <div class="meta">{{ item.skuSpec }} × {{ item.quantity }}</div>
            </div>
            <span class="amount">{{ formatMoney(item.refundAmount) }}</span>
          </div>

          <template v-if="detail.merchantRemark">
            <div class="block-title">商家处理</div>
            <div class="quote">{{ detail.merchantRemark }}</div>
          </template>
          <template v-if="detail.returnLogisticsNo">
            <div class="block-title">退货物流</div>
            <div class="kv"><span>物流</span><b>{{ detail.returnLogisticsCompany }} {{ detail.returnLogisticsNo }}</b></div>
            <div class="kv"><span>寄回时间</span><b>{{ formatDateTime(detail.returnTime) }}</b></div>
          </template>

          <template v-if="detail.refund">
            <div class="block-title">退款记录</div>
            <div class="kv"><span>退款单号</span><b class="mono">{{ detail.refund.refundNo }}</b></div>
            <div class="kv"><span>渠道 / 状态</span><b>{{ detail.refund.channel }} · {{ REFUND_STATUS_LABEL[detail.refund.status] || detail.refund.status }}</b></div>
            <div v-if="detail.refund.externalRefundNo" class="kv"><span>渠道退款号</span><b class="mono">{{ detail.refund.externalRefundNo }}</b></div>
            <div v-if="detail.refund.errorMsg" class="kv"><span>失败原因</span><b class="bad">{{ detail.refund.errorMsg }}</b></div>
          </template>

          <div class="block-title">处理进度</div>
          <div class="timeline">
            <div v-for="(log, idx) in detail.logs" :key="idx" class="tl-item">
              <span class="tl-dot" :class="{ on: idx === detail.logs.length - 1 }" />
              <div>
                <div class="tl-title">{{ AFTER_SALE_ACTION_LABEL[log.action] || log.action }}</div>
                <div class="meta">{{ formatDateTime(log.createTime) }}</div>
                <div v-if="log.remark" class="quote small">{{ log.remark }}</div>
              </div>
            </div>
          </div>

          <div class="actions">
            <template v-if="detail.status === 'PLATFORM_PENDING'">
              <button class="btn btn-primary" :disabled="acting" @click="openArbitrate('APPROVE')">支持买家</button>
              <button class="btn btn-ghost" :disabled="acting" @click="openArbitrate('REJECT')">驳回</button>
            </template>
            <button v-else-if="detail.status === 'REFUND_FAILED'" class="btn btn-primary" :disabled="acting" @click="retry">
              重试退款
            </button>
            <span v-else class="hint">该工单当前无需平台处理。</span>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="dialog" :title="action === 'APPROVE' ? '支持买家' : '驳回申请'" width="460px">
      <p class="meta" style="margin-top: 0">
        {{ action === 'APPROVE' ? '支持买家后将按原支付渠道退款。' : '驳回需要填写理由，买家可见。' }}
      </p>
      <el-input v-model="remark" type="textarea" :rows="4" maxlength="500" show-word-limit :placeholder="action === 'REJECT' ? '必填' : '选填'" />
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="submitArbitrate">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.btn { height: 34px; padding: 0 14px; border-radius: 999px; border: 1px solid var(--border); background: var(--surface); color: var(--fg); font-size: 12.5px; cursor: pointer; }
.btn:hover { border-color: var(--accent); color: var(--accent); }
.btn:disabled { opacity: .55; cursor: not-allowed; }
.btn-primary { background: var(--accent); border-color: var(--accent); color: #fff; }
.btn-primary:hover { background: var(--accent-deep); color: #fff; border-color: var(--accent-deep); }
.link { color: var(--accent); font-size: 12.5px; cursor: pointer; }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; }
.toolbar { display: flex; justify-content: space-between; gap: 16px; align-items: center; margin: 16px 0; flex-wrap: wrap; }
.search { display: flex; gap: 8px; }
.search-input { width: 240px; height: 34px; padding: 0 12px; border-radius: 8px; border: 1px solid var(--border); background: var(--surface); color: var(--fg); outline: none; }
.search-input:focus { border-color: var(--accent); }
.strong { font-weight: 600; }
.meta { color: var(--meta); font-size: 11.5px; }
.time-main {
  font-size: 12.5px;
  font-weight: 600;
  color: var(--ink-soft);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
  font-variant-numeric: tabular-nums;
}
.amount { color: var(--accent); font-weight: 600; }
.amount.big { font-size: 22px; }
.pager { display: flex; justify-content: flex-end; padding: 12px 16px; }
.drawer-body { min-height: 200px; }
.drawer-top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.kv { display: flex; justify-content: space-between; gap: 16px; padding: 8px 0; font-size: 13px; border-bottom: 1px solid var(--border); }
.kv span { color: var(--meta); flex: none; }
.kv b { font-weight: 500; text-align: right; word-break: break-all; }
.block-title { font-weight: 600; margin: 18px 0 8px; color: var(--fg); }
.item-row { display: flex; align-items: center; gap: 10px; padding: 8px 0; border-bottom: 1px solid var(--border); }
.item-row img { width: 44px; height: 44px; border-radius: 6px; object-fit: cover; background: var(--surface-2); }
.item-main { flex: 1; min-width: 0; }
.item-name { font-size: 13px; font-weight: 600; }
.quote { background: var(--surface-2); border-radius: 8px; padding: 9px 11px; font-size: 12.5px; color: var(--muted); }
.quote.small { margin-top: 5px; padding: 7px 9px; }
.timeline { display: flex; flex-direction: column; gap: 12px; margin-top: 8px; }
.tl-item { display: flex; gap: 10px; }
.tl-dot { width: 8px; height: 8px; border-radius: 50%; background: #3a4753; margin-top: 5px; flex: none; }
.tl-dot.on { background: var(--accent); box-shadow: 0 0 0 4px rgba(4, 159, 217, 0.18); }
.tl-title { font-size: 13px; font-weight: 600; }
.actions { display: flex; gap: 10px; justify-content: flex-end; margin-top: 20px; padding-top: 14px; border-top: 1px solid var(--border); }
.hint { color: var(--meta); font-size: 12.5px; }
.bad { color: var(--danger); }

@media (max-width: 680px) {
  .search { width: 100%; }
  .search-input { width: 100%; }
  .time-main { font-size: 12px; }
}
</style>
