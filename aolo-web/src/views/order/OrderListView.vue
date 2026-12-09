<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cancelOrder, confirmSubOrder, listOrders } from '@/api/member'
import { formatDateTime, formatMoney, ORDER_STATUS, statusTone, SUB_ORDER_STATUS } from '@/utils/format'
import type { Order } from '@/api/types'

const router = useRouter()
const tabs = [
  { label: '全部', value: 'ALL' },
  { label: '待支付', value: 'UNPAID' },
  { label: '待发货/待收货', value: 'PAID' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已关闭', value: 'CLOSED' },
]
const activeTab = ref('ALL')
const orders = ref<Order[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 6
const loading = ref(true)

async function load() {
  loading.value = true
  try {
    const res = await listOrders({
      status: activeTab.value === 'ALL' ? undefined : activeTab.value,
      pageNum: pageNum.value,
      pageSize,
    })
    orders.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function switchTab(value: string) {
  activeTab.value = value
  pageNum.value = 1
  load()
}

function changePage(page: number) {
  pageNum.value = page
  load()
}

function openPay(order: Order) {
  router.push(`/pay/${order.orderNo}`)
}

async function cancel(order: Order) {
  await ElMessageBox.confirm('取消后订单将关闭，确定继续？', '取消订单', { type: 'warning' })
  await cancelOrder(order.orderNo)
  ElMessage.success('订单已取消')
  load()
}

async function confirm(order: Order, subOrderNo: string) {
  await ElMessageBox.confirm('确认已收到商品？', '确认收货', { type: 'warning' })
  await confirmSubOrder(order.orderNo, subOrderNo)
  ElMessage.success('已确认收货')
  load()
}

onMounted(load)
</script>

<template>
  <div class="container page">
    <h1 class="page-title">我的订单</h1>
    <p class="page-sub">查看订单状态、支付与确认收货</p>

    <div class="tabs">
      <button v-for="tab in tabs" :key="tab.value" class="tab" :class="{ active: activeTab === tab.value }" @click="switchTab(tab.value)">
        {{ tab.label }}
      </button>
    </div>

    <div v-loading="loading">
      <div v-for="order in orders" :key="order.id" class="order card">
        <div class="order-head">
          <div class="head-left">
            <span class="order-no">{{ order.orderNo }}</span>
            <span class="meta">{{ formatDateTime(order.createTime) }}</span>
          </div>
          <span class="pill" :class="statusTone(order.status)">{{ ORDER_STATUS[order.status] || order.status }}</span>
        </div>

        <div v-for="sub in order.subs" :key="sub.id" class="sub">
          <div class="sub-head">
            <span class="store">{{ sub.storeName }}</span>
            <span class="pill" :class="statusTone(sub.status)">{{ SUB_ORDER_STATUS[sub.status] || sub.status }}</span>
            <span v-if="sub.logisticsNo" class="meta">{{ sub.logisticsCompany }} {{ sub.logisticsNo }}</span>
          </div>
          <div class="items">
            <router-link v-for="item in sub.items" :key="item.id" :to="`/products/${item.productId}`" class="item">
              <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
              <div class="item-main">
                <div class="item-name">{{ item.productName }}</div>
                <div class="meta">{{ item.skuSpec }} × {{ item.quantity }}</div>
              </div>
              <div class="price">{{ formatMoney(item.price) }}</div>
            </router-link>
          </div>
          <div class="sub-foot">
            <span class="meta">运费 {{ formatMoney(Number(sub.shippingFee || 0)) }}</span>
            <span class="sub-total">子订单 {{ formatMoney(sub.payAmount) }}</span>
            <el-button v-if="sub.status === 'SHIPPED'" size="small" type="primary" plain @click="confirm(order, sub.subOrderNo)">确认收货</el-button>
          </div>
        </div>

        <div class="order-foot">
          <span v-if="Number(order.discountAmount || 0) > 0" class="order-discount">已优惠 {{ formatMoney(Number(order.discountAmount)) }}</span>
          <span class="total">实付 <span class="price">{{ formatMoney(order.payAmount) }}</span></span>
          <div class="actions">
            <el-button v-if="order.status === 'UNPAID'" type="primary" @click="openPay(order)">去支付</el-button>
            <el-button v-if="order.status === 'UNPAID'" @click="cancel(order)">取消订单</el-button>
            <el-button @click="router.push(`/orders/${order.orderNo}`)">订单详情</el-button>
          </div>
        </div>
      </div>

      <div v-if="!loading && !orders.length" class="empty-box">
        <div class="big">⌁</div>
        <div>还没有订单，去挑点喜欢的</div>
        <el-button type="primary" class="empty-btn" @click="router.push('/products')">去逛逛</el-button>
      </div>

      <div v-if="total > pageSize" class="pager">
        <el-pagination background layout="prev, pager, next" :total="total" :page-size="pageSize" :current-page="pageNum" @current-change="changePage" />
      </div>
    </div>

  </div>
</template>

<style scoped>
.tabs { display: flex; gap: 8px; margin-bottom: 18px; }
.tab { padding: 8px 16px; border-radius: 999px; border: 1px solid var(--border); background: var(--surface); font-size: 13px; color: var(--muted); cursor: pointer; }
.tab.active { background: #1f2937; border-color: #1f2937; color: #fff; font-weight: 600; }
.order { padding: 18px 20px; margin-bottom: 16px; }
.order-head { display: flex; justify-content: space-between; align-items: center; padding-bottom: 12px; border-bottom: 1px solid var(--border); }
.head-left { display: flex; gap: 14px; align-items: baseline; }
.order-no { font-size: 13px; font-weight: 700; font-variant-numeric: tabular-nums; }
.sub { padding: 12px 0; border-bottom: 1px dashed var(--border); }
.sub:last-of-type { border-bottom: none; }
.sub-head { display: flex; align-items: center; gap: 10px; margin-bottom: 8px; }
.store { font-size: 13px; font-weight: 700; }
.items { display: flex; flex-direction: column; gap: 8px; }
.item { display: flex; align-items: center; gap: 12px; }
.item img { width: 52px; height: 52px; border-radius: 8px; object-fit: cover; background: var(--surface-2); }
.item-main { flex: 1; min-width: 0; }
.item-name { font-size: 13px; font-weight: 600; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.sub-foot { display: flex; align-items: center; justify-content: flex-end; gap: 16px; margin-top: 8px; }
.sub-total { font-size: 13px; font-weight: 600; }
.order-foot { display: flex; justify-content: space-between; align-items: center; padding-top: 14px; }
.order-discount { color: var(--accent); font-size: 12px; margin-right: auto; padding-left: 2px; }
.total { font-size: 13px; color: var(--muted); }
.total .price { font-size: 20px; margin-left: 4px; }
.actions { display: flex; gap: 8px; }
.pager { display: flex; justify-content: flex-end; padding: 8px 0; }
.pay-amount { text-align: center; padding: 8px 0 18px; }
.pay-num { font-size: 32px; margin-top: 6px; }
.empty-btn { margin-top: 16px; }

@media (max-width: 720px) {
  .tabs { flex-wrap: wrap; }
  .tab { white-space: nowrap; flex: none; }
  .order { padding: 16px; }
  .order-head { flex-wrap: wrap; row-gap: 8px; }
  .head-left { flex-wrap: wrap; row-gap: 4px; gap: 8px; }
  .order-no { word-break: break-all; }
  .sub-head { flex-wrap: wrap; row-gap: 6px; }
  .sub-foot { flex-wrap: wrap; row-gap: 6px; justify-content: flex-start; }
  .order-foot { flex-wrap: wrap; row-gap: 10px; }
  .actions { width: 100%; justify-content: flex-end; }
}
</style>
