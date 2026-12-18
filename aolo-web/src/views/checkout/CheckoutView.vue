<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { checkoutPreview, createOrder, getCart } from '@/api/member'
import { listUsableCoupons, type MemberCoupon } from '@/api/coupons'
import { useCartStore } from '@/stores/cart'
import { formatMoney, specEntries } from '@/utils/format'
import type { CheckoutPreview } from '@/api/types'

const router = useRouter()
const cartStore = useCartStore()

const preview = ref<CheckoutPreview | null>(null)
const loading = ref(true)
const submitting = ref(false)
const requestId = ref('')
const addressId = ref<number | null>(null)
const remark = ref('')
const usableCoupons = ref<MemberCoupon[]>([])
const couponId = ref<number | undefined>(undefined)

const address = computed(() => preview.value?.addresses.find((item) => item.id === addressId.value) || null)

async function load() {
  loading.value = true
  try {
    const cart = await getCart()
    const checked = cart.stores.flatMap((s) => s.items).filter((i) => i.checked && !i.invalid)
    if (!checked.length) {
      preview.value = null
      return
    }
    const data = await checkoutPreview(couponId.value ? { memberCouponId: couponId.value } : undefined)
    preview.value = data
    if (!addressId.value) addressId.value = data.defaultAddressId || data.addresses[0]?.id || null
    if (data.memberCouponId) couponId.value = data.memberCouponId
    const storeAmounts = data.groups
      .map((group) => `${group.storeId}:${group.totalAmount}`)
      .join(',')
    const coupons = await listUsableCoupons(Number(data.totalAmount), storeAmounts)
    usableCoupons.value = coupons
    if (couponId.value && !coupons.some((c) => c.memberCouponId === couponId.value)) couponId.value = undefined
  } catch {
    preview.value = null
  } finally {
    loading.value = false
  }
}

async function onCouponChange() {
  const keepAddress = addressId.value
  await load()
  addressId.value = keepAddress || addressId.value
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
      memberCouponId: couponId.value || undefined,
    })
    requestId.value = ''
    cartStore.refresh()
    router.push(`/pay/${res.orderNo}`)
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

onMounted(() => {
  requestId.value = crypto.randomUUID()
  load()
})
</script>

<template>
  <div v-loading="loading" class="container page checkout-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <span class="sep">/</span>
      <router-link to="/cart">购物车</router-link>
      <span class="sep">/</span>
      <span class="current">确认订单</span>
    </nav>
    <header class="page-head">
      <div>
        <p class="eyebrow">CHECKOUT</p>
        <h1 class="page-title">确认订单</h1>
        <p class="page-sub">核对收货信息与商品清单，提交后进入支付。</p>
      </div>
    </header>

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
          <div class="group-foot">
            <span class="meta">{{ Number(group.shippingFee || 0) > 0 ? `运费 ${formatMoney(group.shippingFee)}` : '免运费' }}</span>
            <strong class="price">{{ formatMoney(group.payAmount) }}</strong>
          </div>
        </div>
      </section>

      <section class="block card">
        <div class="block-head">优惠券</div>
        <el-select v-model="couponId" clearable placeholder="选择优惠券" style="width: 100%" @change="onCouponChange">
          <el-option
            v-for="c in usableCoupons"
            :key="c.memberCouponId"
            :value="c.memberCouponId"
            :label="`${c.name}（满 ${formatMoney(c.thresholdAmount)} 减 ${formatMoney(c.discountAmount)}）${c.scope === 'STORE' ? '｜店铺券' : '｜平台券'}`"
          />
        </el-select>
        <div v-if="!usableCoupons.length" class="meta" style="margin-top: 8px">当前订单暂无可用优惠券</div>
      </section>

      <section class="block card">
        <div class="block-head">备注</div>
        <el-input v-model="remark" type="textarea" :rows="2" maxlength="100" show-word-limit placeholder="给商家留言，选填" />
      </section>

      <section class="summary card">
        <div class="sum-line"><span>商品金额</span><strong>{{ formatMoney(preview.totalAmount) }}</strong></div>
        <div class="sum-line"><span>运费</span><strong>{{ formatMoney(preview.shippingFee) }}</strong></div>
        <div v-if="Number(preview.discountAmount || 0) > 0" class="sum-line discount">
          <span>优惠券{{ preview.couponName ? ' · ' + preview.couponName : '' }}</span>
          <strong>-{{ formatMoney(Number(preview.discountAmount)) }}</strong>
        </div>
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

  </div>
</template>

<style scoped>
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.crumbs .sep { color: var(--border-strong); }
.page-head { padding: 14px 0 22px; }
.eyebrow { margin: 0 0 10px; }
.page-title { font-family: var(--font-display); font-size: var(--fs-page); font-weight: 700; letter-spacing: -0.012em; line-height: 1.25; margin: 0 0 6px; }
.page-sub { color: var(--muted); font-size: 13px; margin: 0; }
.group-foot { display: flex; justify-content: space-between; align-items: baseline; margin-top: 10px; padding-top: 10px; border-top: 1px dashed var(--border); font-size: 13px; }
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
.empty-btn { margin-top: 16px; }

@media (max-width: 720px) {
  .block { padding: 16px 14px; }
  .address-grid { grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 10px; }
  .address-card { padding: 12px; min-width: 0; }
  .address-card.add { grid-column: 1 / -1; }
  .addr-top { flex-wrap: wrap; row-gap: 2px; }
  .addr-top strong { word-break: break-all; }
}

/* ===== T-1218 批次4 · 买家结算 V4（仅视觉） ===== */
.block-head { font-family: var(--font-display); letter-spacing: -.01em; }
.address-card { border-radius: 14px; background: linear-gradient(165deg, #fffdfa, #fbf6ee); transition: border-color .18s ease, box-shadow .18s ease, transform .18s ease; }
.address-card:hover { transform: translateY(-2px); box-shadow: var(--shadow-1); }
.address-card.active { background: linear-gradient(165deg, #fff6ef, #fdeadd); border-color: var(--accent); box-shadow: 0 0 0 1px var(--accent) inset, 0 6px 16px rgba(227, 93, 47, .14); }
.line-img { border-radius: 12px; }
.summary { background: var(--grad-ink); border: 1px solid #3b3531; color: #f5efe6; position: sticky; top: 92px; }
.summary .sum-line { color: #b8aea2; }
.summary .sum-line b, .summary .sum-line strong { color: #f5efe6; }
.summary .sum-total { border-top-color: #453e38; }
.summary .sum-total span { color: #b8aea2; }
.summary .sum-total .price { color: #ffb08a; font-family: var(--font-display); }
.summary :deep(.el-button--primary) { background: var(--grad-sunset); border: none; box-shadow: var(--glow); }
@media (prefers-reduced-motion: reduce) { .address-card, .address-card:hover { transition: none; transform: none; } }
</style>
