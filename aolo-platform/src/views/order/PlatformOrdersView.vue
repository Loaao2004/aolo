<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { getPlatformOrder, listPlatformOrders } from '@/api/orders'
import type { PlatformOrder, PlatformOrderDetail } from '@/api/types'
import { useOverviewStore } from '@/stores/overview'

const route = useRoute()
const overview = useOverviewStore()

const ORDER_PILL: Record<string, string> = {
  UNPAID: 'warn',
  PAID: 'primary',
  COMPLETED: 'success',
  CLOSED: 'gray',
  REFUNDED: 'danger',
}
const ORDER_LABEL: Record<string, string> = {
  UNPAID: '待支付',
  PAID: '已支付',
  COMPLETED: '已完成',
  CLOSED: '已关闭',
  REFUNDED: '已退款',
}
const SUB_PILL: Record<string, string> = {
  UNPAID: 'warn',
  TO_SHIP: 'warn',
  SHIPPED: 'primary',
  COMPLETED: 'success',
  CANCELLED: 'gray',
}
const SUB_LABEL: Record<string, string> = {
  UNPAID: '待支付',
  TO_SHIP: '待发货',
  SHIPPED: '已发货',
  COMPLETED: '已完成',
  CANCELLED: '已取消',
}

const STATUS_OPTIONS = [
  { key: '', label: '全部状态' },
  { key: 'UNPAID', label: '待支付' },
  { key: 'PAID', label: '已支付' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'CLOSED', label: '已关闭' },
  { key: 'REFUNDED', label: '已退款' },
]

const status = ref('')
/** 顶栏全局搜索按订单号直达（/orders?orderNo=xxx） */
const orderNo = ref(typeof route.query.orderNo === 'string' ? route.query.orderNo : '')
const loading = ref(false)
const rows = ref<PlatformOrder[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })

const drawer = reactive({
  open: false,
  loading: false,
  data: null as PlatformOrderDetail | null,
})

const totalPages = computed(() => Math.max(1, Math.ceil(page.total / page.pageSize)))
/** 仅本页合计：明确标注口径，不冒充全量 */
const pageAmount = computed(() => rows.value.reduce((sum, row) => sum + Number(row.payAmount || 0), 0))

function money(value?: number | null) {
  return Number(value ?? 0).toLocaleString('zh-CN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
}

function formatFull(value?: string | null) {
  return value ? value.replace('T', ' ').slice(0, 16) : '—'
}

function shortMoment(value?: string | null) {
  return value ? value.replace('T', ' ').slice(5, 16) : '—'
}

async function load() {
  loading.value = true
  try {
    const result = await listPlatformOrders({
      status: status.value || undefined,
      orderNo: orderNo.value.trim() || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = result.list ?? []
    page.total = result.total ?? 0
  } finally {
    loading.value = false
  }
}

function query() {
  page.pageNum = 1
  load()
}

function reset() {
  status.value = ''
  orderNo.value = ''
  page.pageNum = 1
  load()
}

function goPage(next: number) {
  if (next < 1 || next > totalPages.value) return
  page.pageNum = next
  load()
}

async function openDetail(row: PlatformOrder) {
  drawer.open = true
  drawer.loading = true
  drawer.data = null
  try {
    drawer.data = await getPlatformOrder(row.orderNo)
  } catch {
    ElMessage.error('订单详情加载失败')
  } finally {
    drawer.loading = false
  }
}

watch(
  () => route.query.orderNo,
  (value) => {
    if (typeof value !== 'string' || value === orderNo.value) return
    orderNo.value = value
    page.pageNum = 1
    load()
  },
)

onMounted(async () => {
  await load()
  try {
    await overview.load()
  } catch {
    /* 概览失败不阻塞列表 */
  }
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">订单监管</h1>
        <p class="page-desc">全平台订单只读视图，可按状态与订单号检索；点击任意行查看子订单、商品明细与退款记录。</p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-outline btn-sm" type="button" :disabled="loading" @click="load">
          <AppIcon name="trending-up" :size="14" />刷新
        </button>
      </div>
    </div>

    <section class="card" aria-labelledby="orders-title">
      <div class="card-head">
        <h2 id="orders-title" class="card-title">订单列表 <span>主订单维度 · 详情可看子订单</span></h2>
        <span class="tag">数据实时</span>
      </div>

      <div class="filter-bar">
        <span class="filter-label">筛选</span>
        <div class="select-wrap">
          <select v-model="status" class="select" aria-label="订单状态">
            <option v-for="item in STATUS_OPTIONS" :key="item.key" :value="item.key">{{ item.label }}</option>
          </select>
        </div>
        <span class="divider" aria-hidden="true" />
        <label class="search-field" style="width: 230px">
          <AppIcon name="search" :size="14" />
          <input v-model="orderNo" type="search" placeholder="订单号 O2026…" aria-label="订单号" @keyup.enter="query" />
        </label>
        <div class="toolbar-end">
          <button class="btn btn-ghost btn-sm" type="button" @click="reset">重置</button>
          <button class="btn btn-primary btn-sm" type="button" @click="query">查询</button>
        </div>
      </div>

      <div class="summary-bar">
        <div class="summary-cell">
          <span>累计订单</span>
          <b class="num">{{ overview.dashboard?.orderTotal ?? 0 }}<small>笔 · 全平台</small></b>
        </div>
        <div class="summary-cell">
          <span>累计成交</span>
          <b class="num"><span class="cur">¥</span>{{ money(overview.dashboard?.salesTotal) }}</b>
        </div>
        <div class="summary-cell">
          <span>本页实付合计</span>
          <b class="num"><span class="cur">¥</span>{{ money(pageAmount) }}<small>{{ rows.length }} 笔</small></b>
        </div>
        <div class="summary-note">
          <AppIcon name="info" :size="13" />
          前两项为全平台累计口径（与分页无关）；第三项为本页合计。
        </div>
      </div>

      <div class="table-wrap">
        <table class="data">
          <thead>
            <tr>
              <th>订单号</th>
              <th>收货人</th>
              <th class="col-hide-sm">买家备注</th>
              <th class="num">实付</th>
              <th>状态</th>
              <th class="col-hide-md">下单时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody v-if="rows.length">
            <tr v-for="row in rows" :key="row.orderNo" style="cursor: pointer" @click="openDetail(row)">
              <td class="no-wrap">
                <span class="order-no mono">{{ row.orderNo }}</span>
                <span class="sub">{{ row.payTime ? '支付于 ' + shortMoment(row.payTime) : '未支付' }}</span>
              </td>
              <td class="no-wrap">
                {{ row.receiverName || '—' }}
                <span class="sub num">{{ row.receiverPhone || '—' }}</span>
              </td>
              <td class="col-hide-sm">
                <span class="muted" style="font-size: 11.5px">{{ row.remark || '—' }}</span>
              </td>
              <td class="num amount"><span class="cur">¥</span>{{ money(row.payAmount) }}</td>
              <td class="no-wrap">
                <span class="pill" :class="ORDER_PILL[row.status] || 'gray'">{{ ORDER_LABEL[row.status] || row.status }}</span>
              </td>
              <td class="time-cell num col-hide-md">{{ shortMoment(row.createTime) }}</td>
              <td class="no-wrap">
                <div class="row-actions">
                  <button class="link-btn" type="button" @click.stop="openDetail(row)">详情</button>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
        <div v-if="!rows.length" class="empty">
          <AppIcon name="inbox" :size="32" />
          <b>{{ loading ? '加载中…' : '没有符合条件的订单' }}</b>
          <p>调整状态或订单号后重试。</p>
        </div>
      </div>

      <div class="card-foot">
        <span class="pager-total">共 {{ page.total }} 条 · 每页 {{ page.pageSize }} 条</span>
        <div class="pager">
          <button class="page-btn" type="button" :disabled="page.pageNum <= 1" aria-label="上一页" @click="goPage(page.pageNum - 1)">上一页</button>
          <button class="page-btn is-active" type="button" aria-current="page">{{ page.pageNum }} / {{ totalPages }}</button>
          <button class="page-btn" type="button" :disabled="page.pageNum >= totalPages" aria-label="下一页" @click="goPage(page.pageNum + 1)">下一页</button>
        </div>
      </div>
    </section>

    <el-drawer v-model="drawer.open" size="600px" :title="drawer.data?.orderNo || '订单详情'">
      <div v-loading="drawer.loading" style="min-height: 200px">
        <template v-if="drawer.data">
          <div class="drawer-block">
            <div class="drawer-label"><AppIcon name="info" :size="13" />订单信息</div>
            <dl class="kv-list" style="grid-template-columns: 84px minmax(0, 1fr)">
              <dt>订单状态</dt>
              <dd><span class="pill" :class="ORDER_PILL[drawer.data.status] || 'gray'">{{ ORDER_LABEL[drawer.data.status] || drawer.data.status }}</span></dd>
              <dt>下单时间</dt><dd class="num">{{ formatFull(drawer.data.createTime) }}</dd>
              <dt>支付时间</dt><dd class="num">{{ formatFull(drawer.data.payTime) }}</dd>
              <dt>商品金额</dt><dd class="num">¥{{ money(drawer.data.totalAmount) }}</dd>
              <dt>运费</dt><dd class="num">¥{{ money(drawer.data.shippingFee) }}</dd>
              <dt>实付金额</dt><dd class="num"><b>¥{{ money(drawer.data.payAmount) }}</b></dd>
              <dt>收货人</dt><dd>{{ drawer.data.receiverName }} · {{ drawer.data.receiverPhone }}</dd>
              <dt>收货地址</dt><dd>{{ drawer.data.receiverAddress || '—' }}</dd>
              <dt v-if="drawer.data.remark">买家备注</dt><dd v-if="drawer.data.remark">{{ drawer.data.remark }}</dd>
            </dl>
          </div>

          <div v-for="sub in drawer.data.subs" :key="sub.subOrderNo" class="drawer-block">
            <div class="drawer-label">
              <AppIcon name="store" :size="13" />{{ sub.storeName || '店铺' }} · 子订单
              <span class="pill" style="margin-left: 6px" :class="SUB_PILL[sub.status] || 'gray'">{{ SUB_LABEL[sub.status] || sub.status }}</span>
            </div>
            <dl class="kv-list" style="grid-template-columns: 84px minmax(0, 1fr)">
              <dt>子订单号</dt><dd class="mono">{{ sub.subOrderNo }}</dd>
              <dt>实付</dt><dd class="num">¥{{ money(sub.payAmount) }}</dd>
              <dt v-if="sub.logisticsNo">物流</dt>
              <dd v-if="sub.logisticsNo">{{ sub.logisticsCompany }} {{ sub.logisticsNo }}</dd>
              <dt v-if="sub.shipTime">发货时间</dt><dd v-if="sub.shipTime" class="num">{{ formatFull(sub.shipTime) }}</dd>
            </dl>
            <div v-for="item in sub.items" :key="`${sub.subOrderNo}-${item.skuId}`" class="panel-kv" style="align-items: flex-start; margin-top: 6px">
              <span style="max-width: 66%; display: inline-flex; gap: 8px">
                <img class="thumb" :src="item.productImage || '/logo.svg'" alt="" style="width: 36px; height: 36px" />
                <span>
                  {{ item.productName }}<br />
                  <small class="muted">{{ item.skuSpec }} × {{ item.quantity }} · ¥{{ money(item.price) }}</small>
                </span>
              </span>
              <b class="num">¥{{ money(item.totalAmount) }}</b>
            </div>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>
