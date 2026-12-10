<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { ArrowLeft, Lock } from '@element-plus/icons-vue'
import { createPayment, getOrder, getPayment, getPaymentStatus, payOrder } from '@/api/member'
import { formatMoney } from '@/utils/format'
import type { PaymentChannel } from '@/api/types'

const route = useRoute()
const router = useRouter()
const orderNo = route.params.orderNo as string

interface ChannelView {
  code: string
  name: string
  desc: string
  enabled: boolean
  badge: string
  tone: 'mock' | 'alipay' | 'wechat'
}

const CHANNEL_META: Record<string, { name: string; desc: string; badge: string; tone: ChannelView['tone'] }> = {
  ALIPAY: { name: '支付宝沙箱', desc: '跳转支付宝沙箱完成支付', badge: '支', tone: 'alipay' },
  MOCK: { name: '模拟支付', desc: '本地测试通道，立即支付成功', badge: 'M', tone: 'mock' },
  WECHAT: { name: '微信支付', desc: '暂未开通', badge: '微', tone: 'wechat' },
}

const loading = ref(true)
const loadError = ref('')
const amount = ref(0)
const orderStatus = ref('')
const expireTime = ref<string | null>(null)
const channels = ref<PaymentChannel[]>([])
const channel = ref('MOCK')
const paying = ref(false)
const waiting = ref(false)
const pollTimer = ref<number | null>(null)
const now = ref(Date.now())
let clockTimer: number | null = null

const displayChannels = computed<ChannelView[]>(() => {
  const source = new Map(channels.value.map((item) => [item.code, item]))
  const order = ['ALIPAY', 'MOCK', 'WECHAT']
  return order.map((code) => {
    const meta = CHANNEL_META[code]
    const api = source.get(code)
    const enabled = code === 'WECHAT' ? false : Boolean(api?.enabled)
    return {
      code,
      name: meta.name,
      desc: code === 'WECHAT' ? '暂未开通' : api?.enabled ? meta.desc : '暂未开通',
      enabled,
      badge: meta.badge,
      tone: meta.tone,
    }
  })
})

const paid = computed(() => orderStatus.value === 'PAID')
const closed = computed(() => orderStatus.value === 'CLOSED' || orderStatus.value === 'CANCELLED')

const countdown = computed(() => {
  if (!expireTime.value) return ''
  const left = new Date(expireTime.value).getTime() - now.value
  if (left <= 0) return '已超时'
  const total = Math.floor(left / 1000)
  const mm = String(Math.floor(total / 60)).padStart(2, '0')
  const ss = String(total % 60).padStart(2, '0')
  return `${mm}:${ss}`
})

function gotoResult(status: 'SUCCESS' | 'FAIL' | 'PENDING') {
  router.replace({ name: 'pay-result', query: { orderNo, status } })
}

async function load() {
  loading.value = true
  loadError.value = ''
  try {
    const info = await getPayment(orderNo)
    amount.value = info.amount
    orderStatus.value = info.status
    expireTime.value = info.expireTime || null
    channels.value = info.channels || []
    if (info.status === 'PAID') {
      gotoResult('SUCCESS')
      return
    }
    if (closed.value) return
    const firstEnabled = displayChannels.value.find((item) => item.enabled)
    if (firstEnabled) channel.value = firstEnabled.code
    if (info.status !== 'PAID' && info.status !== 'CLOSED' && info.status !== 'CANCELLED') {
      startPolling()
    }
  } catch (error) {
    const err = error as { code?: number; msg?: string }
    loadError.value = err?.msg || '收银台信息加载失败'
  } finally {
    loading.value = false
  }
}

async function startPolling() {
  if (pollTimer.value) return
  waiting.value = true
  pollTimer.value = window.setInterval(async () => {
    try {
      let status = ''
      try {
        const res = await getPaymentStatus(orderNo)
        status = res.status
      } catch {
        const order = await getOrder(orderNo)
        status = order.status
      }
      if (status === 'PAID') {
        stopPolling()
        gotoResult('SUCCESS')
      } else if (status === 'CLOSED' || status === 'CANCELLED') {
        stopPolling()
        gotoResult('FAIL')
      }
    } catch {
      /* 轮询失败继续重试 */
    }
  }, 3000)
}

function stopPolling() {
  waiting.value = false
  if (pollTimer.value) {
    clearInterval(pollTimer.value)
    pollTimer.value = null
  }
}

async function pay() {
  if (paying.value || paid.value || closed.value) return
  const target = displayChannels.value.find((item) => item.code === channel.value)
  if (!target || !target.enabled) {
    ElMessage.warning('该支付方式暂未开通')
    return
  }
  paying.value = true
  try {
    if (target.code === 'MOCK') {
      await payOrder(orderNo, 'MOCK')
      gotoResult('SUCCESS')
      return
    }
    if (target.code === 'ALIPAY') {
      const res = await createPayment(orderNo, 'ALIPAY')
      if (!res.payUrl) {
        ElMessage.warning('支付宝支付暂未返回收银台地址，请稍后再试')
        return
      }
      window.open(res.payUrl, '_blank', 'noopener')
      ElMessage.success('已打开支付宝沙箱，完成支付后请回到本页')
      await startPolling()
    }
  } catch (error) {
    const err = error as { code?: number; status?: number; msg?: string }
    if (err?.status === 404 || err?.code === 404) {
      ElMessage.warning('支付宝支付接口还在接入，先使用模拟支付')
    } else if (err?.msg) {
      ElMessage.error(err.msg)
    }
  } finally {
    paying.value = false
  }
}

function later() {
  router.push(`/orders/${orderNo}`)
}

onMounted(() => {
  load()
  clockTimer = window.setInterval(() => (now.value = Date.now()), 1000)
})

onBeforeUnmount(() => {
  stopPolling()
  if (clockTimer) clearInterval(clockTimer)
})
</script>

<template>
  <div class="pay-page">
    <div class="crumb">
      <router-link to="/orders"><el-icon><ArrowLeft /></el-icon> 我的订单</router-link>
      <span>/</span>
      <span>收银台</span>
    </div>

    <div v-if="loading" class="panel" v-loading="true" style="height: 320px" />

    <div v-else-if="loadError" class="panel empty">
      <h2>收银台暂时打不开</h2>
      <p>{{ loadError }}</p>
      <el-button type="primary" @click="load">重试</el-button>
    </div>

    <template v-else>
      <div class="panel head">
        <div>
          <p class="eyebrow">CASHIER</p>
          <h1>收银台</h1>
          <p class="sub">
            订单 {{ orderNo }}
            <template v-if="closed">
              <span class="dot">·</span><b class="danger">订单已关闭</b>
            </template>
            <template v-else-if="countdown">
              <span class="dot">·</span>请在 <b :class="{ danger: countdown === '已超时' }">{{ countdown }}</b> 内完成支付
            </template>
          </p>
        </div>
        <div class="amount">
          <span>应付</span>
          <b>{{ formatMoney(amount) }}</b>
        </div>
      </div>

      <div class="panel">
        <div class="section-title">
          <h2>选择支付方式</h2>
          <span v-if="waiting" class="waiting"><i class="spin" />等待支付结果…</span>
        </div>

        <div class="channels">
          <button
            v-for="item in displayChannels"
            :key="item.code"
            class="channel"
            :class="[{ on: channel === item.code }, item.tone, { muted: !item.enabled }]"
            :disabled="!item.enabled || paid || closed"
            @click="channel = item.code"
          >
            <span class="badge" :class="item.tone">{{ item.badge }}</span>
            <span class="copy">
              <b>{{ item.name }}</b>
              <small>{{ item.desc }}</small>
            </span>
            <span class="tick" />
          </button>
        </div>

        <div v-if="closed" class="closed-tip">
          该订单已关闭，无法继续支付。你可以返回订单列表查看详情。
        </div>
        <div v-else class="pay-tip">
          <el-icon><Lock /></el-icon>
          <span>支付完成后订单会自动变为已支付。当前为沙箱/测试环境，不会产生真实扣款。</span>
        </div>

        <div class="actions">
          <template v-if="closed">
            <el-button type="primary" size="large" @click="later">查看订单</el-button>
          </template>
          <template v-else>
            <el-button :disabled="paying" @click="later">稍后支付</el-button>
            <el-button
              type="primary"
              size="large"
              :loading="paying"
              :disabled="paying || paid || !displayChannels.find((c) => c.code === channel)?.enabled"
              @click="pay"
            >
              立即支付 {{ formatMoney(amount) }}
            </el-button>
          </template>
        </div>
      </div>
    </template>
  </div>
</template>

<style scoped>
.pay-page { max-width: 720px; margin: 0 auto; padding: 24px 0 40px; }
.crumb { display: flex; align-items: center; gap: 8px; font-size: 12px; color: var(--meta); margin-bottom: 14px; }
.crumb a { color: var(--meta); display: inline-flex; align-items: center; gap: 4px; }
.panel { background: #fff; border: 1px solid var(--border); border-radius: 14px; padding: 24px 26px; margin-bottom: 16px; }
.head { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; }
.eyebrow { margin: 0 0 6px; color: var(--accent); letter-spacing: .18em; font-size: 11px; font-weight: 700; }
h1 { margin: 0; font-size: 30px; letter-spacing: -.03em; }
.sub { margin: 8px 0 0; font-size: 12.5px; color: var(--muted); }
.sub b { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; color: var(--fg); }
.sub b.danger { color: var(--red, #d93f21); }
.dot { margin: 0 6px; color: var(--meta); }
.amount { text-align: right; }
.amount span { display: block; font-size: 12px; color: var(--meta); }
.amount b { font-size: 34px; color: var(--accent); letter-spacing: -.02em; }
.section-title { display: flex; align-items: center; justify-content: space-between; margin-bottom: 14px; }
.section-title h2 { margin: 0; font-size: 15px; }
.waiting { display: inline-flex; align-items: center; gap: 6px; font-size: 12px; color: var(--accent); }
.spin { width: 12px; height: 12px; border: 2px solid rgba(232,85,47,.25); border-top-color: var(--accent); border-radius: 50%; animation: sp 1s linear infinite; }
@keyframes sp { to { transform: rotate(360deg); } }
.channels { display: grid; gap: 10px; }
.channel { display: flex; align-items: center; gap: 14px; padding: 14px 16px; border: 1px solid var(--border); border-radius: 12px; background: #fff; cursor: pointer; text-align: left; transition: border-color .15s, background .15s; }
.channel:hover:not(:disabled) { border-color: var(--accent); }
.channel.on { border-color: var(--accent); background: #fff8f4; }
.channel.muted { cursor: not-allowed; background: #fafaf9; }
.badge { width: 38px; height: 38px; border-radius: 10px; display: grid; place-items: center; font-weight: 700; font-size: 16px; color: #fff; flex: none; }
.badge.alipay { background: #1677ff; }
.badge.mock { background: #6b7280; }
.badge.wechat { background: #a8adb5; }
.copy { flex: 1; display: flex; flex-direction: column; gap: 2px; }
.copy b { font-size: 14px; color: var(--fg); }
.copy small { font-size: 12px; color: var(--meta); }
.channel.muted .copy b { color: var(--muted); }
.tick { width: 18px; height: 18px; border-radius: 50%; border: 1px solid var(--border); position: relative; flex: none; }
.channel.on .tick { border-color: var(--accent); background: var(--accent); }
.channel.on .tick::after { content: ''; position: absolute; left: 6px; top: 3px; width: 4px; height: 8px; border-right: 2px solid #fff; border-bottom: 2px solid #fff; transform: rotate(45deg); }
.closed-tip { margin-top: 16px; padding: 12px 14px; border-radius: 10px; background: #fff1ef; color: #b3341f; font-size: 13px; }

.pay-tip { display: flex; align-items: flex-start; gap: 8px; margin-top: 16px; padding: 10px 12px; background: #f7f6f3; border-radius: 9px; font-size: 12px; color: var(--muted); line-height: 1.6; }
.actions { display: flex; justify-content: flex-end; gap: 10px; margin-top: 20px; }
.empty { text-align: center; padding: 60px 20px; }
.empty h2 { margin: 0 0 8px; }
.empty p { color: var(--muted); font-size: 13px; margin: 0 0 16px; }
</style>
