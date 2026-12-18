<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import Icon from '@/components/Icon.vue'
import { cancelOrder, confirmSubOrder, listOrders } from '@/api/member'
import { formatDateTime, formatMoney, ORDER_STATUS, statusTone } from '@/utils/format'
import type { Order } from '@/api/types'

const router = useRouter()
const route = useRoute()
const tabs = [
  { label: '全部', value: 'ALL' },
  { label: '待支付', value: 'UNPAID' },
  { label: '待发货/待收货', value: 'PAID' },
  { label: '已完成', value: 'COMPLETED' },
  { label: '已关闭', value: 'CLOSED' },
]
const initialStatus = typeof route.query.status === 'string' && tabs.some((t) => t.value === route.query.status) ? (route.query.status as string) : 'ALL'
const activeTab = ref(initialStatus)
const orders = ref<Order[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 6
const loading = ref(true)

const empty = computed(() => !loading.value && orders.value.length === 0)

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
  <div class="container page orders-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <Icon name="chevron-right" :size="13" />
      <span class="current">我的订单</span>
    </nav>

    <div class="page-head">
      <div>
        <h1 class="page-title">我的订单</h1>
        <p class="page-desc">查看订单状态、支付与确认收货。多个店铺的订单会拆分为子订单分别发货。</p>
      </div>
      <span class="meta head-count">共 {{ total }} 笔订单</span>
    </div>

    <div class="chips order-tabs">
      <button
        v-for="tab in tabs"
        :key="tab.value"
        class="chip"
        :class="{ on: activeTab === tab.value }"
        type="button"
        @click="switchTab(tab.value)"
      >
        {{ tab.label }}
      </button>
    </div>

    <div v-loading="loading" class="order-list">
      <article v-for="order in orders" :key="order.id" class="order-card">
        <header class="order-head">
          <div class="order-no">
            <span class="mono">{{ order.orderNo }}</span>
            <span class="meta">{{ formatDateTime(order.createTime) }}</span>
          </div>
          <span class="pill" :class="statusTone(order.status)">{{ ORDER_STATUS[order.status] || order.status }}</span>
        </header>

        <div v-for="sub in order.subs" :key="sub.id" class="order-sub">
          <div class="store-line">
            <Icon name="store" :size="15" />
            <span>{{ sub.storeName }}</span>
            <span v-if="sub.logisticsNo" class="meta logi">· {{ sub.logisticsCompany }} {{ sub.logisticsNo }}</span>
          </div>
          <div class="order-items">
            <router-link
              v-for="item in sub.items"
              :key="item.id"
              :to="`/products/${item.productId}`"
              class="order-item"
            >
              <img :src="item.productImage || '/logo.svg'" :alt="item.productName" loading="lazy" />
              <div class="item-main">
                <b>{{ item.productName }}</b>
                <span class="meta">{{ item.skuSpec }} × {{ item.quantity }}</span>
              </div>
              <span class="price sm">{{ formatMoney(item.price) }}</span>
            </router-link>
          </div>
          <div v-if="sub.status === 'SHIPPED'" class="sub-confirm">
            <el-button size="small" type="primary" plain @click="confirm(order, sub.subOrderNo)">确认收货</el-button>
          </div>
        </div>

        <footer class="order-foot">
          <div class="order-sum">
            <span v-if="Number(order.discountAmount || 0) > 0" class="meta">已优惠 {{ formatMoney(Number(order.discountAmount)) }}</span>
            <span>实付 <b class="price">{{ formatMoney(order.payAmount) }}</b></span>
          </div>
          <div class="order-actions">
            <el-button v-if="order.status === 'UNPAID'" type="primary" @click="openPay(order)">去支付</el-button>
            <el-button v-if="order.status === 'UNPAID'" @click="cancel(order)">取消订单</el-button>
            <el-button @click="router.push(`/orders/${order.orderNo}`)">订单详情</el-button>
          </div>
        </footer>
      </article>

      <div v-if="empty" class="empty-box">
        <div class="big">⌁</div>
        <div>这里还没有订单</div>
        <p class="meta">换个状态看看，或者去挑几件好物。</p>
        <button class="btn btn-primary btn-sm" type="button" @click="router.push('/products')">去逛逛</button>
      </div>

      <div v-if="total > pageSize" class="pager">
        <el-pagination
          background
          layout="prev, pager, next"
          :total="total"
          :page-size="pageSize"
          :current-page="pageNum"
          @current-change="changePage"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.orders-page { padding-bottom: 72px; }
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 20px; padding: 14px 0 20px; flex-wrap: wrap; }
.page-title { font-family: var(--font-display); font-size: var(--fs-page); font-weight: 700; letter-spacing: -0.012em; line-height: 1.25; margin: 0; }
.page-desc { color: var(--muted); font-size: 13.5px; margin-top: 6px; }
.head-count { font-size: 12.5px; color: var(--muted); }
.chips { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 20px; }
.chip { border: 1px solid var(--border); background: var(--surface); border-radius: 999px; padding: 7px 15px; font-size: 13px; color: var(--muted); cursor: pointer; transition: all .15s; }
.chip:hover { border-color: var(--border-strong); color: var(--fg); }
.chip.on { background: var(--ink); border-color: var(--ink); color: #fff; font-weight: 600; }

.order-list { min-height: 120px; }
.order-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-card); padding: 18px 20px; margin-bottom: 16px; }
.order-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; padding-bottom: 14px; border-bottom: 1px solid var(--border); }
.order-no { display: flex; align-items: center; gap: 12px; flex-wrap: wrap; }
.order-no .mono { font-size: 12.5px; font-weight: 600; font-variant-numeric: tabular-nums; }
.order-sub { padding: 14px 0; border-bottom: 1px dashed var(--border); }
.order-sub:last-of-type { border-bottom: none; }
.store-line { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); margin-bottom: 10px; flex-wrap: wrap; }
.store-line span:first-of-type { color: var(--fg); font-weight: 600; }
.logi { margin-left: 2px; }
.order-items { display: flex; flex-direction: column; gap: 10px; }
.order-item { display: flex; align-items: center; gap: 12px; color: inherit; text-decoration: none; }
.order-item img { width: 64px; height: 64px; flex: none; object-fit: contain; background: #fff; border: 1px solid var(--border); border-radius: 12px; padding: 6px; }
.item-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.item-main b { font-size: 13.5px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.price.sm { font-size: 14px; font-weight: 700; color: var(--price); white-space: nowrap; }
.sub-confirm { display: flex; justify-content: flex-end; margin-top: 10px; }
.order-foot { display: flex; align-items: center; justify-content: space-between; gap: 16px; flex-wrap: wrap; padding-top: 14px; border-top: 1px solid var(--border); }
.order-sum { display: flex; align-items: baseline; gap: 12px; font-size: 13px; }
.order-sum .price { font-size: 22px; color: var(--price); font-weight: 800; }
.order-actions { display: flex; align-items: center; gap: 8px; flex-wrap: wrap; }
.pager { display: flex; justify-content: flex-end; padding: 8px 0; }
.empty-box { padding: 56px 24px; }
.empty-box p { margin: 6px 0 16px; }

@media (max-width: 720px) {
  .page-head { align-items: flex-start; }
  .order-card { padding: 16px; border-radius: var(--radius-card); }
  .order-head { row-gap: 8px; }
  .order-no .mono { word-break: break-all; }
  .order-foot { row-gap: 10px; }
  .order-actions { width: 100%; justify-content: flex-end; }
  .pager { justify-content: center; }
}

/* ===== T-1218 批次4 · 买家订单列表 V4（仅视觉） ===== */
.chip.on { background: var(--grad-ink); border-color: transparent; box-shadow: 0 4px 12px rgba(28, 25, 23, .25); }
.order-card { background: linear-gradient(165deg, #fffdfa, #fbf6ee); transition: box-shadow .2s ease, transform .2s ease, border-color .2s ease; }
.order-card:hover { transform: translateY(-2px); box-shadow: var(--shadow-2); border-color: #e0d5c4; }
.order-item img { border-radius: 14px; }
.order-sum .price { font-family: var(--font-display); }
.order-actions :deep(.el-button--primary) { background: var(--grad-sunset); border: none; box-shadow: var(--glow); }
@media (prefers-reduced-motion: reduce) { .order-card, .order-card:hover { transition: none; transform: none; } }
</style>
