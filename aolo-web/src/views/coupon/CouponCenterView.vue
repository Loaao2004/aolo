<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  claimCoupon,
  COUPON_STATUS,
  couponStatusTone,
  listAvailableCoupons,
  listMyCoupons,
  type AvailableCoupon,
  type MemberCoupon,
} from '@/api/coupons'
import { formatDateTime, formatMoney } from '@/utils/format'

const tab = ref<'center' | 'mine'>('center')
const available = ref<AvailableCoupon[]>([])
const mine = ref<MemberCoupon[]>([])
const mineStatus = ref<'ALL' | 'UNUSED' | 'USED' | 'EXPIRED'>('ALL')
const loading = ref(false)
const claiming = ref<string | null>(null)

const mineCounts = computed(() => ({
  all: mine.value.length,
  unused: mine.value.filter((c) => c.status === 'UNUSED').length,
  used: mine.value.filter((c) => c.status === 'USED').length,
  expired: mine.value.filter((c) => c.status === 'EXPIRED').length,
}))

async function loadCenter() {
  loading.value = true
  try {
    available.value = await listAvailableCoupons()
  } finally {
    loading.value = false
  }
}

async function loadMine() {
  loading.value = true
  try {
    mine.value = await listMyCoupons(mineStatus.value === 'ALL' ? undefined : mineStatus.value)
  } finally {
    loading.value = false
  }
}

function switchTab(next: 'center' | 'mine') {
  tab.value = next
  if (next === 'center') loadCenter()
  else loadMine()
}

function filterMine(status: 'ALL' | 'UNUSED' | 'USED' | 'EXPIRED') {
  mineStatus.value = status
  loadMine()
}

async function claim(item: AvailableCoupon) {
  if (!item.canClaim || claiming.value) return
  claiming.value = item.couponNo
  try {
    await claimCoupon(item.couponNo)
    ElMessage.success('领取成功，可在「我的优惠券」查看')
    await loadCenter()
  } finally {
    claiming.value = null
  }
}

function daysLeft(end: string) {
  const ms = new Date(end).getTime() - Date.now()
  if (ms <= 0) return '已结束'
  const days = Math.ceil(ms / 86400000)
  return days <= 1 ? '今天截止' : `${days} 天后截止`
}

onMounted(loadCenter)
</script>

<template>
  <div class="container page">
    <div class="page-head">
      <div>
        <div class="eyebrow">COUPONS</div>
        <h1>优惠券</h1>
        <p class="page-sub">领取平台优惠券，结算时自动抵扣。单笔订单限用一张。</p>
      </div>
    </div>

    <div class="tabs">
      <button class="tab" :class="{ 'is-active': tab === 'center' }" @click="switchTab('center')">领券中心</button>
      <button class="tab" :class="{ 'is-active': tab === 'mine' }" @click="switchTab('mine')">我的优惠券</button>
    </div>

    <div v-if="tab === 'center'" v-loading="loading" class="grid">
      <div v-for="item in available" :key="item.couponNo" class="coupon" :class="{ claimed: item.claimed }">
        <div class="c-left">
          <div class="c-amount">¥{{ Number(item.discountAmount).toFixed(0) }}</div>
          <div class="c-threshold">满 {{ formatMoney(item.thresholdAmount) }} 可用</div>
        </div>
        <div class="c-main">
          <div class="c-name">{{ item.name }}</div>
          <div class="c-desc">{{ item.description || '平台通用券，全店商品可用' }}</div>
          <div class="c-meta">
            <span>{{ formatDateTime(item.startTime) }} 至 {{ formatDateTime(item.endTime) }}</span>
            <span class="c-tip">{{ daysLeft(item.endTime) }}</span>
          </div>
          <div class="c-stock">剩余 {{ Math.max(item.totalQuantity - item.claimedQuantity, 0) }} 张</div>
        </div>
        <div class="c-action">
          <button
            v-if="!item.claimed && item.canClaim"
            class="btn-claim"
            :disabled="claiming === item.couponNo"
            @click="claim(item)"
          >
            {{ claiming === item.couponNo ? '领取中…' : '立即领取' }}
          </button>
          <span v-else-if="item.claimed" class="claimed-tag">已领取</span>
          <span v-else class="claimed-tag">已抢光</span>
        </div>
      </div>

      <div v-if="!loading && !available.length" class="empty">
        <p>暂无可领取的优惠券</p>
        <span>平台发券后会出现在这里</span>
      </div>
    </div>

    <div v-else class="mine">
      <div class="chip-row">
        <button class="f-chip" :class="{ 'is-active': mineStatus === 'ALL' }" @click="filterMine('ALL')">
          全部 <span class="n">{{ mineCounts.all }}</span>
        </button>
        <button class="f-chip" :class="{ 'is-active': mineStatus === 'UNUSED' }" @click="filterMine('UNUSED')">
          未使用 <span class="n">{{ mineCounts.unused }}</span>
        </button>
        <button class="f-chip" :class="{ 'is-active': mineStatus === 'USED' }" @click="filterMine('USED')">
          已使用 <span class="n">{{ mineCounts.used }}</span>
        </button>
        <button class="f-chip" :class="{ 'is-active': mineStatus === 'EXPIRED' }" @click="filterMine('EXPIRED')">
          已过期 <span class="n">{{ mineCounts.expired }}</span>
        </button>
      </div>

      <div v-loading="loading" class="grid">
        <div v-for="item in mine" :key="item.memberCouponNo" class="coupon" :class="{ used: item.status !== 'UNUSED' }">
          <div class="c-left">
            <div class="c-amount">¥{{ Number(item.discountAmount).toFixed(0) }}</div>
            <div class="c-threshold">满 {{ formatMoney(item.thresholdAmount) }} 可用</div>
          </div>
          <div class="c-main">
            <div class="c-name">{{ item.name }}</div>
            <div class="c-desc">{{ item.description || '平台通用券' }}</div>
            <div class="c-meta">
              <span v-if="item.status === 'UNUSED'">有效期至 {{ formatDateTime(item.endTime) }}</span>
              <span v-else-if="item.status === 'USED'">使用于订单 #{{ item.orderMainId }}</span>
              <span v-else>已过期</span>
            </div>
            <div class="c-stock">券号 {{ item.memberCouponNo }}</div>
          </div>
          <div class="c-action">
            <span class="status-pill" :class="couponStatusTone(item.status)">
              {{ COUPON_STATUS[item.status] || item.status }}
            </span>
          </div>
        </div>

        <div v-if="!loading && !mine.length" class="empty">
          <p>还没有优惠券</p>
          <button class="btn-claim" @click="switchTab('center')">去领券</button>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: flex-start; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.tabs { display: flex; gap: 22px; border-bottom: 1px solid var(--border); margin: 16px 0 18px; }
.tab { border: 0; background: none; padding: 0 0 10px; font-size: 14px; color: var(--muted); cursor: pointer; position: relative; }
.tab.is-active { color: var(--fg); font-weight: 600; }
.tab.is-active::after { content: ''; position: absolute; left: 0; right: 0; bottom: -1px; height: 2px; background: var(--accent); border-radius: 2px; }
.grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 14px; }
.coupon { display: flex; background: #fff; border: 1px solid var(--border); border-radius: 12px; overflow: hidden; min-height: 118px; }
.coupon.used { opacity: 0.62; }
.c-left { width: 116px; flex: none; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 4px; background: #fff4ef; border-right: 1px dashed #f0d3c8; }
.coupon.used .c-left { background: #f4f4f2; border-color: #e5e5e5; }
.c-amount { color: var(--accent); font-size: 28px; font-weight: 700; line-height: 1; }
.coupon.used .c-amount { color: #9a9a94; }
.c-threshold { font-size: 11px; color: #a06a58; }
.c-main { flex: 1; min-width: 0; padding: 12px 14px; }
.c-name { font-size: 14px; font-weight: 600; color: var(--fg); }
.c-desc { margin-top: 4px; font-size: 12px; color: var(--muted); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.c-meta { margin-top: 8px; font-size: 11.5px; color: var(--meta); display: flex; gap: 10px; flex-wrap: wrap; }
.c-tip { color: var(--accent); }
.c-stock { margin-top: 6px; font-size: 11px; color: var(--meta); }
.c-action { width: 96px; flex: none; display: flex; align-items: center; justify-content: center; }
.btn-claim { border: 1px solid var(--accent); background: var(--accent); color: #fff; border-radius: 999px; padding: 7px 14px; font-size: 12.5px; cursor: pointer; }
.btn-claim:disabled { opacity: .6; cursor: default; }
.claimed-tag { color: var(--meta); font-size: 12px; }
.empty { grid-column: 1 / -1; text-align: center; padding: 60px 0; color: var(--muted); }
.empty p { margin: 0 0 6px; font-size: 14px; }
.empty span { font-size: 12px; color: var(--meta); }
.chip-row { display: flex; gap: 8px; margin: 0 0 14px; flex-wrap: wrap; }
.f-chip { border: 1px solid var(--border); background: #fff; color: var(--muted); border-radius: 999px; padding: 6px 14px; font-size: 13px; cursor: pointer; transition: all .15s; }
.f-chip:hover { border-color: var(--accent); color: var(--accent); }
.f-chip.is-active { background: var(--accent); border-color: var(--accent); color: #fff; }
.f-chip .n { margin-left: 4px; font-size: 12px; opacity: .75; }

@media (max-width: 860px) {
  .grid { grid-template-columns: 1fr; }
}
@media (max-width: 480px) {
  .c-left { width: 96px; }
  .c-amount { font-size: 24px; }
  .c-main { padding: 12px; }
  .c-action { width: 88px; }
}

/* ---------- T-1218 V4：日落票券 + 墨色选中 ---------- */
.coupon { border-radius: 16px; background: linear-gradient(180deg, #fffdfb, #fdf8f2); box-shadow: var(--shadow-sm); transition: transform .2s var(--ease), box-shadow .2s var(--ease); }
.coupon:hover { transform: translateY(-3px); box-shadow: var(--shadow-md); }
.c-left { background: var(--grad-sunset); border-right: 1px dashed rgba(255, 255, 255, .5); }
.c-amount { color: #fff; font-family: var(--font-display); }
.c-threshold { color: rgba(255, 255, 255, .85); }
.coupon.used .c-left { background: #e7e2da; }
.coupon.used .c-amount, .coupon.used .c-threshold { color: #9a9a94; }
.btn-claim { background: var(--grad-sunset); border-color: transparent; box-shadow: 0 6px 14px rgba(227, 93, 47, .26); }
.f-chip.is-active { background: var(--grad-ink); border-color: transparent; }
.tab.is-active::after { background: var(--grad-sunset); height: 3px; }
@media (prefers-reduced-motion: reduce) { .coupon { transition: none; } }
</style>
