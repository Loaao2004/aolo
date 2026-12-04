<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { cancelOrder, confirmSubOrder, getOrder, getPayment, payOrder } from '@/api/member'
import { formatDateTime, formatMoney, ORDER_STATUS, statusTone, SUB_ORDER_STATUS } from '@/utils/format'
import type { OrderDetail, PaymentChannel } from '@/api/types'

const route = useRoute()
const router = useRouter()
const order = ref<OrderDetail | null>(null)
const loading = ref(true)
const paying = ref(false)
const payDialog = ref(false)
const channels = ref<PaymentChannel[]>([])
const channel = ref('MOCK')
const payAmount = ref(0)

async function load() {
  loading.value = true
  try {
    order.value = await getOrder(route.params.orderNo as string)
  } finally {
    loading.value = false
  }
}

async function openPay() {
  if (!order.value) return
  payAmount.value = order.value.payAmount
  try {
    const info = await getPayment(order.value.orderNo)
    channels.value = info.channels || []
  } catch {
    channels.value = []
  }
  channel.value = channels.value.find((item) => item.enabled)?.code || 'MOCK'
  payDialog.value = true
}

async function doPay() {
  if (!order.value) return
  paying.value = true
  try {
    await payOrder(order.value.orderNo, channel.value)
    ElMessage.success('支付成功')
    payDialog.value = false
    load()
  } finally {
    paying.value = false
  }
}

async function cancel() {
  if (!order.value) return
  await ElMessageBox.confirm('取消后订单将关闭，确定继续？', '取消订单', { type: 'warning' })
  await cancelOrder(order.value.orderNo)
  ElMessage.success('订单已取消')
  load()
}

async function confirm(subOrderNo: string) {
  if (!order.value) return
  await ElMessageBox.confirm('确认已收到商品？', '确认收货', { type: 'warning' })
  await confirmSubOrder(order.value.orderNo, subOrderNo)
  ElMessage.success('已确认收货')
  load()
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page">
    <template v-if="order">
      <div class="detail-head">
        <div>
          <h1 class="page-title">订单详情</h1>
          <p class="page-sub">
            订单号 <span class="mono">{{ order.orderNo }}</span> · 下单 {{ formatDateTime(order.createTime) }}
          </p>
        </div>
        <span class="pill" :class="statusTone(order.status)">{{ ORDER_STATUS[order.status] || order.status }}</span>
      </div>

      <div class="grid">
        <div class="main">
          <section class="card block">
            <div class="block-head">收货信息</div>
            <div class="kv"><span>收货人</span><strong>{{ order.receiverName }} · {{ order.receiverPhone }}</strong></div>
            <div class="kv"><span>地址</span><strong>{{ order.receiverAddress }}</strong></div>
            <div v-if="order.remark" class="kv"><span>备注</span><strong>{{ order.remark }}</strong></div>
          </section>

          <section v-for="sub in order.subs" :key="sub.id" class="card block">
            <div class="sub-head">
              <div class="sub-title">{{ sub.storeName }}</div>
              <span class="pill" :class="statusTone(sub.status)">{{ SUB_ORDER_STATUS[sub.status] || sub.status }}</span>
            </div>
            <div class="sub-meta meta">
              子订单 {{ sub.subOrderNo }} · 下单 {{ formatDateTime(order.createTime) }}
            </div>
            <div v-if="sub.logisticsNo" class="sub-meta meta">
              物流 {{ sub.logisticsCompany }} {{ sub.logisticsNo }} · 发货 {{ formatDateTime(sub.shipTime) }}
            </div>
            <div class="items">
              <div v-for="item in sub.items" :key="item.id" class="item">
                <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
                <div class="item-main">
                  <router-link :to="`/products/${item.productId}`" class="item-name">{{ item.productName }}</router-link>
                  <div class="meta">{{ item.skuSpec }} × {{ item.quantity }}</div>
                </div>
                <div class="price">{{ formatMoney(item.price) }}</div>
              </div>
            </div>
            <div class="sub-total">
              <span class="meta">商品 {{ formatMoney(sub.totalAmount) }} · 运费 {{ formatMoney(0) }}</span>
              <span class="price">{{ formatMoney(sub.payAmount) }}</span>
            </div>
            <div v-if="sub.status === 'SHIPPED'" class="sub-actions">
              <el-button type="primary" plain @click="confirm(sub.subOrderNo)">确认收货</el-button>
            </div>
          </section>
        </div>

        <aside class="side card">
          <div class="side-title">金额</div>
          <div class="kv"><span>商品金额</span><strong>{{ formatMoney(order.totalAmount) }}</strong></div>
          <div class="kv"><span>运费</span><strong>{{ formatMoney(order.shippingFee) }}</strong></div>
          <div class="total"><span>实付</span><span class="price">{{ formatMoney(order.payAmount) }}</span></div>
          <el-button v-if="order.status === 'UNPAID'" type="primary" size="large" class="side-btn" @click="openPay">去支付</el-button>
          <el-button v-if="order.status === 'UNPAID'" size="large" class="side-btn" @click="cancel">取消订单</el-button>
          <el-button size="large" class="side-btn" @click="router.push('/orders')">返回订单列表</el-button>
          <div class="side-meta meta">支付时间 {{ formatDateTime(order.payTime) }}</div>
        </aside>
      </div>
    </template>

    <el-dialog v-model="payDialog" title="收银台" width="420px" :close-on-click-modal="false">
      <div class="pay-amount">
        <div class="meta">订单 {{ order?.orderNo }}</div>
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
.detail-head { display: flex; justify-content: space-between; align-items: flex-start; }
.mono { font-variant-numeric: tabular-nums; font-weight: 600; color: var(--fg); }
.grid { display: grid; grid-template-columns: 1fr 300px; gap: 20px; align-items: start; }
.main { display: flex; flex-direction: column; gap: 16px; }
.block { padding: 18px 22px; }
.block-head { font-size: 15px; font-weight: 800; margin-bottom: 12px; }
.kv { display: flex; justify-content: space-between; gap: 20px; font-size: 13px; color: var(--muted); padding: 5px 0; }
.kv strong { color: var(--fg); font-weight: 600; text-align: right; max-width: 70%; }
.sub-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 6px; }
.sub-title { font-weight: 800; font-size: 14px; }
.sub-meta { margin-bottom: 4px; }
.items { margin: 10px 0; }
.item { display: flex; align-items: center; gap: 12px; padding: 8px 0; }
.item img { width: 56px; height: 56px; border-radius: 8px; object-fit: cover; background: var(--surface-2); }
.item-main { flex: 1; min-width: 0; }
.item-name { font-size: 13px; font-weight: 600; }
.sub-total { display: flex; justify-content: space-between; align-items: baseline; border-top: 1px dashed var(--border); padding-top: 10px; }
.sub-actions { display: flex; justify-content: flex-end; margin-top: 10px; }
.side { padding: 20px 22px; position: sticky; top: 88px; }
.side-title { font-size: 15px; font-weight: 800; margin-bottom: 10px; }
.total { display: flex; justify-content: space-between; align-items: baseline; border-top: 1px solid var(--border); margin-top: 8px; padding-top: 12px; }
.total .price { font-size: 26px; }
.side-btn { width: 100%; margin: 10px 0 0; }
.side-meta { margin-top: 14px; }
.pay-amount { text-align: center; padding: 8px 0 18px; }
.pay-num { font-size: 32px; margin-top: 6px; }
.pay-channels { display: flex; flex-direction: column; gap: 8px; }
.pay-channels :deep(.el-radio) { margin-right: 0; width: 100%; }
@media (max-width: 1000px) { .grid { grid-template-columns: 1fr; } }
</style>
