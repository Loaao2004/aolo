<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Plus, Refresh, Search } from '@element-plus/icons-vue'
import {
  AUDIT_LABEL, SALE_LABEL, deleteProduct, flattenLeaves, getCategoryTree, listProducts,
  putOffShelf, putOnSale, submitAudit,
} from '@/api/products'
import type { CategoryOption } from '@/api/products'
import type { ProductMerchant } from '@/api/product-types'

const router = useRouter()
const loading = ref(false)
const rows = ref<ProductMerchant[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const keyword = ref('')
const auditStatus = ref('')
const saleStatus = ref('')
const categories = ref<CategoryOption[]>([])

const auditTabs = [
  { value: '', label: '全部' },
  { value: 'DRAFT', label: '草稿' },
  { value: 'PENDING', label: '待审核' },
  { value: 'APPROVED', label: '已通过' },
  { value: 'REJECTED', label: '已驳回' },
]

const catName = computed(() => {
  const map = new Map(categories.value.map((c) => [c.id, c.label]))
  return (id: number) => map.get(id) || `分类 ${id}`
})

async function load() {
  loading.value = true
  try {
    const res = await listProducts({
      auditStatus: auditStatus.value || undefined,
      saleStatus: saleStatus.value || undefined,
      keyword: keyword.value.trim() || undefined,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    categories.value = flattenLeaves(await getCategoryTree())
  } catch { /* ignore */ }
  await load()
})

function pickAudit(value: string) {
  auditStatus.value = value
  pageNum.value = 1
  load()
}

function search() {
  pageNum.value = 1
  load()
}

function edit(row: ProductMerchant) {
  router.push(`/products/${row.id}/edit`)
}

async function confirmAction(title: string, message: string) {
  try {
    await ElMessageBox.confirm(message, title, { type: 'warning', confirmButtonText: '确认', cancelButtonText: '取消' })
    return true
  } catch {
    return false
  }
}

async function onAudit(row: ProductMerchant) {
  const verb = row.auditStatus === 'DRAFT' ? '提交审核' : '重新提交'
  if (!(await confirmAction(verb, `确认${verb}「${row.name}」给平台审核？`))) return
  await submitAudit(row.id)
  ElMessage.success('已提交审核')
  load()
}

async function onSale(row: ProductMerchant) {
  if (!(await confirmAction('上架商品', `确认上架「${row.name}」？上架后买家端可见。`))) return
  await putOnSale(row.id)
  ElMessage.success('已上架')
  load()
}

async function offSale(row: ProductMerchant) {
  if (!(await confirmAction('下架商品', `确认下架「${row.name}」？下架后买家端不可见。`))) return
  await putOffShelf(row.id)
  ElMessage.success('已下架')
  load()
}

async function remove(row: ProductMerchant) {
  if (!(await confirmAction('删除商品', `删除后不可恢复，确认删除「${row.name}」？`))) return
  await deleteProduct(row.id)
  ElMessage.success('已删除')
  load()
}
</script>

<template>
  <div class="page">
    <div class="page-head" style="display: flex; align-items: flex-end; justify-content: space-between">
      <div>
        <h1>商品管理</h1>
        <p>发布商品、维护 SKU、提交平台审核并上下架。</p>
      </div>
      <el-button type="primary" :icon="Plus" @click="router.push('/products/new')">发布商品</el-button>
    </div>

    <div class="filters">
      <div class="chips">
        <button
          v-for="tab in auditTabs"
          :key="tab.value"
          class="f-chip"
          :class="{ on: auditStatus === tab.value }"
          @click="pickAudit(tab.value)"
        >{{ tab.label }}</button>
      </div>
      <div class="filter-right">
        <el-select v-model="saleStatus" placeholder="销售状态" clearable style="width: 130px" @change="search">
          <el-option label="全部销售状态" value="" />
          <el-option label="在售" value="ON_SALE" />
          <el-option label="已下架" value="OFF_SHELF" />
        </el-select>
        <el-input v-model="keyword" placeholder="搜索商品名称" clearable style="width: 200px" :prefix-icon="Search" @keyup.enter="search" @clear="search" />
        <el-button :icon="Refresh" @click="search">刷新</el-button>
      </div>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" style="width: 100%" @row-dblclick="edit">
        <el-table-column label="商品" min-width="220">
          <template #default="{ row }">
            <div class="prod-cell">
              <el-image :src="row.mainImage || ''" fit="cover" class="prod-img">
                <template #error><div class="img-fallback">无图</div></template>
              </el-image>
              <div style="min-width: 0">
                <div class="prod-name">{{ row.name }}</div>
                <div class="prod-sub">{{ row.subtitle || '—' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="分类" min-width="150">
          <template #default="{ row }"><span class="dim">{{ catName(row.categoryId) }}</span></template>
        </el-table-column>
        <el-table-column label="价格" width="130">
          <template #default="{ row }">
            <span class="price">¥{{ row.minPrice }}<template v-if="row.maxPrice !== row.minPrice"> – ¥{{ row.maxPrice }}</template></span>
          </template>
        </el-table-column>
        <el-table-column label="审核" width="90">
          <template #default="{ row }">
            <span class="status-pill" :class="row.auditStatus === 'APPROVED' ? 'ok' : row.auditStatus === 'REJECTED' ? 'bad' : row.auditStatus === 'DRAFT' ? 'gray' : 'warn'">
              {{ AUDIT_LABEL[row.auditStatus] || row.auditStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="销售" width="85">
          <template #default="{ row }">
            <span class="status-pill" :class="row.saleStatus === 'ON_SALE' ? 'ok' : 'gray'">
              {{ SALE_LABEL[row.saleStatus] || row.saleStatus }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="更新" width="165">
          <template #default="{ row }"><span class="dim mono">{{ row.updateTime?.replace('T', ' ').slice(0, 16) }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <div class="ops">
              <a @click="edit(row)">编辑</a>
              <a v-if="row.auditStatus === 'DRAFT'" class="primary" @click="onAudit(row)">提交审核</a>
              <a v-else-if="row.auditStatus === 'REJECTED'" class="primary" @click="onAudit(row)">重新提交</a>
              <a v-if="row.auditStatus === 'APPROVED' && row.saleStatus !== 'ON_SALE'" @click="onSale(row)">上架</a>
              <a v-if="row.saleStatus === 'ON_SALE'" @click="offSale(row)">下架</a>
              <a class="danger" @click="remove(row)">删除</a>
            </div>
          </template>
        </el-table-column>
        <template #empty>
          <div class="empty-state" style="padding: 40px 0">
            <h3>还没有商品</h3>
            <p>点击右上角「发布商品」创建第一个 SPU</p>
          </div>
        </template>
      </el-table>
      <div class="pager">
        <span class="dim">共 {{ total }} 件商品</span>
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :page-sizes="[10, 20, 50]"
          :total="total"
          layout="sizes, prev, pager, next"
          background
          @current-change="load"
          @size-change="() => { pageNum = 1; load() }"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.filters { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 14px; flex-wrap: wrap; }
.chips { display: flex; gap: 8px; }
.f-chip { border: 1px solid var(--border); background: #fff; color: var(--muted); border-radius: 999px; padding: 6px 14px; font-size: 12.5px; cursor: pointer; }
.f-chip.on { background: var(--fg); color: #fff; border-color: var(--fg); }
.filter-right { display: flex; gap: 8px; align-items: center; }
.prod-cell { display: flex; gap: 10px; align-items: center; }
.prod-img { width: 44px; height: 44px; border-radius: 8px; background: #f2f0eb; flex: none; }
.img-fallback { width: 100%; height: 100%; display: grid; place-items: center; color: var(--meta); font-size: 11px; }
.prod-name { font-weight: 600; font-size: 13px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.prod-sub { color: var(--meta); font-size: 11.5px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.price { color: var(--accent-deep); font-weight: 600; font-size: 13px; }
.dim { color: var(--muted); font-size: 12px; }
.ops { display: flex; gap: 10px; font-size: 12.5px; }
.ops a { color: var(--accent); cursor: pointer; }
.ops a.danger { color: var(--red); }
.pager { display: flex; justify-content: space-between; align-items: center; padding: 12px 16px; border-top: 1px solid var(--border); }
</style>
