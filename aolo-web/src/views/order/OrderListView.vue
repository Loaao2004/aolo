<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cancelOrder, confirmSubOrder, getPayment, listOrders, payOrder } from '@/api/member'
import { formatDateTime, formatMoney, ORDER_STATUS, statusTone, SUB_ORDER_STATUS } from '@/utils/format'
import type { Order, PaymentChannel } from '@/api/types'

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

const payDialog = ref(false)
const payOrderNo = ref('')
const payAmount = ref(0)
const channels = ref<PaymentChannel[]>([])
const channel = ref('MOCK')
const paying = ref(false)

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

async function openPay(order: Order) {
  payOrderNo.value = order.orderNo
  payAmount.value = order.payAmount
  try {
    const info = await getPayment(order.orderNo)
    channels.value = info.channels || []
    channel.value = channels.value.find((item) => item.enabled)?.code || 'MOCK'
  } catch {
    channels.value = []
    channel.value = 'MOCK'
  }
  payDialog.value = true
}

async function doPay() {
  paying.value = true
  try {
    await payOrder(payOrderNo.value, channel.value)
    ElMessage.success('支付成功')
    payDialog.value = false
    load()
  } finally {
    paying.value = false
  }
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
            <span class="meta">运费 {{ formatMoney(0) }}</span>
            <span class="sub-total">子订单 {{ formatMoney(sub.payAmount) }}</span>
            <el-button v-if="sub.status === 'SHIPPED'" size="small" type="primary" plain @click="confirm(order, sub.subOrderNo)">确认收货</el-button>
          </div>
        </div>

        <div class="order-foot">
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

    <el-dialog v-model="payDialog" title="收银台" width="420px" :close-on-click-modal="false">
      <div class="pay-amount">
        <div class="meta">订单 {{ payOrderNo }}</div>
        <div class="price pay-num">{{ formatMoney(payAmount) }}</div>
      </div>
      <el-radio-group v-model="channel" class="pay-channels">
        <el-radio v-for="item in channels" :key="item.code" :value="item.code" :disabled="!item.enabled" border>{{ item.name }}</el-radio>
      </el-radio-group>
      <template #footer>
        <el-button @click="payDialog = false">稍后支付</el-button>
        <el-button type="primary" :loading="paying" @click="doPay">模拟支付</el-button>
      </template>
    </el-dialog>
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
.total { font-size: 13px; color: var(--muted); }
.total .price { font-size: 20px; margin-left: 4px; }
.actions { display: flex; gap: 8px; }
.pager { display: flex; justify-content: flex-end; padding: 8px 0; }
.pay-amount { text-align: center; padding: 8px 0 18px; }
.pay-num { font-size: 32px; margin-top: 6px; }
.pay-channels { display: flex; flex-direction: column; gap: 8px; }
.pay-channels :deep(.el-radio) { margin-right: 0; width: 100%; }
.empty-btn { margin-top: 16px; }
</style>
