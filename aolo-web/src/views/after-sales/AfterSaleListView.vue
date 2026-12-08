<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ArrowRight } from '@element-plus/icons-vue'
import {
  AFTER_SALE_STATUS_LABEL,
  AFTER_SALE_STATUS_TONE,
  AFTER_SALE_TYPE_LABEL,
  listAfterSales,
  type AfterSaleListItem,
} from '@/api/after-sales'
import { formatDateTime, formatMoney } from '@/utils/format'

const router = useRouter()
const loading = ref(false)
const rows = ref<AfterSaleListItem[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const filter = ref('')
const tabs = [
  { key: '', label: '全部' },
  { key: 'PENDING_MERCHANT', label: '待商家处理' },
  { key: 'WAIT_BUYER_RETURN', label: '待退货' },
  { key: 'REFUNDING', label: '退款中' },
  { key: 'COMPLETED', label: '已完成' },
  { key: 'CANCELLED', label: '已取消' },
]

const empty = computed(() => !loading.value && rows.value.length === 0)

async function load() {
  loading.value = true
  try {
    const res = await listAfterSales({ status: filter.value || undefined, pageNum: pageNum.value, pageSize: pageSize.value })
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

function open(row: AfterSaleListItem) {
  router.push(`/after-sales/${row.afterSaleNo}`)
}

onMounted(load)
</script>

<template>
  <div class="container page">
    <div class="page-head">
      <div>
        <p class="eyebrow">AFTER SALES</p>
        <h1>退款/售后</h1>
        <p class="page-sub">仅退款与退货退款的申请、进度和退款记录。</p>
      </div>
      <el-button @click="router.push('/orders')">我的订单</el-button>
    </div>

    <div class="chips">
      <button v-for="t in tabs" :key="t.key" class="chip" :class="{ on: filter === t.key }" @click="pick(t.key)">
        {{ t.label }}
      </button>
    </div>

    <div v-loading="loading" class="list">
      <div v-for="row in rows" :key="row.afterSaleNo" class="card item-card" @click="open(row)">
        <div class="head">
          <div class="left">
            <span class="type" :class="row.type.toLowerCase()">{{ AFTER_SALE_TYPE_LABEL[row.type] || row.type }}</span>
            <span class="no mono">{{ row.afterSaleNo }}</span>
            <span class="meta">{{ formatDateTime(row.createTime) }}</span>
          </div>
          <span class="pill" :class="AFTER_SALE_STATUS_TONE[row.status] || 'gray'">
            {{ AFTER_SALE_STATUS_LABEL[row.status] || row.status }}
          </span>
        </div>
        <div class="body">
          <div class="store">{{ row.storeName }}</div>
          <div class="reason">原因：{{ row.reason || '—' }}</div>
          <div class="order meta">订单 {{ row.orderNo }} · 子单 {{ row.subOrderNo }}</div>
        </div>
        <div class="foot">
          <span class="refund">退款金额 <b>{{ formatMoney(row.refundAmount) }}</b></span>
          <span class="more">查看详情 <el-icon><ArrowRight /></el-icon></span>
        </div>
      </div>

      <div v-if="empty" class="card empty">
        <h2>暂无售后记录</h2>
        <p>在订单详情里可以对已支付/已完成订单申请退款。</p>
        <el-button type="primary" @click="router.push('/orders')">去我的订单</el-button>
      </div>
    </div>

    <div v-if="total > pageSize" class="pager">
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
</template>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; }
.chips { display: flex; gap: 10px; flex-wrap: wrap; margin: 18px 0; }
.chip { border: 1px solid var(--border); background: #fff; border-radius: 999px; padding: 7px 15px; font-size: 13px; color: var(--muted); cursor: pointer; }
.chip.on { background: var(--accent); border-color: var(--accent); color: #fff; }
.list { display: flex; flex-direction: column; gap: 14px; min-height: 120px; }
.item-card { padding: 16px 20px; cursor: pointer; transition: border-color .15s, box-shadow .15s; }
.item-card:hover { border-color: var(--accent); box-shadow: 0 8px 20px rgba(30, 25, 20, .05); }
.head { display: flex; justify-content: space-between; align-items: center; }
.left { display: flex; align-items: center; gap: 10px; min-width: 0; }
.type { font-size: 11px; padding: 2px 8px; border-radius: 999px; background: #f4f2ee; color: var(--muted); }
.type.return_refund { background: #fff3e0; color: #b45309; }
.no { font-weight: 600; font-size: 13.5px; }
.body { margin-top: 10px; display: flex; flex-direction: column; gap: 4px; }
.store { font-size: 14px; font-weight: 600; }
.reason { font-size: 13px; color: var(--muted); }
.foot { margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--border); display: flex; justify-content: space-between; align-items: center; }
.refund { font-size: 13px; color: var(--muted); }
.refund b { color: var(--accent-dark); font-size: 17px; }
.more { display: inline-flex; align-items: center; gap: 4px; color: var(--muted); font-size: 13px; }
.empty { padding: 40px; text-align: center; }
.empty h2 { margin: 0 0 6px; font-size: 17px; }
.empty p { color: var(--muted); font-size: 13px; margin: 0 0 16px; }
.pager { margin-top: 18px; display: flex; justify-content: flex-end; }
</style>
