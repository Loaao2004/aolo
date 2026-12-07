<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { CircleCheck, CircleClose, Loading } from '@element-plus/icons-vue'
import { getOrder } from '@/api/member'
import { formatDateTime, formatMoney } from '@/utils/format'
import type { OrderDetail } from '@/api/types'

const route = useRoute()
const router = useRouter()
const orderNo = (route.query.orderNo as string) || ''
const resultParam = (route.query.status as string) || ''

const order = ref<OrderDetail | null>(null)
const loading = ref(true)
const polling = ref(false)
const attempts = ref(0)
let timer: number | null = null

const paid = computed(() => order.value?.status === 'PAID')
const timedOut = computed(() => !paid.value && attempts.value >= 10)
const state = computed<'success' | 'waiting' | 'fail'>(() => {
  if (paid.value) return 'success'
  if (resultParam === 'FAIL') return 'fail'
  if (timedOut.value) return 'fail'
  return 'waiting'
})

async function load() {
  if (!orderNo) {
    router.replace('/orders')
    return
  }
  try {
    order.value = await getOrder(orderNo)
    if (order.value.status === 'PAID') {
      loading.value = false
      return
    }
  } catch {
    loading.value = false
    return
  }
  loading.value = false
  if (resultParam === 'FAIL') return
  startPolling()
}

function startPolling() {
  if (timer) return
  polling.value = true
  timer = window.setInterval(async () => {
    attempts.value += 1
    try {
      const latest = await getOrder(orderNo)
      order.value = latest
      if (latest.status === 'PAID' || attempts.value >= 10) {
        stopPolling()
      }
    } catch {
      if (attempts.value >= 10) stopPolling()
    }
  }, 2000)
}

function stopPolling() {
  polling.value = false
  if (timer) {
    clearInterval(timer)
    timer = null
  }
}

function repay() {
  router.replace({ name: 'pay', params: { orderNo } })
}

onMounted(load)
onBeforeUnmount(stopPolling)
</script>

<template>
  <div class="result-page">
    <div v-if="loading" class="panel" v-loading="true" style="height: 260px" />

    <div v-else class="panel">
      <div class="icon" :class="state">
        <el-icon v-if="state === 'success'"><CircleCheck /></el-icon>
        <el-icon v-else-if="state === 'waiting'" class="rotating"><Loading /></el-icon>
        <el-icon v-else><CircleClose /></el-icon>
      </div>

      <h1 v-if="state === 'success'">支付成功</h1>
      <h1 v-else-if="state === 'waiting'">正在确认支付结果</h1>
      <h1 v-else>支付未完成</h1>

      <p class="sub" v-if="state === 'success'">
        订单已支付，商家会尽快为你发货。
      </p>
      <p class="sub" v-else-if="state === 'waiting'">
        <template v-if="resultParam === 'PENDING'">支付宝已返回，正在等待支付结果…</template>
        <template v-else>已收到支付结果，正在与订单同步…</template>
        <span class="hint">如果已完成支付，请稍等几秒；也可以直接查看订单状态。</span>
      </p>
      <p class="sub" v-else>
        支付没有完成，订单仍为待支付。你可以重新支付，或稍后在订单列表继续。
      </p>

      <div v-if="order" class="meta">
        <div class="row"><span>订单号</span><b class="mono">{{ order.orderNo }}</b></div>
        <div class="row"><span>订单金额</span><b>{{ formatMoney(order.payAmount) }}</b></div>
        <div class="row" v-if="paid"><span>支付时间</span><b>{{ formatDateTime(order.payTime || undefined) }}</b></div>
      </div>

      <div class="actions">
        <el-button @click="router.push('/')">返回首页</el-button>
        <el-button v-if="!paid" type="primary" :loading="polling" @click="repay">重新支付</el-button>
        <el-button :type="paid ? 'primary' : 'default'" @click="router.push(`/orders/${orderNo}`)">查看订单</el-button>
      </div>
    </div>
  </div>
</template>

<style scoped>
.result-page { max-width: 560px; margin: 0 auto; padding: 48px 0 60px; }
.panel { background: #fff; border: 1px solid var(--border); border-radius: 16px; padding: 40px 36px 32px; text-align: center; }
.icon { width: 64px; height: 64px; border-radius: 50%; display: grid; place-items: center; margin: 0 auto 18px; font-size: 32px; }
.icon.success { background: #eaf7e9; color: #3f9d3a; }
.icon.waiting { background: #fff5e8; color: #e8963f; }
.icon.fail { background: #fdeceb; color: #d6453d; }
.rotating { animation: sp 1.2s linear infinite; }
@keyframes sp { to { transform: rotate(360deg); } }
h1 { margin: 0 0 10px; font-size: 24px; letter-spacing: -.02em; }
.sub { margin: 0 auto 22px; max-width: 360px; color: var(--muted); font-size: 13px; line-height: 1.7; }
.hint { display: block; margin-top: 6px; color: var(--meta); font-size: 12px; }
.meta { border: 1px solid var(--border); border-radius: 12px; padding: 6px 16px; text-align: left; }
.row { display: flex; justify-content: space-between; padding: 12px 0; border-bottom: 1px dashed var(--border); font-size: 13px; color: var(--muted); }
.row:last-child { border-bottom: none; }
.row b { color: var(--fg); font-weight: 600; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; font-size: 12px; }
.actions { display: flex; justify-content: center; gap: 10px; margin-top: 24px; }
</style>
