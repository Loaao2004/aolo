<script setup lang="ts">
import { onMounted, reactive, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { getPlatformOrder, listPlatformOrders } from '@/api/orders'
import type { PlatformOrder, PlatformOrderDetail } from '@/api/types'
import { ORDER_STATUS, SUB_ORDER_STATUS, formatDateTime, formatMoney } from '@/utils/format'

type Filter = 'ALL' | 'UNPAID' | 'PAID' | 'COMPLETED' | 'CLOSED'

const route = useRoute()
const filter = ref<Filter>('ALL')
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

const tabs: Array<{ key: Filter; label: string }> = [
  { key: 'ALL', label: '全部' },
  { key: 'UNPAID', label: '待支付' },
  { key: 'PAID', label: '已支付' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'CLOSED', label: '已关闭' },
]

async function load() {
  loading.value = true
  try {
    const result = await listPlatformOrders({
      status: filter.value === 'ALL' ? undefined : filter.value,
      orderNo: orderNo.value.trim() || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = result.list
    page.total = result.total
  } finally {
    loading.value = false
  }
}

function pickFilter(key: Filter) {
  filter.value = key
  page.pageNum = 1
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

onMounted(load)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Orders</span>
        <h1 class="page-title">订单监管</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="orderNo"
          placeholder="搜索订单号"
          clearable
          style="width: 220px"
          @keyup.enter="page.pageNum = 1; load()"
          @clear="page.pageNum = 1; load()"
        />
        <el-button @click="load">刷新</el-button>
      </div>
    </header>

    <div class="toolbar-row">
      <div class="chip-row">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          class="f-chip"
          :class="{ 'is-active': filter === tab.key }"
          @click="pickFilter(tab.key)"
        >
          {{ tab.label }}
        </button>
      </div>
      <span class="toolbar-hint">只读视图，平台不参与发货与状态变更</span>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <el-table-column label="订单号" min-width="210">
          <template #default="{ row }"><span class="mono strong">{{ row.orderNo }}</span></template>
        </el-table-column>
        <el-table-column label="买家 ID" width="100" align="center">
          <template #default="{ row }"><span class="mono muted">{{ row.memberId }}</span></template>
        </el-table-column>
        <el-table-column label="收货人" min-width="150">
          <template #default="{ row }">
            <div class="cell-stack">
              <span>{{ row.receiverName }}</span>
              <span class="mono meta">{{ row.receiverPhone }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="实付金额" width="130" align="center">
          <template #default="{ row }"><span class="mono">{{ formatMoney(row.payAmount) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="`order-${row.status.toLowerCase()}`">
              <span class="dot" />{{ ORDER_STATUS[row.status] ?? row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="下单时间" width="165" align="center">
          <template #default="{ row }"><span class="mono muted nowrap">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click="openDetail(row)">查看</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有匹配的订单" :image-size="80" />
        </template>
      </el-table>

      <div v-if="page.total > 0" class="pager">
        <el-pagination
          v-model:current-page="page.pageNum"
          v-model:page-size="page.pageSize"
          :total="page.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="page.pageNum = 1; load()"
        />
      </div>
    </div>

    <el-drawer v-model="drawer.open" size="580px" :title="undefined" @closed="drawer.data = null">
      <template #header>
        <div class="drawer-head">
          <div>
            <p class="section-label">Order Detail</p>
            <h2 class="drawer-title">{{ drawer.data?.orderNo ?? '订单详情' }}</h2>
          </div>
          <span v-if="drawer.data" class="status-pill" :class="`order-${drawer.data.status.toLowerCase()}`">
            <span class="dot" />{{ ORDER_STATUS[drawer.data.status] ?? drawer.data.status }}
          </span>
        </div>
      </template>

      <div v-loading="drawer.loading" class="drawer-body">
        <template v-if="drawer.data">
          <div class="amount-strip">
            <div><span class="field-k">商品金额</span><span class="amount mono">{{ formatMoney(drawer.data.totalAmount) }}</span></div>
            <div><span class="field-k">运费</span><span class="amount mono">{{ formatMoney(drawer.data.shippingFee) }}</span></div>
            <div><span class="field-k">实付</span><span class="amount mono accent">{{ formatMoney(drawer.data.payAmount) }}</span></div>
          </div>

          <p class="section-label">收货信息</p>
          <div class="info-grid">
            <div><span class="field-k">收货人</span><span class="field-v">{{ drawer.data.receiverName }} · {{ drawer.data.receiverPhone }}</span></div>
            <div class="span2"><span class="field-k">地址</span><span class="field-v">{{ drawer.data.receiverAddress }}</span></div>
            <div><span class="field-k">下单时间</span><span class="field-v mono">{{ formatDateTime(drawer.data.createTime) }}</span></div>
            <div><span class="field-k">支付时间</span><span class="field-v mono">{{ formatDateTime(drawer.data.payTime) }}</span></div>
            <div><span class="field-k">关闭时间</span><span class="field-v mono">{{ formatDateTime(drawer.data.closeTime) }}</span></div>
          </div>
          <p v-if="drawer.data.remark" class="remark">买家备注：{{ drawer.data.remark }}</p>

          <p class="section-label" style="margin-top: 24px">子订单</p>
          <div v-for="sub in drawer.data.subs" :key="sub.id" class="sub-card">
            <div class="sub-head">
              <div class="cell-stack">
                <span class="strong">{{ sub.storeName }}</span>
                <span class="mono meta">{{ sub.subOrderNo }}</span>
              </div>
              <div class="sub-right">
                <span class="status-pill" :class="`sub-${sub.status.toLowerCase()}`">
                  <span class="dot" />{{ SUB_ORDER_STATUS[sub.status] ?? sub.status }}
                </span>
                <span class="mono">{{ formatMoney(sub.payAmount) }}</span>
              </div>
            </div>
            <div v-if="sub.logisticsNo" class="logistics mono">
              {{ sub.logisticsCompany }} · {{ sub.logisticsNo }} · {{ formatDateTime(sub.shipTime) }}
            </div>
            <div v-for="item in sub.items" :key="item.skuId" class="item-row">
              <el-image :src="item.productImage" fit="cover" class="item-img">
                <template #error><div class="img-fallback">无图</div></template>
              </el-image>
              <div class="item-main">
                <span class="item-name">{{ item.productName }}</span>
                <span class="meta">{{ item.skuSpec || '默认规格' }}</span>
              </div>
              <span class="mono muted">×{{ item.quantity }}</span>
              <span class="mono">{{ formatMoney(item.totalAmount) }}</span>
            </div>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.cell-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.strong {
  font-weight: 600;
  color: var(--fg);
}

.meta {
  font-size: 11px;
  color: var(--meta);
}

.drawer-head {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  gap: 16px;
}

.drawer-title {
  margin: 4px 0 0;
  font-family: var(--font-display);
  font-size: 22px;
  font-weight: 600;
  color: var(--fg);
}

.drawer-body {
  min-height: 200px;
}

.amount-strip {
  display: grid;
  grid-template-columns: repeat(3, 1fr);
  gap: 12px;
  padding: 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--surface-2);
  margin-bottom: 24px;
}

.amount {
  display: block;
  margin-top: 4px;
  font-size: 20px;
  color: var(--fg);
}

.amount.accent {
  color: var(--accent-hover);
}

.info-grid {
  display: grid;
  grid-template-columns: 1fr 1fr;
  gap: 14px 24px;
  margin-top: 8px;
}

.info-grid > div {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding-bottom: 10px;
  border-bottom: 1px solid var(--border);
}

.info-grid .field-k {
  font-size: 11px;
  color: var(--meta);
  letter-spacing: 0.04em;
}

.info-grid .field-v {
  font-size: 13px;
  color: var(--fg);
  word-break: break-all;
}

.info-grid .span2 {
  grid-column: span 2;
}

.remark {
  margin: 14px 0 0;
  font-size: 12px;
  color: var(--muted);
}

.sub-card {
  margin-top: 12px;
  padding: 16px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--surface);
}

.sub-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.sub-right {
  display: flex;
  align-items: center;
  gap: 14px;
  font-size: 14px;
}

.logistics {
  margin-top: 10px;
  padding: 6px 10px;
  border-radius: 6px;
  background: var(--surface-2);
  font-size: 11px;
  color: var(--muted);
}

.item-row {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
  padding-top: 12px;
  border-top: 1px solid var(--border);
  font-size: 13px;
}

.item-img {
  width: 40px;
  height: 40px;
  border-radius: 6px;
  border: 1px solid var(--border);
  flex: 0 0 40px;
}

.img-fallback {
  width: 100%;
  height: 100%;
  display: grid;
  place-items: center;
  font-size: 10px;
  color: var(--meta);
  background: var(--surface-2);
}

.item-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.item-name {
  color: var(--fg);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
</style>
