<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { approveProduct, listProductAudits, rejectProduct } from '@/api/product'
import type { ProductMerchant } from '@/api/types'
import { useOverviewStore } from '@/stores/overview'

const overview = useOverviewStore()

const REJECT_REASONS = [
  '主图含「全网最低价」等极限词，请替换后重提',
  '详情页宣称医疗/保健功效，缺少依据',
  '类目错放：商品应归入更准确的末级类目',
  '品牌授权链路不完整，疑似非授权渠道',
  '商品规格与价格描述不一致',
  '主图模糊或含水印，不符合图片规范',
]

const rows = ref<ProductMerchant[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 12
const keyword = ref('')
const loading = ref(false)
const acting = ref(false)

const selected = reactive(new Set<number>())
const reasons = reactive<Record<number, string>>({})

const totalPages = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const selectedCount = computed(() => selected.size)
const allChecked = computed({
  get: () => rows.value.length > 0 && rows.value.every((row) => selected.has(row.id)),
  set: (checked: boolean) => {
    rows.value.forEach((row) => {
      if (checked) selected.add(row.id)
      else selected.delete(row.id)
    })
  },
})

/** 本页超过 6 小时未处理的条目（以 updateTime=提交审核时间 计算，仅本页口径） */
const overdueCount = computed(() => {
  const sixHours = 6 * 3600 * 1000
  return rows.value.filter((row) => {
    const time = new Date(row.updateTime || row.createTime).getTime()
    return !Number.isNaN(time) && Date.now() - time > sixHours
  }).length
})

async function load() {
  loading.value = true
  try {
    const res = await listProductAudits({
      auditStatus: 'PENDING',
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = res.list ?? []
    total.value = res.total ?? 0
    selected.clear()
  } finally {
    loading.value = false
  }
}

function search() {
  pageNum.value = 1
  load()
}

function goPage(next: number) {
  if (next < 1 || next > totalPages.value) return
  pageNum.value = next
  load()
}

function toggle(row: ProductMerchant) {
  if (selected.has(row.id)) selected.delete(row.id)
  else selected.add(row.id)
}

function shortTime(value?: string | null) {
  return value ? value.replace('T', ' ').slice(5, 16) : '—'
}

function priceText(row: ProductMerchant) {
  if (row.minPrice === row.maxPrice) return Number(row.minPrice).toFixed(2)
  return `${Number(row.minPrice).toFixed(2)} ~ ${Number(row.maxPrice).toFixed(2)}`
}

async function refreshAll() {
  await Promise.all([load(), overview.load(true)])
}

async function approveOne(row: ProductMerchant) {
  acting.value = true
  try {
    await approveProduct(row.id, '')
    ElMessage.success(`已通过「${row.name}」`)
    await refreshAll()
  } catch {
    /* 拦截器已提示 */
  } finally {
    acting.value = false
  }
}

async function rejectOne(row: ProductMerchant) {
  const reason = (reasons[row.id] || '').trim()
  if (!reason) {
    ElMessage.warning('请先选择驳回原因')
    return
  }
  acting.value = true
  try {
    await rejectProduct(row.id, reason)
    ElMessage.success(`已驳回「${row.name}」`)
    delete reasons[row.id]
    await refreshAll()
  } catch {
    /* 拦截器已提示 */
  } finally {
    acting.value = false
  }
}

async function bulkApprove() {
  if (!selectedCount.value) return
  const ids = [...selected]
  try {
    await ElMessageBox.confirm(`批量通过已选的 ${ids.length} 件商品？`, '批量通过', {
      confirmButtonText: '通过',
      cancelButtonText: '取消',
      type: 'info',
    })
  } catch {
    return
  }
  acting.value = true
  try {
    const results = await Promise.allSettled(ids.map((id) => approveProduct(id, '批量审核通过')))
    const ok = results.filter((item) => item.status === 'fulfilled').length
    if (ok === ids.length) ElMessage.success(`已通过 ${ok} 件商品`)
    else ElMessage.warning(`通过 ${ok} 件，失败 ${ids.length - ok} 件`)
    await refreshAll()
  } finally {
    acting.value = false
  }
}

async function bulkReject() {
  if (!selectedCount.value) return
  let remark = ''
  try {
    const result = await ElMessageBox.prompt(
      `将驳回已选的 ${selectedCount.value} 件商品，请填写统一驳回原因（至少 10 字，会同步给商家）：`,
      '批量驳回',
      {
        confirmButtonText: '驳回',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputPlaceholder: '例如：主图含「全网最低价」等极限词，请替换后重提',
        inputValidator: (value: string) => (value && value.trim().length >= 10) || '驳回原因至少 10 个字',
      },
    )
    remark = result.value
  } catch {
    return
  }
  const ids = [...selected]
  acting.value = true
  try {
    const results = await Promise.allSettled(ids.map((id) => rejectProduct(id, remark.trim())))
    const ok = results.filter((item) => item.status === 'fulfilled').length
    if (ok === ids.length) ElMessage.success(`已驳回 ${ok} 件商品`)
    else ElMessage.warning(`驳回 ${ok} 件，失败 ${ids.length - ok} 件`)
    await refreshAll()
  } finally {
    acting.value = false
  }
}

onMounted(async () => {
  await load()
  try {
    await overview.load()
  } catch {
    /* 角标失败不阻塞 */
  }
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">商品审核</h1>
        <p class="page-desc">{{ total }} 件待审，驳回必须选择原因，结论会回写到商家商品列表；按提交时间正序，先到先审。</p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-outline btn-sm" type="button" :disabled="loading" @click="load">
          <AppIcon name="trending-up" :size="14" />刷新
        </button>
      </div>
    </div>

    <section class="card" aria-labelledby="audit-title">
      <div class="card-head">
        <h2 id="audit-title" class="card-title">待审商品 <span>按提交时间正序 · 先到先审</span></h2>
        <label class="search-field" style="width: 220px">
          <AppIcon name="search" :size="14" />
          <input v-model="keyword" type="search" placeholder="商品名称 / 店铺" aria-label="搜索待审商品" @keyup.enter="search" />
        </label>
      </div>

      <div class="summary-bar">
        <div class="summary-cell">
          <span>待审商品</span>
          <b class="num">{{ total }}<small>件</small></b>
        </div>
        <div class="summary-cell">
          <span>本页待审</span>
          <b class="num">{{ rows.length }}<small>件</small></b>
        </div>
        <div class="summary-cell">
          <span>本页超 6 小时未审</span>
          <b class="num" :class="{ danger: overdueCount > 0 }">{{ overdueCount }}<small>件</small></b>
        </div>
        <div class="summary-note">
          <AppIcon name="alert-triangle" :size="13" />
          驳回原因必选；未选原因时「驳回」按钮置灰并提示。
        </div>
      </div>

      <div class="card-body" style="padding: 12px">
        <div v-if="rows.length" class="audit-list">
          <article
            v-for="row in rows"
            :key="row.id"
            class="audit-card"
            :class="{ 'is-selected': selected.has(row.id) }"
          >
            <div class="audit-check">
              <input
                type="checkbox"
                :checked="selected.has(row.id)"
                :aria-label="`选择 ${row.name}`"
                @change="toggle(row)"
              />
            </div>
            <img class="audit-thumb" :src="row.mainImage" :alt="row.name" />
            <div class="audit-main">
              <div class="audit-title">
                {{ row.name }}
                <span class="tag warn">待审核</span>
              </div>
              <div class="audit-meta">
                <span>店铺 <b>{{ row.storeName }}</b></span>
                <span>类目 <b>{{ row.categoryName || row.categoryId }}</b></span>
                <span>提交 <b class="mono">{{ shortTime(row.updateTime) }}</b></span>
                <span class="mono muted">#{{ row.id }}</span>
              </div>
              <div v-if="row.subtitle" class="muted" style="font-size: 11px; margin-top: 4px">{{ row.subtitle }}</div>
            </div>
            <div class="audit-side">
              <div class="audit-price num"><span class="cur">¥</span>{{ priceText(row) }}</div>
              <div class="select-wrap">
                <select v-model="reasons[row.id]" class="select is-compact" :aria-label="`驳回原因（${row.name}）`">
                  <option :value="undefined">驳回原因…</option>
                  <option v-for="reason in REJECT_REASONS" :key="reason" :value="reason">{{ reason }}</option>
                </select>
              </div>
              <div class="audit-side-row">
                <button
                  class="btn btn-outline btn-sm"
                  :class="{ 'is-disabled': !reasons[row.id] }"
                  type="button"
                  :aria-disabled="!reasons[row.id]"
                  :data-tip="!reasons[row.id] ? '需先选择驳回原因' : undefined"
                  :disabled="acting"
                  @click="reasons[row.id] ? rejectOne(row) : ElMessage.warning('请先选择驳回原因')"
                >
                  驳回
                </button>
                <button class="btn btn-primary btn-sm" type="button" :disabled="acting" @click="approveOne(row)">
                  <AppIcon name="check" :size="13" />通过
                </button>
              </div>
            </div>
          </article>
        </div>
        <div v-else class="empty">
          <AppIcon name="inbox" :size="32" />
          <b>{{ loading ? '加载中…' : '没有待审商品' }}</b>
          <p>新的商品提交审核后会出现在这里。</p>
        </div>
      </div>

      <div class="bulkbar">
        <label style="display: inline-flex; align-items: center; gap: 6px">
          <input v-model="allChecked" type="checkbox" aria-label="全选待审商品" />
          全选本页
        </label>
        <span>已选 <b>{{ selectedCount }}</b> 项</span>
        <div class="bulkbar-end">
          <button
            class="btn btn-outline btn-sm"
            :class="{ 'is-disabled': !selectedCount }"
            type="button"
            :aria-disabled="!selectedCount"
            :data-tip="!selectedCount ? '请先勾选商品' : undefined"
            :disabled="acting"
            @click="selectedCount ? bulkReject() : ElMessage.warning('请先勾选商品')"
          >
            批量驳回
          </button>
          <button
            class="btn btn-primary btn-sm"
            :class="{ 'is-disabled': !selectedCount }"
            type="button"
            :aria-disabled="!selectedCount"
            :data-tip="!selectedCount ? '请先勾选商品' : undefined"
            :disabled="acting"
            @click="selectedCount ? bulkApprove() : ElMessage.warning('请先勾选商品')"
          >
            <AppIcon name="check" :size="13" />批量通过
          </button>
        </div>
      </div>

      <div class="card-foot">
        <span class="pager-total">共 {{ total }} 条 · 每页 {{ pageSize }} 条</span>
        <div class="pager">
          <button class="page-btn" type="button" :disabled="pageNum <= 1" aria-label="上一页" @click="goPage(pageNum - 1)">上一页</button>
          <button class="page-btn is-active" type="button" aria-current="page">{{ pageNum }} / {{ totalPages }}</button>
          <button class="page-btn" type="button" :disabled="pageNum >= totalPages" aria-label="下一页" @click="goPage(pageNum + 1)">下一页</button>
        </div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.audit-card.is-selected {
  border-color: var(--primary);
  background: #fffdfb;
}
</style>
