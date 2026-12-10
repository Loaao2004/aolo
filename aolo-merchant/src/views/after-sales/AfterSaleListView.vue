<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  AFTER_SALE_ACTION_LABEL,
  AFTER_SALE_STATUS_LABEL,
  AFTER_SALE_STATUS_TONE,
  AFTER_SALE_TYPE_LABEL,
  REFUND_STATUS_LABEL,
  approveAfterSale,
  confirmAfterSaleReceipt,
  getAfterSale,
  listAfterSales,
  rejectAfterSale,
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
const route = useRoute()

const drawer = ref(false)
const detail = ref<AfterSaleDetail | null>(null)
const detailLoading = ref(false)

const dialog = ref(false)
const dialogMode = ref<'approve' | 'reject' | 'receive' | null>(null)
const remark = ref('')
const acting = ref(false)

const chips = [
  { key: '', label: '全部' },
  { key: 'PENDING_MERCHANT', label: '待处理' },
  { key: 'WAIT_BUYER_RETURN', label: '待买家退货' },
  { key: 'BUYER_RETURNED', label: '待确认收货' },
  { key: 'PLATFORM_PENDING', label: '平台介入' },
  { key: 'REFUND_FAILED', label: '退款失败' },
  { key: 'COMPLETED', label: '已完成' },
]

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

function startAction(mode: 'approve' | 'reject' | 'receive') {
  if (!detail.value) return
  remark.value = ''
  dialogMode.value = mode
  dialog.value = true
}

async function submitAction() {
  if (!detail.value || !dialogMode.value) return
  const no = detail.value.afterSaleNo
  if (dialogMode.value === 'reject' && !remark.value.trim()) {
    ElMessage.warning('请填写拒绝原因')
    return
  }
  acting.value = true
  try {
    if (dialogMode.value === 'approve') {
      await approveAfterSale(no, { remark: remark.value.trim() || undefined })
      ElMessage.success('已同意售后')
    } else if (dialogMode.value === 'reject') {
      await rejectAfterSale(no, { remark: remark.value.trim() })
      ElMessage.success('已拒绝售后')
    } else {
      await confirmAfterSaleReceipt(no, { remark: remark.value.trim() || undefined })
      ElMessage.success('已确认收到退货')
    }
    dialog.value = false
    await Promise.all([load(), open({ ...detail.value })])
  } finally {
    acting.value = false
  }
}

async function quickReceive() {
  if (!detail.value) return
  try {
    await ElMessageBox.confirm('确认已收到买家退回的商品？确认后将进入退款流程。', '确认收货', {
      confirmButtonText: '确认收货',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch { return }
  acting.value = true
  try {
    await confirmAfterSaleReceipt(detail.value.afterSaleNo, {})
    ElMessage.success('已确认收货')
    await Promise.all([load(), open({ ...detail.value })])
  } finally {
    acting.value = false
  }
}

const initialAfterSaleNo = String(route.query.afterSaleNo || '').trim()
if (initialAfterSaleNo) keyword.value = initialAfterSaleNo

async function bootstrap() {
  await load()
  if (!initialAfterSaleNo) return
  const hit = rows.value.find((r) => r.afterSaleNo === initialAfterSaleNo)
  if (hit) open(hit)
}

onMounted(bootstrap)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <p class="eyebrow">AFTER SALES</p>
        <h1>售后管理</h1>
        <p class="page-sub">仅退款与退货退款工单，同意后退款按原支付渠道执行。</p>
      </div>
      <el-button @click="load">刷新</el-button>
    </div>

    <div class="toolbar">
      <div class="chips">
        <button v-for="c in chips" :key="c.key" class="chip" :class="{ on: filter === c.key }" @click="pick(c.key)">
          {{ c.label }}
        </button>
      </div>
      <div class="search">
        <el-input v-model="keyword" placeholder="搜索售后单号/订单号" clearable style="width: 220px" @keyup.enter="search" />
        <el-button @click="search">搜索</el-button>
      </div>
    </div>

    <div class="card table-card">
      <el-table v-loading="loading" :data="rows" class="w-full">
        <el-table-column label="售后单" min-width="210">
          <template #default="{ row }">
            <div class="mono no">{{ row.afterSaleNo }}</div>
            <div class="meta order-line">订单 {{ row.orderNo }}</div>
            <div class="meta order-line">子订单 {{ row.subOrderNo }}</div>
            <div class="meta">{{ formatDateTime(row.createTime) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="商品" min-width="220">
          <template #default="{ row }">
            <div v-if="row.items && row.items.length" class="prod-cell">
              <img class="prod-thumb" :src="row.items[0].productImage || '/logo.svg'" :alt="row.items[0].productName" />
              <div class="prod-main">
                <div class="prod-name">{{ row.items[0].productName }}</div>
                <div class="meta">
                  {{ row.items[0].skuSpec || '默认规格' }} × {{ row.items[0].quantity }}
                  <template v-if="(row.itemCount || row.items.length) > 1">· 共 {{ row.itemCount || row.items.length }} 件</template>
                </div>
              </div>
            </div>
            <span v-else class="meta">—</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="110">
          <template #default="{ row }">
            <span class="pill" :class="row.type === 'RETURN_REFUND' ? 'warn' : 'ok'">
              {{ AFTER_SALE_TYPE_LABEL[row.type] || row.type }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="原因" min-width="180" show-overflow-tooltip>
          <template #default="{ row }">{{ row.reason || '—' }}</template>
        </el-table-column>
        <el-table-column label="退款金额" width="120" align="right">
          <template #default="{ row }"><span class="amount">{{ formatMoney(row.refundAmount) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="130">
          <template #default="{ row }">
            <span class="status-pill" :class="AFTER_SALE_STATUS_TONE[row.status] || 'gray'">
              {{ AFTER_SALE_STATUS_LABEL[row.status] || row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="open(row)">处理</el-button>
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
          <div class="top">
            <div>
              <span class="status-pill" :class="AFTER_SALE_STATUS_TONE[detail.status] || 'gray'">
                {{ AFTER_SALE_STATUS_LABEL[detail.status] || detail.status }}
              </span>
              <span class="pill type">{{ AFTER_SALE_TYPE_LABEL[detail.type] || detail.type }}</span>
            </div>
            <div class="amount">{{ formatMoney(detail.refundAmount) }}</div>
          </div>

          <div class="kv"><span>订单号</span><b class="mono">{{ detail.orderNo }}</b></div>
          <div class="kv"><span>子订单</span><b class="mono">{{ detail.subOrderNo }}</b></div>
          <div class="kv"><span>申请时间</span><b>{{ formatDateTime(detail.createTime) }}</b></div>
          <div class="kv"><span>退款原因</span><b>{{ detail.reason || '—' }}</b></div>
          <div v-if="detail.description" class="kv"><span>补充说明</span><b>{{ detail.description }}</b></div>

          <div class="block-title">售后商品</div>
          <div v-for="item in detail.items" :key="item.orderItemId" class="item">
            <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
            <div class="item-main">
              <div class="name">{{ item.productName }}</div>
              <div class="meta">{{ item.skuSpec }} × {{ item.quantity }}</div>
            </div>
            <div class="amount">{{ formatMoney(item.refundAmount) }}</div>
          </div>

          <div v-if="detail.returnLogisticsNo" class="block">
            <div class="block-title">退货物流</div>
            <div class="kv"><span>物流</span><b>{{ detail.returnLogisticsCompany }} {{ detail.returnLogisticsNo }}</b></div>
            <div class="kv"><span>寄回时间</span><b>{{ formatDateTime(detail.returnTime) }}</b></div>
          </div>

          <div v-if="detail.refund" class="block">
            <div class="block-title">退款记录</div>
            <div class="kv"><span>退款单号</span><b class="mono">{{ detail.refund.refundNo }}</b></div>
            <div class="kv"><span>渠道 / 状态</span><b>{{ detail.refund.channel }} · {{ REFUND_STATUS_LABEL[detail.refund.status] || detail.refund.status }}</b></div>
            <div v-if="detail.refund.errorMsg" class="kv"><span>失败原因</span><b class="bad">{{ detail.refund.errorMsg }}</b></div>
          </div>

          <div class="block-title">处理进度</div>
          <div class="timeline">
            <div v-for="(log, idx) in detail.logs" :key="idx" class="tl-item">
              <span class="tl-dot" :class="{ on: idx === detail.logs.length - 1 }" />
              <div>
                <div class="tl-title">{{ AFTER_SALE_ACTION_LABEL[log.action] || log.action }}</div>
                <div class="meta">{{ formatDateTime(log.createTime) }}</div>
                <div v-if="log.remark" class="tl-remark">{{ log.remark }}</div>
              </div>
            </div>
          </div>

          <div class="actions">
            <template v-if="detail.status === 'PENDING_MERCHANT'">
              <el-button type="primary" :loading="acting" @click="startAction('approve')">同意售后</el-button>
              <el-button type="danger" plain :loading="acting" @click="startAction('reject')">拒绝</el-button>
            </template>
            <el-button v-else-if="detail.status === 'BUYER_RETURNED'" type="primary" :loading="acting" @click="quickReceive">
              确认收到退货
            </el-button>
            <span v-else-if="detail.status === 'WAIT_BUYER_RETURN'" class="hint">已同意退货，等待买家填写退货物流。</span>
            <span v-else-if="detail.status === 'PLATFORM_PENDING'" class="hint">买家已申请平台介入，等待平台仲裁。</span>
            <span v-else-if="detail.status === 'REFUND_FAILED'" class="hint bad">退款失败，等待平台重试退款。</span>
            <span v-else-if="detail.status === 'COMPLETED'" class="hint">售后已完成。</span>
          </div>
        </template>
      </div>
    </el-drawer>

    <el-dialog v-model="dialog" :title="dialogMode === 'reject' ? '拒绝售后' : '同意售后'" width="460px">
      <p class="meta" style="margin-top: 0">
        {{ dialogMode === 'reject' ? '请填写拒绝原因，买家可据此申请平台介入。' : '同意后按商品退款金额原路退回。' }}
      </p>
      <el-input v-model="remark" type="textarea" :rows="4" maxlength="500" show-word-limit :placeholder="dialogMode === 'reject' ? '必填' : '选填'" />
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="acting" @click="submitAction">确认</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; }
.toolbar { display: flex; justify-content: space-between; gap: 16px; align-items: center; margin: 16px 0; flex-wrap: wrap; }
.chips { display: flex; gap: 8px; flex-wrap: wrap; }
.chip { border: 1px solid var(--border); background: #fff; border-radius: 999px; padding: 6px 13px; font-size: 12.5px; color: var(--muted); cursor: pointer; }
.chip.on { background: var(--accent); border-color: var(--accent); color: #fff; }
.search { display: flex; gap: 8px; }
.no { font-weight: 600; font-size: 13px; }
.order-line { font-size: 11.5px; margin-top: 3px; }
.prod-cell { display: flex; align-items: center; gap: 10px; }
.prod-thumb { width: 38px; height: 38px; border-radius: 8px; object-fit: cover; background: #f4f2ee; flex: none; }
.prod-main { min-width: 0; }
.prod-name { font-size: 13px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.amount { color: var(--accent-dark); font-weight: 600; }
.pager { display: flex; justify-content: flex-end; padding: 12px 16px; }
.drawer-body { padding: 0 4px 20px; min-height: 200px; }
.top { display: flex; justify-content: space-between; align-items: center; margin-bottom: 14px; }
.top .amount { font-size: 22px; }
.type { margin-left: 8px; }
.kv { display: flex; justify-content: space-between; gap: 16px; padding: 7px 0; font-size: 13px; border-bottom: 1px dashed var(--border); }
.kv span { color: var(--muted); flex: none; }
.kv b { font-weight: 500; text-align: right; word-break: break-all; }
.block-title { font-weight: 600; margin: 16px 0 8px; }
.item { display: flex; align-items: center; gap: 10px; padding: 8px 0; border-bottom: 1px dashed var(--border); }
.item img { width: 44px; height: 44px; border-radius: 6px; object-fit: cover; background: #f4f2ee; }
.item-main { flex: 1; }
.name { font-size: 13px; font-weight: 600; }
.block { margin-top: 4px; }
.timeline { display: flex; flex-direction: column; gap: 12px; margin-top: 10px; }
.tl-item { display: flex; gap: 10px; }
.tl-dot { width: 8px; height: 8px; border-radius: 50%; background: #d9d5cd; margin-top: 5px; flex: none; }
.tl-dot.on { background: var(--accent); box-shadow: 0 0 0 4px var(--accent-soft); }
.tl-title { font-size: 13px; font-weight: 600; }
.tl-remark { font-size: 12.5px; color: var(--muted); background: #faf9f7; border-radius: 7px; padding: 7px 9px; margin-top: 4px; }
.actions { display: flex; gap: 10px; justify-content: flex-end; margin-top: 18px; padding-top: 14px; border-top: 1px solid var(--border); }
.hint { color: var(--muted); font-size: 12.5px; }
.hint.bad { color: var(--red); }
.bad { color: var(--red); }
</style>
