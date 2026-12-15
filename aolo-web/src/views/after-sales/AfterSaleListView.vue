<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import Icon from '@/components/Icon.vue'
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

function firstItem(row: AfterSaleListItem) {
  return row.items?.[0] || null
}

onMounted(load)
</script>

<template>
  <div class="container page after-sales-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <Icon name="chevron-right" :size="13" />
      <span class="current">退款/售后</span>
    </nav>

    <div class="page-head">
      <div>
        <p class="eyebrow">AFTER SALES</p>
        <h1 class="page-title">退款/售后</h1>
        <p class="page-desc">仅退款与退货退款的申请、进度和退款记录。打开任意记录查看处理时间线。</p>
      </div>
      <el-button @click="router.push('/orders')">我的订单</el-button>
    </div>

    <div class="chips">
      <button v-for="t in tabs" :key="t.key" class="chip" :class="{ on: filter === t.key }" type="button" @click="pick(t.key)">
        {{ t.label }}
      </button>
    </div>

    <div v-loading="loading" class="as-list">
      <article v-for="row in rows" :key="row.afterSaleNo" class="as-card" @click="open(row)">
        <header class="as-head">
          <div class="as-no">
            <span class="type" :class="row.type.toLowerCase()">{{ AFTER_SALE_TYPE_LABEL[row.type] || row.type }}</span>
            <span class="mono">{{ row.afterSaleNo }}</span>
            <span class="meta">{{ formatDateTime(row.createTime) }}</span>
          </div>
          <span class="pill" :class="AFTER_SALE_STATUS_TONE[row.status] || 'gray'">
            {{ AFTER_SALE_STATUS_LABEL[row.status] || row.status }}
          </span>
        </header>

        <div class="store-line">
          <Icon name="store" :size="15" />
          <span>{{ row.storeName }}</span>
        </div>

        <div v-if="firstItem(row)" class="as-product">
          <img :src="firstItem(row)!.productImage || '/logo.svg'" :alt="firstItem(row)!.productName" loading="lazy" />
          <div class="as-product-main">
            <b>{{ firstItem(row)!.productName }}</b>
            <span class="meta">{{ firstItem(row)!.skuSpec }} × {{ firstItem(row)!.quantity }}</span>
            <span v-if="(row.itemCount || row.items?.length || 1) > 1" class="meta">共 {{ row.itemCount || row.items?.length }} 件商品</span>
          </div>
        </div>
        <div v-else class="as-product fallback">
          <div class="as-product-main">
            <b>{{ row.reason || '售后商品' }}</b>
            <span class="meta">订单 {{ row.orderNo }} · 子单 {{ row.subOrderNo }}</span>
          </div>
        </div>

        <div class="as-meta">
          <span>售后原因：{{ row.reason || '—' }}</span>
          <span>退款金额 <b class="price sm">{{ formatMoney(row.refundAmount) }}</b></span>
        </div>

        <footer class="as-foot">
          <span class="meta">订单 {{ row.orderNo }} · 子单 {{ row.subOrderNo }}</span>
          <span class="more">查看详情 <Icon name="chevron-right" :size="14" /></span>
        </footer>
      </article>

      <div v-if="empty" class="empty-box">
        <div class="big">⌁</div>
        <div>暂无售后记录</div>
        <p class="meta">在订单详情里可以对已支付/已完成订单申请退款。</p>
        <button class="btn btn-primary btn-sm" type="button" @click="router.push('/orders')">去我的订单</button>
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
  </div>
</template>

<style scoped>
.after-sales-page { padding-bottom: 72px; }
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.page-head { display: flex; justify-content: space-between; align-items: flex-start; gap: 16px; padding: 14px 0 20px; flex-wrap: wrap; }
.eyebrow { margin: 0; }
.page-title { font-family: var(--font-display); font-size: var(--fs-page); font-weight: 700; letter-spacing: -0.012em; line-height: 1.25; margin: 6px 0 0; }
.page-desc { color: var(--muted); font-size: 13.5px; margin-top: 6px; }
.chips { display: flex; gap: 8px; flex-wrap: wrap; margin-bottom: 20px; }
.chip { border: 1px solid var(--border); background: var(--surface); border-radius: 999px; padding: 7px 15px; font-size: 13px; color: var(--muted); cursor: pointer; transition: all .15s; }
.chip:hover { border-color: var(--border-strong); color: var(--fg); }
.chip.on { background: var(--ink); border-color: var(--ink); color: #fff; font-weight: 600; }

.as-list { display: flex; flex-direction: column; gap: 16px; min-height: 120px; }
.as-card { background: var(--surface); border: 1px solid var(--border); border-radius: var(--radius-card); padding: 18px 20px; cursor: pointer; transition: border-color .15s, box-shadow .15s; }
.as-card:hover { border-color: var(--accent); box-shadow: 0 10px 24px rgba(30, 25, 20, .06); }
.as-head { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; }
.as-no { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.as-no .mono { font-size: 12.5px; font-weight: 600; font-variant-numeric: tabular-nums; }
.type { font-size: 11px; padding: 2px 8px; border-radius: 999px; background: var(--surface-warm); color: var(--muted); }
.type.return_refund { background: #fff3e0; color: #b45309; }
.store-line { display: flex; align-items: center; gap: 6px; margin: 12px 0 10px; font-size: 12.5px; color: var(--muted); }
.store-line span { color: var(--fg); font-weight: 600; }
.as-product { display: flex; align-items: center; gap: 12px; padding: 12px; background: var(--surface-warm); border-radius: 14px; }
.as-product img { width: 66px; height: 66px; flex: none; object-fit: contain; background: #fff; border-radius: 10px; padding: 6px; }
.as-product-main { flex: 1; min-width: 0; display: flex; flex-direction: column; gap: 3px; }
.as-product-main b { font-size: 13.5px; font-weight: 600; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.as-product .price.sm { font-size: 15px; font-weight: 700; color: var(--price); }
.as-meta { display: flex; flex-wrap: wrap; gap: 18px; margin-top: 12px; font-size: 12.5px; color: var(--muted); }
.as-meta b.price.sm { color: var(--price); font-size: 15px; }
.as-foot { display: flex; align-items: center; justify-content: space-between; gap: 12px; flex-wrap: wrap; margin-top: 12px; padding-top: 12px; border-top: 1px dashed var(--border); }
.more { display: inline-flex; align-items: center; gap: 2px; color: var(--muted); font-size: 12.5px; }
.empty-box { padding: 56px 24px; }
.empty-box p { margin: 6px 0 16px; }
.pager { display: flex; justify-content: flex-end; padding: 6px 0; }

@media (max-width: 720px) {
  .as-card { padding: 16px; border-radius: var(--radius-card); }
  .as-no .mono { word-break: break-all; }
  .as-product { align-items: flex-start; }
  .pager { justify-content: center; }
}
</style>
