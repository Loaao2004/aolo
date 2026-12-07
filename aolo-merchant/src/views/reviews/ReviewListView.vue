<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { listMerchantReviews, replyReview, type MerchantReview } from '@/api/reviews'
import { formatDateTime } from '@/utils/format'

const rows = ref<MerchantReview[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const loading = ref(false)

const dialog = reactive({
  open: false,
  saving: false,
  review: null as MerchantReview | null,
  reply: '',
})

const avg = computed(() => {
  if (!rows.value.length) return '—'
  return (rows.value.reduce((s, r) => s + r.rating, 0) / rows.value.length).toFixed(1)
})
const repliedCount = computed(() => rows.value.filter((r) => r.merchantReply).length)

async function load() {
  loading.value = true
  try {
    const res = await listMerchantReviews({ pageNum: pageNum.value, pageSize: pageSize.value })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function openReply(row: MerchantReview) {
  dialog.review = row
  dialog.reply = row.merchantReply || ''
  dialog.open = true
}

async function saveReply() {
  if (!dialog.review) return
  if (!dialog.reply.trim()) {
    ElMessage.warning('请填写回复内容')
    return
  }
  dialog.saving = true
  try {
    await replyReview(dialog.review.id, dialog.reply.trim())
    ElMessage.success('回复已发布')
    dialog.open = false
    await load()
  } finally {
    dialog.saving = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="eyebrow">REVIEWS</div>
        <h1>评价管理</h1>
        <p class="page-sub">查看本店商品评价并回复买家，回复会展示在商品详情页。</p>
      </div>
      <button class="btn btn-ghost" @click="load">刷新</button>
    </div>

    <div class="stats">
      <div class="stat"><span class="stat-label">评价总数</span><div class="stat-value">{{ total }}<small> 条</small></div></div>
      <div class="stat"><span class="stat-label">当前页平均分</span><div class="stat-value">{{ avg }}<small> 分</small></div></div>
      <div class="stat"><span class="stat-label">已回复</span><div class="stat-value">{{ repliedCount }}<small> / {{ rows.length }}</small></div></div>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" row-key="id">
        <el-table-column label="商品" min-width="230">
          <template #default="{ row }">
            <div class="goods">
              <img :src="row.productImage || '/logo.svg'" :alt="row.productName" />
              <div>
                <div class="name">{{ row.productName }}</div>
                <div class="meta">{{ row.skuSpec }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="评价" min-width="280">
          <template #default="{ row }">
            <div class="stars"><el-rate :model-value="row.rating" disabled /></div>
            <div class="content">{{ row.content || '（未填写文字评价）' }}</div>
            <div class="meta">{{ row.anonymous ? '匿名用户' : (row.memberName || '买家') }} · {{ formatDateTime(row.createTime) }}</div>
          </template>
        </el-table-column>
        <el-table-column label="商家回复" min-width="220">
          <template #default="{ row }">
            <div v-if="row.merchantReply" class="reply">{{ row.merchantReply }}</div>
            <span v-else class="meta">未回复</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="100" fixed="right">
          <template #default="{ row }">
            <button class="link" @click="openReply(row)">{{ row.merchantReply ? '修改回复' : '回复' }}</button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <span class="meta">共 {{ total }} 条评价</span>
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20]"
          layout="sizes, prev, pager, next"
          @current-change="load"
          @size-change="load"
        />
      </div>
    </div>

    <el-dialog v-model="dialog.open" title="回复评价" width="480px" :close-on-click-modal="false">
      <div v-if="dialog.review" class="quoted">“{{ dialog.review.content || '（无文字）' }}”</div>
      <el-input v-model="dialog.reply" type="textarea" :rows="4" maxlength="300" show-word-limit placeholder="感谢买家的反馈…" />
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="saveReply">发布回复</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.stats { display: grid; grid-template-columns: repeat(3, minmax(0, 1fr)); gap: 14px; margin: 18px 0 14px; }
.stat { border: 1px solid var(--border); border-radius: 10px; background: #fff; padding: 14px 16px; }
.stat-label { font-size: 12px; color: var(--muted); }
.stat-value { margin-top: 6px; font-size: 24px; font-weight: 600; }
.stat-value small { font-size: 12px; font-weight: 400; color: var(--muted); }
.table-card { margin-top: 0; }
.goods { display: flex; align-items: center; gap: 10px; }
.goods img { width: 44px; height: 44px; border-radius: 7px; object-fit: cover; background: #f4f2ee; }
.name { font-size: 13px; font-weight: 600; }
.meta { margin-top: 2px; font-size: 11.5px; color: var(--meta); }
.stars { transform: scale(.82); transform-origin: left top; }
.content { margin-top: 2px; font-size: 13px; line-height: 1.6; color: var(--fg); }
.reply { background: #faf9f7; border-radius: 6px; padding: 6px 8px; font-size: 12.5px; color: var(--muted); }
.link { border: 0; background: none; color: var(--accent); cursor: pointer; font-size: 13px; }
.link:hover { text-decoration: underline; }
.pager { display: flex; align-items: center; justify-content: space-between; padding: 12px 16px; border-top: 1px solid var(--border); }
.quoted { background: #faf9f7; border-radius: 8px; padding: 10px 12px; color: var(--muted); font-size: 13px; margin-bottom: 12px; }
</style>
