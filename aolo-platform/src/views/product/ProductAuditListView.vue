<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { approveProduct, getProductAudit, listProductAudits, rejectProduct } from '@/api/product'
import { getCategoryTree } from '@/api/category'
import { forceOffShelf } from '@/api/governance'
import type { Category, ProductDetail, ProductMerchant } from '@/api/types'
import {
  AUDIT_STATUS,
  SALE_STATUS,
  formatDateTime,
  formatMoney,
  formatPriceRange,
  sanitizeHtml,
  statusTone,
} from '@/utils/format'

type Filter = 'ALL' | 'PENDING' | 'APPROVED' | 'REJECTED'

const filter = ref<Filter>('ALL')
const keyword = ref('')
const loading = ref(false)
const rows = ref<ProductMerchant[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const stats = reactive({ pending: 0, approved: 0, rejected: 0 })
const categoryNames = ref<Record<number, string>>({})

const drawer = reactive({
  open: false,
  loading: false,
  data: null as ProductDetail | null,
  actionLoading: false,
  offshelfLoading: false,
  rejectOpen: false,
  remark: '',
})

const tabs: Array<{ key: Filter; label: string; count: () => number }> = [
  { key: 'ALL', label: '全部', count: () => stats.pending + stats.approved + stats.rejected },
  { key: 'PENDING', label: '待审核', count: () => stats.pending },
  { key: 'APPROVED', label: '已通过', count: () => stats.approved },
  { key: 'REJECTED', label: '已驳回', count: () => stats.rejected },
]

const categoryName = computed(() => (id: number) => categoryNames.value[id] ?? `类目 ${id}`)

function flatten(list: Category[], acc: Record<number, string> = {}) {
  list.forEach((c) => {
    acc[c.id] = c.name
    if (c.children?.length) flatten(c.children, acc)
  })
  return acc
}

async function load() {
  loading.value = true
  try {
    const result = await listProductAudits({
      auditStatus: filter.value === 'ALL' ? undefined : filter.value,
      keyword: keyword.value.trim() || undefined,
      pageNum: page.pageNum,
      pageSize: page.pageSize,
    })
    rows.value = result.list
    page.total = result.total
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  const [pending, approved, rejected] = await Promise.all([
    listProductAudits({ auditStatus: 'PENDING', pageNum: 1, pageSize: 1 }),
    listProductAudits({ auditStatus: 'APPROVED', pageNum: 1, pageSize: 1 }),
    listProductAudits({ auditStatus: 'REJECTED', pageNum: 1, pageSize: 1 }),
  ])
  stats.pending = pending.total
  stats.approved = approved.total
  stats.rejected = rejected.total
}

function pickFilter(key: Filter) {
  filter.value = key
  page.pageNum = 1
  load()
}

async function openDetail(row: ProductMerchant) {
  drawer.open = true
  drawer.loading = true
  drawer.rejectOpen = false
  drawer.remark = ''
  try {
    drawer.data = await getProductAudit(row.id)
  } finally {
    drawer.loading = false
  }
}

function closeDrawer() {
  drawer.open = false
  drawer.data = null
}

async function approve() {
  if (!drawer.data) return
  try {
    await ElMessageBox.confirm(`确认通过「${drawer.data.name}」的审核？通过后商品审核状态变为已通过，需商家手动上架。`, '通过商品审核', {
      confirmButtonText: '通过',
      cancelButtonText: '取消',
      type: 'success',
    })
  } catch {
    return
  }
  drawer.actionLoading = true
  try {
    await approveProduct(drawer.data.id, drawer.remark.trim())
    ElMessage.success('已通过商品审核')
    closeDrawer()
    await Promise.all([load(), loadStats()])
  } finally {
    drawer.actionLoading = false
  }
}

async function forceOffShelfProduct() {
  if (!drawer.data) return
  let reason = ''
  try {
    const { value } = await ElMessageBox.prompt(
      `将强制下架「${drawer.data.name}」：买家端立即不可见，商家可在商品管理中重新上架。`,
      '违规强制下架',
      {
        confirmButtonText: '确认下架',
        cancelButtonText: '取消',
        inputType: 'textarea',
        inputPlaceholder: '填写下架原因（会记入审核历史）',
        inputValidator: (value: string) => (value?.trim() ? true : '请填写下架原因'),
      },
    )
    reason = String(value ?? '').trim()
  } catch {
    return
  }
  drawer.offshelfLoading = true
  try {
    await forceOffShelf(drawer.data.id, reason)
    ElMessage.success('已强制下架')
    drawer.data = await getProductAudit(drawer.data.id)
    await load()
  } finally {
    drawer.offshelfLoading = false
  }
}

async function reject() {
  if (!drawer.data) return
  if (!drawer.rejectOpen) {
    drawer.rejectOpen = true
    return
  }
  const remark = drawer.remark.trim()
  if (!remark) {
    ElMessage.warning('请填写驳回原因，商家会看到这段说明')
    return
  }
  drawer.actionLoading = true
  try {
    await rejectProduct(drawer.data.id, remark)
    ElMessage.success('已驳回商品')
    closeDrawer()
    await Promise.all([load(), loadStats()])
  } finally {
    drawer.actionLoading = false
  }
}

onMounted(async () => {
  await Promise.all([
    load(),
    loadStats(),
    getCategoryTree().then((tree) => {
      categoryNames.value = flatten(tree)
    }),
  ])
})
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Product Review</span>
        <h1 class="page-title">商品审核</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索商品或店铺"
          clearable
          style="width: 250px"
          @keyup.enter="page.pageNum = 1; load()"
          @clear="page.pageNum = 1; load()"
        />
        <el-button @click="load">刷新</el-button>
      </div>
    </header>

    <div class="stats">
      <div class="stat is-no">
        <div class="stat-label">待审核</div>
        <div class="stat-value">{{ stats.pending }}</div>
        <div class="stat-foot">商家提交或修改后进入队列</div>
      </div>
      <div class="stat is-ok">
        <div class="stat-label">已通过</div>
        <div class="stat-value">{{ stats.approved }}</div>
        <div class="stat-foot">审核通过后可上架销售</div>
      </div>
      <div class="stat">
        <div class="stat-label">已驳回</div>
        <div class="stat-value">{{ stats.rejected }}</div>
        <div class="stat-foot">驳回后商家需修改再提交</div>
      </div>
    </div>

    <div class="toolbar-row">
      <div class="chip-row">
        <button
          v-for="tab in tabs"
          :key="tab.key"
          class="f-chip"
          :class="{ 'is-active': filter === tab.key }"
          @click="pickFilter(tab.key)"
        >
          {{ tab.label }} <span class="n">{{ tab.count() }}</span>
        </button>
      </div>
      <span class="toolbar-hint">价格与库存免审，标题、分类、主图、详情变更会重新审核</span>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" row-key="id" @row-click="openDetail">
        <el-table-column label="商品" min-width="280">
          <template #default="{ row }">
            <div class="product-cell">
              <div class="thumb">
                <el-image v-if="row.mainImage" :src="row.mainImage" fit="cover">
                  <template #error><span class="thumb-fallback">无图</span></template>
                </el-image>
                <span v-else class="thumb-fallback">无图</span>
              </div>
              <div class="product-text">
                <div class="product-name">{{ row.name }}</div>
                <div class="product-sub">{{ row.subtitle || '—' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="店铺" min-width="150">
          <template #default="{ row }">
            <span class="muted">{{ row.storeName || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="价格" min-width="185">
          <template #default="{ row }">
            <span class="mono price">{{ formatPriceRange(row.minPrice, row.maxPrice) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类目" min-width="105">
          <template #default="{ row }">
            <span class="muted">{{ categoryName(row.categoryId) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="审核" width="110" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="statusTone(row.auditStatus, 'audit')">
              <span class="dot" />{{ AUDIT_STATUS[row.auditStatus] ?? row.auditStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="销售" width="100" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="statusTone(row.saleStatus, 'sale')">
              <span class="dot" />{{ SALE_STATUS[row.saleStatus] ?? row.saleStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新" min-width="155">
          <template #default="{ row }">
            <span class="mono muted nowrap">{{ formatDateTime(row.updateTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openDetail(row)">查看</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有匹配的商品" :image-size="80" />
        </template>
      </el-table>

      <el-pagination
        v-if="page.total > 0"
        v-model:current-page="page.pageNum"
        v-model:page-size="page.pageSize"
        :total="page.total"
        :page-sizes="[10, 20, 50]"
        layout="total, sizes, prev, pager, next"
        @current-change="load"
        @size-change="page.pageNum = 1; load()"
      />
    </div>

    <el-drawer v-model="drawer.open" size="560px" :with-header="false" @closed="drawer.data = null">
      <div v-loading="drawer.loading" class="drawer-body">
        <template v-if="drawer.data">
          <div class="drawer-head">
            <div>
              <h2 class="drawer-title">{{ drawer.data.name }}</h2>
              <div class="drawer-sub">
                {{ drawer.data.store?.storeName || drawer.data.storeName || '—' }} ·
                {{ categoryName(drawer.data.categoryId) }}
              </div>
            </div>
            <div class="head-pills">
              <span class="status-pill" :class="statusTone(drawer.data.auditStatus, 'audit')">
                <span class="dot" />{{ AUDIT_STATUS[drawer.data.auditStatus] ?? drawer.data.auditStatus }}
              </span>
              <span class="status-pill" :class="statusTone(drawer.data.saleStatus, 'sale')">
                <span class="dot" />{{ SALE_STATUS[drawer.data.saleStatus] ?? drawer.data.saleStatus }}
              </span>
            </div>
          </div>

          <div class="gallery">
            <el-image
              v-for="(img, i) in (drawer.data.images?.length ? drawer.data.images : [{ url: drawer.data.mainImage }])"
              :key="i"
              :src="img.url"
              fit="cover"
              class="gallery-item"
              :preview-src-list="[img.url]"
            >
              <template #error><span class="thumb-fallback">无图</span></template>
            </el-image>
          </div>

          <p class="section-label" style="margin-top: 24px">价格与库存</p>
          <div class="form-grid">
            <div>
              <div class="field-k">价格区间</div>
              <div class="field-v mono">{{ formatPriceRange(drawer.data.minPrice, drawer.data.maxPrice) }}</div>
            </div>
            <div>
              <div class="field-k">SKU 数</div>
              <div class="field-v mono">{{ drawer.data.skus?.length ?? 0 }}</div>
            </div>
            <div>
              <div class="field-k">提交时间</div>
              <div class="field-v mono">{{ formatDateTime(drawer.data.createTime) }}</div>
            </div>
            <div>
              <div class="field-k">最近更新</div>
              <div class="field-v mono">{{ formatDateTime(drawer.data.updateTime) }}</div>
            </div>
          </div>

          <p class="section-label" style="margin-top: 24px">SKU</p>
          <el-table :data="drawer.data.skus || []" size="small" class="sku-table">
            <el-table-column prop="skuCode" label="编码" min-width="120">
              <template #default="{ row }"><span class="mono">{{ row.skuCode }}</span></template>
            </el-table-column>
            <el-table-column prop="specText" label="规格" min-width="140" />
            <el-table-column label="价格" width="110">
              <template #default="{ row }"><span class="mono">{{ formatMoney(row.price) }}</span></template>
            </el-table-column>
            <el-table-column label="库存" width="90" align="center">
              <template #default="{ row }"><span class="mono">{{ row.stock }}</span></template>
            </el-table-column>
            <template #empty>
              <span class="muted" style="font-size: 12px">没有 SKU 记录</span>
            </template>
          </el-table>

          <template v-if="drawer.data.detailHtml">
            <p class="section-label" style="margin-top: 24px">商品详情</p>
            <div class="detail-html" v-html="sanitizeHtml(drawer.data.detailHtml)" />
          </template>

          <template v-if="drawer.data.auditRemark || drawer.data.auditTime">
            <p class="section-label" style="margin-top: 24px">审核记录</p>
            <div class="audit-note">
              <div class="field-k">{{ formatDateTime(drawer.data.auditTime) }}</div>
              <div class="field-v">{{ drawer.data.auditRemark || '—' }}</div>
            </div>
          </template>

          <div v-if="drawer.rejectOpen" class="reject-box">
            <label>驳回原因</label>
            <el-input
              v-model="drawer.remark"
              type="textarea"
              :rows="3"
              maxlength="500"
              show-word-limit
              placeholder="说明需要修改的内容，商家会看到这段说明"
            />
          </div>

          <div v-if="drawer.data.auditStatus === 'PENDING'" class="drawer-actions">
            <el-button :loading="drawer.actionLoading" @click="reject">
              {{ drawer.rejectOpen ? '确认驳回' : '驳回' }}
            </el-button>
            <el-button type="primary" :loading="drawer.actionLoading" @click="approve">通过审核</el-button>
          </div>
          <div v-else class="drawer-done">
            该商品{{ AUDIT_STATUS[drawer.data.auditStatus] ?? drawer.data.auditStatus }}，无需再次处理。
          </div>
          <div class="drawer-actions" style="margin-top: 12px">
            <el-button type="danger" plain :loading="drawer.offshelfLoading" @click="forceOffShelfProduct">违规下架</el-button>
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.product-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.thumb {
  width: 44px;
  height: 44px;
  flex: 0 0 44px;
  border-radius: 8px;
  overflow: hidden;
  border: 1px solid var(--border);
  background: var(--head);
}

.thumb :deep(.el-image),
.thumb :deep(img) {
  width: 100%;
  height: 100%;
  display: block;
}

.thumb-fallback {
  display: grid;
  place-items: center;
  width: 100%;
  height: 100%;
  color: var(--meta);
  font-size: 10px;
}

.product-name {
  font-weight: 600;
  color: var(--fg);
}

.product-sub {
  font-size: 12px;
  color: var(--meta);
  max-width: 240px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.price {
  white-space: nowrap;
  color: var(--fg);
  font-weight: 600;
}

.nowrap {
  white-space: nowrap;
}

.drawer-body {
  min-height: 240px;
}

.drawer-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 18px;
  border-bottom: 1px solid var(--border);
}

.drawer-title {
  font-size: 22px;
  color: var(--fg);
  max-width: 360px;
}

.drawer-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--meta);
}

.head-pills {
  display: flex;
  flex-direction: column;
  gap: 6px;
  align-items: flex-end;
}

.gallery {
  display: flex;
  gap: 8px;
  margin-top: 18px;
  flex-wrap: wrap;
}

.gallery-item {
  width: 96px;
  height: 72px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--head);
  overflow: hidden;
}

.sku-table {
  --el-table-bg-color: var(--surface-2);
  --el-table-tr-bg-color: var(--surface-2);
  --el-table-header-bg-color: var(--head);
  --el-table-border-color: var(--border);
  --el-table-text-color: var(--fg);
  --el-table-header-text-color: var(--meta);
  font-size: 12px;
}

.sku-table :deep(th.el-table__cell) {
  font-size: 11px;
  letter-spacing: 0.08em;
  text-transform: uppercase;
}

.detail-html {
  padding: 14px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  color: var(--fg);
  font-size: 13px;
  max-height: 220px;
  overflow: auto;
}

.detail-html :deep(img) {
  max-width: 100%;
}

.audit-note {
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
}

.reject-box {
  margin-top: 20px;
  padding: 16px;
  border: 1px solid rgba(207, 32, 48, 0.4);
  border-radius: var(--radius-sm);
  background: rgba(207, 32, 48, 0.06);
}

.reject-box label {
  display: block;
  margin-bottom: 6px;
  font-size: 11px;
  letter-spacing: 0.1em;
  text-transform: uppercase;
  color: #ff7b83;
  font-weight: 600;
}

.drawer-actions {
  display: flex;
  gap: 12px;
  margin-top: 24px;
  padding-top: 20px;
  border-top: 1px solid var(--border);
}

.drawer-actions :deep(.el-button) {
  flex: 1;
  height: 40px;
  margin-left: 0;
}

.drawer-done {
  margin-top: 24px;
  padding: 14px;
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-sm);
  color: var(--muted);
  font-size: 13px;
}
</style>
