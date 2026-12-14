<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  AUDIT_LABEL,
  flattenLeaves,
  getCategoryTree,
  getProduct,
  listProducts,
  putOffShelf,
  putOnSale,
} from '@/api/products'
import type { ProductMerchant } from '@/api/product-types'
import MIcon from '@/components/MIcon.vue'
import { downloadXlsx } from '@/utils/download'

const router = useRouter()

interface Row extends ProductMerchant {
  skuCount: number
  stock: number
  auditRemark?: string | null
}

const rows = ref<Row[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10
const keyword = ref('')
const saleStatus = ref('')
const exporting = ref(false)
const auditStatus = ref('')
const loading = ref(false)
const categoryLabel = ref<Record<number, string>>({})
const selected = ref<Set<number>>(new Set())
const acting = ref(false)

const auditTone: Record<string, string> = { APPROVED: 'ok', PENDING: 'warn', REJECTED: 'danger', DRAFT: 'gray' }
const saleTone: Record<string, string> = { ON_SALE: 'success', OFF_SHELF: 'gray' }
const saleLabel: Record<string, string> = { ON_SALE: '在售', OFF_SHELF: '已下架' }

const pageCount = computed(() => Math.max(1, Math.ceil(total.value / pageSize)))
const pageNumbers = computed(() => {
  const out: number[] = []
  const start = Math.max(1, Math.min(pageNum.value - 2, pageCount.value - 4))
  for (let i = start; i <= Math.min(pageCount.value, start + 4); i++) out.push(i)
  return out
})
const allChecked = computed(() => rows.value.length > 0 && rows.value.every((r) => selected.value.has(r.id)))

async function loadCategories() {
  try {
    const tree = await getCategoryTree()
    const map: Record<number, string> = {}
    flattenLeaves(tree).forEach((c) => { map[c.id] = c.label })
    categoryLabel.value = map
  } catch { categoryLabel.value = {} }
}

async function enrich(list: ProductMerchant[]): Promise<Row[]> {
  const results = await Promise.allSettled(list.map((p) => getProduct(p.id)))
  return list.map((p, i) => {
    const detail = results[i].status === 'fulfilled' ? results[i].value : null
    return {
      ...p,
      skuCount: detail?.skus?.length || 0,
      stock: detail?.skus?.reduce((sum, s) => sum + (s.stock || 0), 0) || 0,
      auditRemark: detail?.auditRemark,
    }
  })
}

async function load() {
  loading.value = true
  try {
    const res = await listProducts({
      keyword: keyword.value.trim() || undefined,
      saleStatus: saleStatus.value || undefined,
      auditStatus: auditStatus.value || undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = await enrich(res.list || [])
    total.value = res.total || 0
    const ids = new Set(rows.value.map((r) => r.id))
    selected.value = new Set([...selected.value].filter((id) => ids.has(id)))
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await Promise.all([loadCategories(), load()])
})

function search() {
  pageNum.value = 1
  load()
}

async function exportProducts() {
  exporting.value = true
  try {
    await downloadXlsx(
      '/merchant/products/export',
      { saleStatus: saleStatus.value, auditStatus: auditStatus.value, keyword: keyword.value.trim() },
      `商家商品-${new Date().toISOString().slice(0, 10)}.xlsx`,
    )
  } finally {
    exporting.value = false
  }
}

function reset() {
  keyword.value = ''
  saleStatus.value = ''
  auditStatus.value = ''
  pageNum.value = 1
  selected.value = new Set()
  load()
}

function goPage(n: number) {
  if (n < 1 || n > pageCount.value) return
  pageNum.value = n
  load()
}

function toggleAll(e: Event) {
  const on = (e.target as HTMLInputElement).checked
  selected.value = on ? new Set(rows.value.map((r) => r.id)) : new Set()
}

function toggleRow(id: number) {
  const next = new Set(selected.value)
  next.has(id) ? next.delete(id) : next.add(id)
  selected.value = next
}

const selectedRows = computed(() => rows.value.filter((r) => selected.value.has(r.id)))

async function batch(action: 'on' | 'off') {
  const list = selectedRows.value
  if (!list.length) return
  if (action === 'off') {
    await ElMessageBox.confirm(`确定下架选中的 ${list.length} 件商品？下架后立即从前台隐藏，已下单订单不受影响。`, '批量下架', {
      confirmButtonText: '确认下架', cancelButtonText: '取消', type: 'warning',
    }).catch(() => Promise.reject())
  }
  acting.value = true
  let ok = 0
  try {
    for (const p of list) {
      try {
        await (action === 'on' ? putOnSale(p.id) : putOffShelf(p.id))
        ok++
      } catch { /* 单条失败由拦截器提示 */ }
    }
    if (ok) ElMessage.success(`${action === 'on' ? '上架' : '下架'}成功 ${ok} 件`)
    selected.value = new Set()
    await load()
  } finally {
    acting.value = false
  }
}

async function toggleSale(row: Row) {
  if (row.saleStatus === 'ON_SALE') {
    await ElMessageBox.confirm(`确定下架「${row.name}」？下架后立即从前台隐藏。`, '下架商品', {
      confirmButtonText: '确认下架', cancelButtonText: '取消', type: 'warning',
    }).catch(() => Promise.reject())
    await putOffShelf(row.id)
    ElMessage.success('已下架')
  } else {
    await putOnSale(row.id)
    ElMessage.success('已上架')
  }
  await load()
}

function edit(row: Row) {
  router.push(`/products/${row.id}/edit`)
}

function auditNote(row: Row) {
  if (row.auditStatus === 'PENDING') return '等待平台审核'
  if (row.auditStatus === 'REJECTED') return row.auditRemark || '审核未通过'
  return ''
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">商品管理</h1>
      <p class="page-desc">共 {{ total }} 件商品。审核通过后才能上架销售，库存低于 20 件会标出预警。</p>
    </div>
    <div class="page-head-actions">
      <button class="btn btn-outline btn-sm" type="button" :disabled="exporting" @click="exportProducts">
        <MIcon name="download" />{{ exporting ? '导出中…' : '导出商品' }}
      </button>
      <button class="btn btn-outline btn-sm is-disabled" type="button" aria-disabled="true" data-tip="批量导入需先下载模板，暂未开放" data-tip-pos="bottom">
        <MIcon name="upload" />批量导入
      </button>
      <button class="btn btn-primary btn-sm" type="button" @click="router.push('/products/new')">
        <MIcon name="plus" />发布商品
      </button>
    </div>
  </div>

  <section class="card">
    <div class="filterbar">
      <div class="select-wrap">
        <select v-model="saleStatus" class="select" aria-label="销售状态" @change="search">
          <option value="">全部状态</option>
          <option value="ON_SALE">在售</option>
          <option value="OFF_SHELF">已下架</option>
        </select>
      </div>
      <div class="select-wrap">
        <select v-model="auditStatus" class="select" aria-label="审核状态" @change="search">
          <option value="">全部审核状态</option>
          <option value="DRAFT">草稿</option>
          <option value="PENDING">待审核</option>
          <option value="APPROVED">已通过</option>
          <option value="REJECTED">已驳回</option>
        </select>
      </div>
      <label class="search-field">
        <MIcon name="search" />
        <input v-model="keyword" type="search" placeholder="商品名称 / 商品 ID" aria-label="搜索商品" @keyup.enter="search" />
      </label>
      <button class="btn btn-primary btn-sm" type="button" @click="search"><MIcon name="search" />搜索</button>
      <button class="btn btn-ghost btn-sm" type="button" @click="reset">重置</button>
      <div class="toolbar-end">
        <span class="sub">按更新时间排序</span>
      </div>
    </div>

    <div class="table-wrap">
      <table class="data" aria-label="商品列表">
        <thead>
          <tr>
            <th class="cell-check"><input type="checkbox" aria-label="全选" :checked="allChecked" @change="toggleAll" /></th>
            <th>商品</th>
            <th class="col-hide-sm">分类</th>
            <th class="num">价格</th>
            <th class="num">SKU / 库存</th>
            <th>销售状态</th>
            <th>审核状态</th>
            <th class="col-hide-sm">更新时间</th>
            <th>操作</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in rows" :key="row.id">
            <td class="cell-check">
              <input type="checkbox" :aria-label="`选择 ${row.name}`" :checked="selected.has(row.id)" @change="toggleRow(row.id)" />
            </td>
            <td>
              <div class="cell-prod">
                <img class="thumb" :src="row.mainImage || ''" :alt="row.name" />
                <div>
                  <div class="prod-name">{{ row.name }}</div>
                  <div class="prod-spec">ID {{ row.id }}</div>
                </div>
              </div>
            </td>
            <td class="col-hide-sm"><span class="sub">{{ categoryLabel[row.categoryId] || `分类 #${row.categoryId}` }}</span></td>
            <td class="num amount">
              <span class="cur">¥</span>{{ (row.minPrice ?? 0).toFixed(0) }}<span v-if="row.maxPrice > row.minPrice" class="muted"> 起</span>
            </td>
            <td class="num">
              <div class="stock-cell">
                <b>{{ row.skuCount }} 个 SKU</b>
                <span class="stock-low" v-if="row.stock === 0">已售罄</span>
                <span class="stock-low" v-else-if="row.stock < 20">库存 {{ row.stock }} · 低于预警</span>
                <span v-else>库存 {{ row.stock }}</span>
              </div>
            </td>
            <td><span class="pill" :class="saleTone[row.saleStatus] || 'gray'">{{ saleLabel[row.saleStatus] || row.saleStatus }}</span></td>
            <td>
              <span class="tag" :class="auditTone[row.auditStatus] || 'gray'">{{ AUDIT_LABEL[row.auditStatus] || row.auditStatus }}</span>
              <div v-if="auditNote(row)" class="sub" style="margin-top: 2px; font-size: 11px">{{ auditNote(row) }}</div>
            </td>
            <td class="col-hide-sm time-cell">{{ (row.updateTime || row.createTime || '').replace('T', ' ').slice(5, 16) }}</td>
            <td>
              <div class="row-actions">
                <a class="link-btn sep" href="#" @click.prevent="edit(row)">编辑</a>
                <button class="link-btn" type="button" @click="toggleSale(row)">{{ row.saleStatus === 'ON_SALE' ? '下架' : '上架' }}</button>
              </div>
            </td>
          </tr>
          <tr v-if="!rows.length">
            <td colspan="9">
              <div class="empty">
                <MIcon name="package" />
                <b>没有符合条件的商品</b>
                <p>试试重置筛选条件，或发布第一件商品</p>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>

    <div class="bulkbar">
      <span>已选 <b>{{ selected.size }}</b> 件</span>
      <span class="muted">批量下架后商品立即从前台隐藏，已下单订单不受影响</span>
      <div class="bulkbar-end">
        <button class="btn btn-outline btn-sm" type="button" :class="{ 'is-disabled': !selected.size || acting }" :aria-disabled="!selected.size" @click="batch('off')">
          <MIcon name="ban" />批量下架
        </button>
        <button class="btn btn-primary btn-sm" type="button" :class="{ 'is-disabled': !selected.size || acting }" :aria-disabled="!selected.size" @click="batch('on')">
          <MIcon name="check" />批量上架
        </button>
      </div>
    </div>

    <div class="card-foot">
      <span>共 {{ total }} 件商品 · 当前第 {{ pageNum }} / {{ pageCount }} 页</span>
      <nav class="pager" aria-label="分页">
        <button class="page-btn" type="button" :disabled="pageNum <= 1" aria-label="上一页" @click="goPage(pageNum - 1)">‹</button>
        <button
          v-for="n in pageNumbers"
          :key="n"
          class="page-btn"
          :class="{ 'is-active': n === pageNum }"
          type="button"
          :aria-current="n === pageNum ? 'page' : undefined"
          @click="goPage(n)"
        >{{ n }}</button>
        <button class="page-btn" type="button" :disabled="pageNum >= pageCount" aria-label="下一页" @click="goPage(pageNum + 1)">›</button>
      </nav>
    </div>
  </section>
</template>
