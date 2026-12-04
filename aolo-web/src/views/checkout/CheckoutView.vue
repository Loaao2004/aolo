<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { checkoutPreview, createOrder, payOrder } from '@/api/member'
import { useCartStore } from '@/stores/cart'
import { formatMoney, specEntries } from '@/utils/format'
import type { CheckoutPreview, PaymentChannel } from '@/api/types'

const router = useRouter()
const cartStore = useCartStore()

const preview = ref<CheckoutPreview | null>(null)
const loading = ref(true)
const submitting = ref(false)
const requestId = ref('')
const addressId = ref<number | null>(null)
const remark = ref('')

const payDialog = ref(false)
const payOrderNo = ref('')
const payAmount = ref(0)
const channels = ref<PaymentChannel[]>([])
const channel = ref('MOCK')
const paying = ref(false)

const address = computed(() => preview.value?.addresses.find((item) => item.id === addressId.value) || null)

async function load() {
  loading.value = true
  try {
    const data = await checkoutPreview()
    preview.value = data
    addressId.value = data.defaultAddressId || data.addresses[0]?.id || null
  } catch {
    preview.value = null
  } finally {
    loading.value = false
  }
}

async function submit() {
  if (submitting.value || !preview.value) return
  if (!addressId.value) {
    ElMessage.warning('请先选择收货地址')
    router.push('/addresses')
    return
  }
  submitting.value = true
  try {
    // 同一个结算会话复用同一个 requestId：超时/断网重试是幂等的
    const res = await createOrder({
      requestId: requestId.value || (requestId.value = crypto.randomUUID()),
      addressId: addressId.value,
      remark: remark.value.trim() || undefined,
    })
    requestId.value = ''
    cartStore.refresh()
    payOrderNo.value = res.orderNo
    payAmount.value = res.payAmount
    try {
      const info = await import('@/api/member').then((m) => m.getPayment(res.orderNo))
      channels.value = info.channels || []
      channel.value = channels.value.find((item) => item.enabled)?.code || 'MOCK'
      payDialog.value = true
    } catch {
      // 订单已创建，只是收银台信息没取到，别让用户重复提交
      payDialog.value = false
      ElMessage.warning('订单已创建，请到订单列表继续支付')
      router.push(`/orders/${res.orderNo}`)
    }
  } catch (error) {
    const err = error as { code?: number; status?: number }
    if (err?.code === 400 || err?.code === 409 || err?.status === 409) {
      // 购物车已被其他端改动：换新的 requestId 并刷新清单，避免用户重复点
      requestId.value = crypto.randomUUID()
      await load()
      cartStore.refresh()
    }
  } finally {
    submitting.value = false
  }
}

async function doPay() {
  if (paying.value) return
  paying.value = true
  try {
    await payOrder(payOrderNo.value, channel.value)
    ElMessage.success('支付成功')
    payDialog.value = false
    router.push(`/orders/${payOrderNo.value}`)
  } finally {
    paying.value = false
  }
}

function later() {
  payDialog.value = false
  router.push('/orders')
}

onMounted(() => {
  requestId.value = crypto.randomUUID()
  load()
})
</script>

<template>
  <div v-loading="loading" class="container page">
    <h1 class="page-title">确认订单</h1>
    <p class="page-sub">核对收货信息与商品清单</p>

    <template v-if="preview">
      <section class="block card">
        <div class="block-head">收货地址</div>
        <div class="address-grid">
          <button
            v-for="item in preview.addresses"
            :key="item.id"
            class="address-card"
            :class="{ active: addressId === item.id }"
            @click="addressId = item.id"
          >
            <div class="addr-top">
              <strong>{{ item.receiverName }}</strong>
              <span class="meta">{{ item.receiverPhone }}</span>
              <span v-if="item.isDefault" class="pill orange">默认</span>
            </div>
            <div class="addr-text">{{ item.province }}{{ item.city }}{{ item.district }} {{ item.detailAddress }}</div>
          </button>
          <button class="address-card add" @click="router.push('/addresses')">＋ 新增/管理地址</button>
        </div>
      </section>

      <section class="block card">
        <div class="block-head">商品清单</div>
        <div v-for="group in preview.groups" :key="group.storeId" class="group">
          <div class="group-head">{{ group.storeName }}</div>
          <div v-for="item in group.items" :key="item.id" class="line">
            <img :src="item.mainImage || '/logo.svg'" class="line-img" :alt="item.productName" />
            <div class="line-main">
              <div class="line-name">{{ item.productName }}</div>
              <div class="meta">
                <span v-for="[key, value] in specEntries(item.specJson, item.specText)" :key="key">{{ key }}：{{ value }}　</span>
              </div>
            </div>
            <div class="meta">× {{ item.quantity }}</div>
            <div class="price">{{ formatMoney(item.subtotal) }}</div>
          </div>
        </div>
      </section>

      <section class="block card">
        <div class="block-head">备注</div>
        <el-input v-model="remark" type="textarea" :rows="2" maxlength="100" show-word-limit placeholder="给商家留言，选填" />
      </section>

      <section class="summary card">
        <div class="sum-line"><span>商品金额</span><strong>{{ formatMoney(preview.totalAmount) }}</strong></div>
        <div class="sum-line"><span>运费</span><strong>{{ formatMoney(preview.shippingFee) }}</strong></div>
        <div class="sum-total"><span>应付</span><span class="price">{{ formatMoney(preview.payAmount) }}</span></div>
        <el-button type="primary" size="large" class="submit" :loading="submitting" :disabled="submitting" @click="submit">提交订单</el-button>
        <div v-if="address" class="meta ship-to">寄送至：{{ address.province }}{{ address.city }}{{ address.district }} {{ address.detailAddress }}</div>
      </section>
    </template>

    <div v-else-if="!loading" class="empty-box">
      <div class="big">⌁</div>
      <div>没有可结算的商品，请先在购物车勾选</div>
      <el-button type="primary" class="empty-btn" @click="router.push('/cart')">回购物车</el-button>
    </div>

    <el-dialog v-model="payDialog" title="收银台" width="420px" :close-on-click-modal="false">
      <div class="pay-amount">
        <div class="meta">订单 {{ payOrderNo }}</div>
        <div class="price pay-num">{{ formatMoney(payAmount) }}</div>
      </div>
      <el-radio-group v-model="channel" class="pay-channels">
        <el-radio v-for="item in channels" :key="item.code" :value="item.code" :disabled="!item.enabled" border>
          {{ item.name }}
        </el-radio>
      </el-radio-group>
      <template #footer>
        <el-button :disabled="paying" @click="later">稍后支付</el-button>
        <el-button type="primary" :loading="paying" :disabled="paying" @click="doPay">模拟支付</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.block { padding: 18px 22px; margin-bottom: 16px; }
.block-head { font-size: 15px; font-weight: 800; margin-bottom: 14px; }
.address-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; }
.address-card { text-align: left; padding: 14px; border-radius: 12px; border: 1px solid var(--border); background: var(--surface); cursor: pointer; }
.address-card:hover { border-color: var(--border-strong); }
.address-card.active { border-color: var(--accent); box-shadow: 0 0 0 1px var(--accent) inset; }
.address-card.add { display: grid; place-items: center; color: var(--accent); font-size: 13px; border-style: dashed; }
.addr-top { display: flex; align-items: center; gap: 8px; margin-bottom: 6px; }
.addr-text { font-size: 12px; color: var(--muted); line-height: 1.6; }
.group + .group { border-top: 1px dashed var(--border); margin-top: 12px; padding-top: 12px; }
.group-head { font-size: 13px; font-weight: 700; margin-bottom: 8px; }
.line { display: flex; align-items: center; gap: 14px; padding: 10px 0; }
.line-img { width: 56px; height: 56px; border-radius: 8px; object-fit: cover; background: var(--surface-2); }
.line-main { flex: 1; min-width: 0; }
.line-name { font-size: 13px; font-weight: 600; }
.summary { padding: 20px 22px; display: flex; flex-direction: column; gap: 8px; }
.sum-line { display: flex; justify-content: space-between; font-size: 13px; color: var(--muted); }
.sum-total { display: flex; justify-content: space-between; align-items: baseline; border-top: 1px solid var(--border); padding-top: 12px; margin-top: 4px; }
.sum-total .price { font-size: 28px; }
.submit { margin-top: 10px; }
.ship-to { margin-top: 4px; }
.pay-amount { text-align: center; padding: 8px 0 18px; }
.pay-num { font-size: 32px; margin-top: 6px; }
.pay-channels { display: flex; flex-direction: column; gap: 8px; }
.pay-channels :deep(.el-radio) { margin-right: 0; width: 100%; }
.empty-btn { margin-top: 16px; }
</style>
