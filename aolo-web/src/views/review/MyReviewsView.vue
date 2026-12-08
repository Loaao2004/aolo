<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  listMyReviews,
  listPendingReviews,
  type PendingReview,
  type Review,
} from '@/api/reviews'
import ReviewDialog from '@/components/ReviewDialog.vue'
import { formatDateTime, formatMoney } from '@/utils/format'

const tab = ref<'pending' | 'mine'>('pending')
const pending = ref<PendingReview[]>([])
const mine = ref<Review[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)

function onImgError(e: Event) {
  const img = e.target as HTMLImageElement
  if (!img.src.endsWith('/logo.svg')) img.src = '/logo.svg'
}
const dialog = ref(false)
const current = ref<PendingReview | null>(null)

async function loadPending() {
  loading.value = true
  try {
    pending.value = await listPendingReviews()
  } finally {
    loading.value = false
  }
}

async function loadMine() {
  loading.value = true
  try {
    const res = await listMyReviews({ pageNum: pageNum.value, pageSize: pageSize.value })
    mine.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function switchTab(t: 'pending' | 'mine') {
  tab.value = t
  if (t === 'pending') loadPending()
  else loadMine()
}

function openReview(item: PendingReview) {
  current.value = item
  dialog.value = true
}

function onSubmitted() {
  ElMessage.success('评价已发布，感谢分享')
  loadPending()
  if (tab.value === 'mine') loadMine()
}

onMounted(loadPending)
</script>

<template>
  <div class="container page">
    <div class="page-head">
      <div>
        <div class="eyebrow">REVIEWS</div>
        <h1>我的评价</h1>
        <p class="page-sub">已完成订单可以评价商品，评价会展示在商品详情页。</p>
      </div>
    </div>

    <div class="tabs">
      <button class="tab" :class="{ 'is-active': tab === 'pending' }" @click="switchTab('pending')">
        待评价
        <span v-if="pending.length" class="dot">{{ pending.length }}</span>
      </button>
      <button class="tab" :class="{ 'is-active': tab === 'mine' }" @click="switchTab('mine')">我的评价</button>
    </div>

    <div v-if="tab === 'pending'" v-loading="loading" class="list">
      <div v-for="item in pending" :key="item.orderItemId" class="card">
        <img :src="item.productImage || '/logo.svg'" :alt="item.productName" @error="onImgError" />
        <div class="main">
          <div class="name">{{ item.productName }}</div>
          <div class="meta">{{ item.skuSpec }} · {{ formatMoney(item.price) }} × {{ item.quantity }}</div>
          <div class="meta">订单 {{ item.orderNo }} · 收货 {{ formatDateTime(item.receiveTime) }}</div>
        </div>
        <el-button type="primary" @click="openReview(item)">去评价</el-button>
      </div>
      <el-empty v-if="!loading && !pending.length" description="没有待评价的商品，去逛逛吧" />
    </div>

    <div v-else v-loading="loading" class="list">
      <div v-for="r in mine" :key="r.id" class="review">
        <div class="review-head">
          <div class="goods">
            <img :src="r.productImage || '/logo.svg'" :alt="r.productName" @error="onImgError" />
            <div>
              <div class="name">{{ r.productName }}</div>
              <div class="meta">{{ r.skuSpec }}</div>
            </div>
          </div>
          <div class="right">
            <el-rate :model-value="r.rating" disabled />
            <span class="meta">{{ formatDateTime(r.createTime) }}</span>
          </div>
        </div>
        <p class="content">{{ r.content || '（未填写文字评价）' }}</p>
        <div v-if="r.images?.length" class="imgs">
          <img v-for="(img, i) in r.images" :key="i" :src="img" alt="评价图片" />
        </div>
        <div v-if="r.merchantReply" class="reply">商家回复：{{ r.merchantReply }}</div>
      </div>
      <div class="pager" v-if="total > 0">
        <span class="meta">共 {{ total }} 条评价</span>
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20]"
          layout="sizes, prev, pager, next"
          @current-change="loadMine"
          @size-change="loadMine"
        />
      </div>
      <el-empty v-if="!loading && !mine.length" description="还没有评价记录" />
    </div>

    <ReviewDialog v-model="dialog" :item="current" @submitted="onSubmitted" />
  </div>
</template>

<style scoped>
.page-head { display: flex; justify-content: space-between; align-items: flex-start; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.tabs { display: flex; gap: 22px; border-bottom: 1px solid var(--border); margin: 16px 0 18px; }
.tab { border: 0; background: none; padding: 0 0 10px; font-size: 14px; color: var(--muted); cursor: pointer; position: relative; }
.tab.is-active { color: var(--fg); font-weight: 600; }
.tab.is-active::after { content: ''; position: absolute; left: 0; right: 0; bottom: -1px; height: 2px; background: var(--accent); border-radius: 2px; }
.dot { display: inline-block; margin-left: 4px; min-width: 18px; padding: 0 5px; border-radius: 9px; background: var(--accent); color: #fff; font-size: 11px; line-height: 18px; }
.list { display: flex; flex-direction: column; gap: 12px; }
.card { display: flex; align-items: center; gap: 14px; background: #fff; border: 1px solid var(--border); border-radius: 12px; padding: 14px 16px; }
.card img { width: 64px; height: 64px; border-radius: 9px; object-fit: cover; background: #f4f2ee; }
.card .main { flex: 1; min-width: 0; }
.name { font-size: 14px; font-weight: 600; }
.meta { margin-top: 3px; font-size: 12px; color: var(--meta); }
.review { background: #fff; border: 1px solid var(--border); border-radius: 12px; padding: 16px; }
.review-head { display: flex; justify-content: space-between; gap: 12px; }
.goods { display: flex; gap: 10px; align-items: center; }
.goods img { width: 52px; height: 52px; border-radius: 8px; object-fit: cover; background: #f4f2ee; }
.right { display: flex; flex-direction: column; align-items: flex-end; gap: 6px; }
.content { margin: 12px 0 0; font-size: 14px; line-height: 1.7; white-space: pre-wrap; }
.imgs { display: flex; gap: 8px; margin-top: 10px; }
.imgs img { width: 76px; height: 76px; border-radius: 8px; object-fit: cover; border: 1px solid var(--border); }
.reply { margin-top: 12px; background: #faf9f7; border-radius: 8px; padding: 10px 12px; font-size: 13px; color: var(--muted); }
.pager { display: flex; align-items: center; justify-content: space-between; padding-top: 4px; }

@media (max-width: 720px) {
  .card { flex-wrap: wrap; align-items: flex-start; row-gap: 10px; padding: 12px; }
  .card img { width: 56px; height: 56px; }
  .card .main { flex: 1 1 60%; }
  .card .meta { word-break: normal; }
  .card :deep(.el-button) { margin-left: auto; }
  .review { padding: 14px 12px; }
  .review-head { flex-direction: column; gap: 10px; }
  .right { flex-direction: row; align-items: center; justify-content: space-between; width: 100%; }
  .pager { flex-direction: column; gap: 10px; align-items: flex-start; }
}
</style>
