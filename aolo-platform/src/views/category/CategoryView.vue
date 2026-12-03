<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createCategory,
  deleteCategory,
  getCategoryTree,
  updateCategory,
  updateCategoryStatus,
} from '@/api/category'
import type { Category, MerchantAccount, ProductMerchant } from '@/api/types'
import { listProductAudits } from '@/api/product'
import { listMerchantAccounts } from '@/api/accounts'
import { CATEGORY_STATUS, statusTone } from '@/utils/format'

type StatusFilter = 'ALL' | 'NORMAL' | 'DISABLED'

const loading = ref(false)
const tree = ref<Category[]>([])
const keyword = ref('')
const statusFilter = ref<StatusFilter>('ALL')
const expanded = ref<Set<number>>(new Set())
const samples = ref<Map<number, ProductMerchant>>(new Map())
const merchantByStore = ref<Map<number, string>>(new Map())

const modal = reactive({
  open: false,
  mode: 'create' as 'create' | 'edit',
  saving: false,
  form: { id: 0, parentId: 0, parentName: '一级分类', name: '', sort: 100 },
})

interface Row {
  node: Category
  depth: number
}

function flattenAll(list: Category[], acc: Row[] = [], depth = 1) {
  list.forEach((node) => {
    acc.push({ node, depth })
    if (node.children?.length) flattenAll(node.children, acc, depth + 1)
  })
  return acc
}

const allRows = computed(() => (tree.value.length ? flattenAll(tree.value) : []))
const counts = computed(() => {
  const c = { all: 0, normal: 0, disabled: 0 }
  allRows.value.forEach(({ node }) => {
    c.all += 1
    if (node.status === 'NORMAL') c.normal += 1
    else c.disabled += 1
  })
  return c
})

function subtreeMatch(list: Category[], q: string): boolean {
  return list.some((n) => n.name.toLowerCase().includes(q) || subtreeMatch(n.children ?? [], q))
}

function buildRows(list: Category[], depth = 1, forceShow = false, out: Row[] = []): Row[] {
  const q = keyword.value.trim().toLowerCase()
  list
    .slice()
    .sort((a, b) => a.sort - b.sort)
    .forEach((node) => {
      const selfHit = !q || node.name.toLowerCase().includes(q)
      const childHit = q ? subtreeMatch(node.children ?? [], q) : false
      const statusOk = statusFilter.value === 'ALL' || node.status === statusFilter.value
      const show = forceShow || selfHit || childHit
      if (show && statusOk) out.push({ node, depth })
      if (expanded.value.has(node.id)) {
        buildRows(node.children ?? [], depth + 1, forceShow || selfHit, out)
      }
    })
  return out
}

const rows = computed(() => buildRows(tree.value))

function expandAll() {
  const all: number[] = []
  flattenAll(tree.value).forEach(({ node }) => {
    if (node.children?.length) all.push(node.id)
  })
  expanded.value = new Set(all)
}

function collapseAll() {
  expanded.value = new Set()
}

function toggleExpand(node: Category) {
  if (!node.children?.length) return
  const next = new Set(expanded.value)
  next.has(node.id) ? next.delete(node.id) : next.add(node.id)
  expanded.value = next
}

function setStatusFilter(key: StatusFilter) {
  statusFilter.value = key
}

function sampleOf(id: number) {
  return samples.value.get(id)
}

function merchantOf(storeId: number) {
  return merchantByStore.value.get(storeId) ?? ''
}

/** 每个末级分类取一件商品做样例；商家名用 storeId 从商家账号列表映射 */
async function loadSamples() {
  try {
    const [products, accounts] = await Promise.all([
      listProductAudits({ pageNum: 1, pageSize: 100 }),
      listMerchantAccounts({ pageNum: 1, pageSize: 100 }),
    ])
    const byStore = new Map<number, string>()
    accounts.list.forEach((a: MerchantAccount) => {
      if (a.storeId) byStore.set(a.storeId, a.merchantName)
    })
    merchantByStore.value = byStore
    const map = new Map<number, ProductMerchant>()
    products.list.forEach((p) => {
      if (p.categoryId && !map.has(p.categoryId)) map.set(p.categoryId, p)
    })
    samples.value = map
  } catch {
    // 样例信息失败不影响分类树本身
  }
}

async function load() {
  loading.value = true
  try {
    tree.value = await getCategoryTree()
    expandAll()
    void loadSamples()
  } finally {
    loading.value = false
  }
}

function openCreate(parent?: Category) {
  modal.open = true
  modal.mode = 'create'
  modal.form = {
    id: 0,
    parentId: parent?.id ?? 0,
    parentName: parent?.name ?? '一级分类',
    name: '',
    sort: 100,
  }
}

function openEdit(node: Category, parent?: Category) {
  modal.open = true
  modal.mode = 'edit'
  modal.form = {
    id: node.id,
    parentId: node.parentId,
    parentName: parent?.name ?? '一级分类',
    name: node.name,
    sort: node.sort,
  }
}

async function save() {
  const name = modal.form.name.trim()
  if (!name) {
    ElMessage.warning('请填写分类名称')
    return
  }
  modal.saving = true
  try {
    if (modal.mode === 'create') {
      await createCategory({
        parentId: modal.form.parentId || undefined,
        name,
        sort: Number(modal.form.sort) || 100,
      })
      if (modal.form.parentId) {
        const next = new Set(expanded.value)
        next.add(modal.form.parentId)
        expanded.value = next
      }
      ElMessage.success('已新增分类')
    } else {
      await updateCategory(modal.form.id, { name, sort: Number(modal.form.sort) || 100 })
      ElMessage.success('已保存分类')
    }
    modal.open = false
    await load()
  } finally {
    modal.saving = false
  }
}

async function toggleStatus(node: Category) {
  const next = node.status === 'NORMAL' ? 'DISABLED' : 'NORMAL'
  const label = next === 'NORMAL' ? '启用' : '停用'
  try {
    await ElMessageBox.confirm(
      next === 'DISABLED'
        ? `停用「${node.name}」后，该分类下的商品不再被前台检索，确定停用？`
        : `确定启用「${node.name}」？`,
      `${label}分类`,
      { confirmButtonText: label, cancelButtonText: '取消', type: next === 'DISABLED' ? 'warning' : 'success' },
    )
  } catch {
    return
  }
  await updateCategoryStatus(node.id, next)
  ElMessage.success(`已${label}`)
  await load()
}

async function remove(node: Category) {
  try {
    await ElMessageBox.confirm(
      `删除「${node.name}」？有子分类或商品时后端会拒绝删除。`,
      '删除分类',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  try {
    await deleteCategory(node.id)
    ElMessage.success('已删除分类')
    await load()
  } catch {
    // 错误提示由 axios 拦截器统一处理
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Catalog</span>
        <h1 class="page-title">分类管理</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索分类名称"
          clearable
          style="width: 230px"
        />
        <el-button @click="expandAll">展开全部</el-button>
        <el-button @click="collapseAll">收起全部</el-button>
        <el-button type="primary" @click="openCreate()">新增一级分类</el-button>
      </div>
    </header>

    <div class="toolbar-row">
      <div class="chip-row">
        <button class="f-chip" :class="{ 'is-active': statusFilter === 'ALL' }" @click="setStatusFilter('ALL')">
          全部 <span class="n">{{ counts.all }}</span>
        </button>
        <button class="f-chip" :class="{ 'is-active': statusFilter === 'NORMAL' }" @click="setStatusFilter('NORMAL')">
          启用 <span class="n">{{ counts.normal }}</span>
        </button>
        <button class="f-chip" :class="{ 'is-active': statusFilter === 'DISABLED' }" @click="setStatusFilter('DISABLED')">
          停用 <span class="n">{{ counts.disabled }}</span>
        </button>
      </div>
      <span class="toolbar-hint">最多三级；有子分类或商品时不能删除</span>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" row-key="node.id">
        <el-table-column label="分类名称" min-width="320">
          <template #default="{ row }">
            <div class="name-cell" :style="{ paddingLeft: `${(row.depth - 1) * 22}px` }">
              <button
                class="chev"
                :class="{ open: expanded.has(row.node.id), leaf: !row.node.children?.length }"
                @click="toggleExpand(row.node)"
              >
                <svg viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2.6" stroke-linecap="round" stroke-linejoin="round">
                  <path d="m9 5 7 7-7 7" />
                </svg>
              </button>
              <el-image
                v-if="sampleOf(row.node.id)"
                class="cat-thumb"
                :src="sampleOf(row.node.id)?.mainImage"
                fit="cover"
              >
                <template #error><div class="thumb-none">无图</div></template>
              </el-image>
              <div class="name-stack">
                <span class="cat-name">{{ row.node.name }}</span>
                <span v-if="sampleOf(row.node.id)" class="cat-sub">{{ sampleOf(row.node.id)?.name }}</span>
              </div>
              <div v-if="sampleOf(row.node.id)" class="cat-meta">
                <span>{{ sampleOf(row.node.id)?.storeName }}</span>
                <span class="cat-dot">·</span>
                <span>{{ merchantOf(sampleOf(row.node.id)?.storeId ?? 0) || '商家未知' }}</span>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="statusTone(row.node.status, 'category')">
              <span class="dot" />{{ CATEGORY_STATUS[row.node.status] ?? row.node.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="300" align="center">
          <template #default="{ row }">
            <div class="ops">
              <el-button v-if="row.depth < 3" link @click="openCreate(row.node)">新增子类</el-button>
              <el-button link @click="openEdit(row.node, rows.find((r) => r.node.id === row.node.parentId)?.node)">编辑</el-button>
              <el-button link @click="toggleStatus(row.node)">
                {{ row.node.status === 'NORMAL' ? '停用' : '启用' }}
              </el-button>
              <el-button link type="danger" @click="remove(row.node)">删除</el-button>
            </div>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有匹配的分类" :image-size="80" />
        </template>
      </el-table>
    </div>

    <el-dialog v-model="modal.open" :title="modal.mode === 'create' ? '新增分类' : '编辑分类'" width="440px">
      <el-form label-position="top" @submit.prevent="save">
        <el-form-item label="上级分类">
          <div class="readonly">{{ modal.form.parentName }}</div>
        </el-form-item>
        <el-form-item label="分类名称" required>
          <el-input v-model="modal.form.name" maxlength="64" placeholder="如 咖啡冲调" />
        </el-form-item>
        <el-form-item label="排序值">
          <el-input-number v-model="modal.form.sort" :min="0" :max="999" :step="1" style="width: 100%" />
          <span class="sort-hint">数值越小越靠前，同级内生效</span>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="modal.open = false">取消</el-button>
        <el-button type="primary" :loading="modal.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.name-cell {
  display: flex;
  align-items: center;
  gap: 8px;
  min-height: 44px;
  padding-right: 8px;
}

.cat-thumb {
  width: 44px;
  height: 44px;
  flex: 0 0 44px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--bg);
  overflow: hidden;
}

.thumb-none {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 10px;
  color: var(--meta);
  border: 1px dashed var(--border-strong);
  border-radius: 8px;
  box-sizing: border-box;
}

.name-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}

.cat-sub {
  max-width: 280px;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
  font-size: 11px;
  color: var(--meta);
}

.cat-meta {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 6px;
  white-space: nowrap;
  font-size: 11px;
  color: var(--muted);
}

.cat-dot {
  color: var(--meta);
}

.chev {
  width: 24px;
  height: 24px;
  flex: 0 0 24px;
  border: none;
  background: none;
  border-radius: 6px;
  display: grid;
  place-items: center;
  cursor: pointer;
  color: var(--meta);
}

.chev:hover {
  background: rgba(255, 255, 255, 0.06);
  color: var(--fg);
}

.chev.leaf {
  visibility: hidden;
}

.chev svg {
  width: 13px;
  height: 13px;
  transition: transform 0.18s ease;
}

.chev.open svg {
  transform: rotate(90deg);
}

.cat-name {
  font-weight: 600;
  font-size: 14px;
  color: var(--fg);
}

.cat-path {
  font-size: 10px;
  color: var(--meta);
  opacity: 0.7;
}

.ops {
  display: flex;
  justify-content: center;
  gap: 2px;
  flex-wrap: nowrap;
}

.ops :deep(.el-button) {
  margin-left: 0;
  font-size: 12px;
  padding: 0 4px;
}

.readonly {
  width: 100%;
  height: 32px;
  display: flex;
  align-items: center;
  padding: 0 11px;
  border-radius: var(--radius-sm);
  background: var(--surface-2);
  border: 1px solid var(--border);
  color: var(--muted);
  font-size: 13px;
}

.sort-hint {
  margin-top: 4px;
  font-size: 11px;
  color: var(--meta);
}
</style>
