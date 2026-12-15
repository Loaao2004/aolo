<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import {
  createCategory,
  deleteCategory,
  getCategoryTree,
  updateCategory,
  updateCategoryStatus,
} from '@/api/category'
import type { Category } from '@/api/types'

const ICON_OPTIONS = ['tag', 'store', 'flame', 'sparkles', 'settings', 'users', 'key', 'ticket', 'inbox', 'file-text', 'image', 'shield']
const FALLBACK_ICON = 'tag'

interface TreeRow {
  node: Category
  depth: number
  hasChildren: boolean
  open: boolean
  countText: string
}

const tree = ref<Category[]>([])
const loading = ref(false)
const keyword = ref('')
const statusFilter = ref('')
const expanded = reactive(new Set<number>())
const selectedId = ref<number | null>(null)
const creating = ref(false)
const saving = ref(false)
const acting = ref(false)

const form = reactive({ name: '', sort: 1, icon: 'tag', enabled: true, parentId: 0 })

const stats = computed(() => {
  const l1 = tree.value.length
  const l2 = tree.value.reduce((sum, node) => sum + (node.children?.length ?? 0), 0)
  const l3 = tree.value.reduce(
    (sum, node) => sum + (node.children ?? []).reduce((inner, child) => inner + (child.children?.length ?? 0), 0),
    0,
  )
  return { l1, l2, l3, total: l1 + l2 + l3 }
})

const disabledCount = computed(() => {
  let count = 0
  const walk = (nodes: Category[]) => {
    nodes.forEach((node) => {
      if (node.status === 'DISABLED') count += 1
      if (node.children?.length) walk(node.children)
    })
  }
  walk(tree.value)
  return count
})

function matches(node: Category, text: string): boolean {
  if (!text) return true
  if (node.name.toLowerCase().includes(text)) return true
  return (node.children ?? []).some((child) => matches(child, text))
}

function matchesStatus(node: Category, status: string): boolean {
  if (!status) return true
  if (node.status === status) return true
  return (node.children ?? []).some((child) => matchesStatus(child, status))
}

const filteredTree = computed(() => {
  const text = keyword.value.trim().toLowerCase()
  const walk = (nodes: Category[]): Category[] =>
    nodes
      .filter((node) => matches(node, text) && matchesStatus(node, statusFilter.value))
      .map((node) => ({ ...node, children: walk(node.children ?? []) }))
  return walk(tree.value)
})

const filtering = computed(() => !!keyword.value.trim() || !!statusFilter.value)

const rows = computed<TreeRow[]>(() => {
  const out: TreeRow[] = []
  const walk = (nodes: Category[], depth: number) => {
    nodes.forEach((node) => {
      const hasChildren = (node.children?.length ?? 0) > 0
      const open = filtering.value || expanded.has(node.id)
      let countText = ''
      if (depth === 1) {
        const count2 = node.children?.length ?? 0
        const count3 = (node.children ?? []).reduce((sum, child) => sum + (child.children?.length ?? 0), 0)
        countText = `${count2} / ${count3}`
      } else if (depth === 2) {
        countText = String(node.children?.length ?? 0)
      }
      out.push({ node, depth, hasChildren, open, countText })
      if (hasChildren && open) walk(node.children, depth + 1)
    })
  }
  walk(filteredTree.value, 1)
  return out
})

const selected = computed<Category | null>(() => {
  if (selectedId.value === null) return null
  let hit: Category | null = null
  const walk = (nodes: Category[]) => {
    nodes.forEach((node) => {
      if (node.id === selectedId.value) hit = node
      if (node.children?.length) walk(node.children)
    })
  }
  walk(tree.value)
  return hit
})

const parentName = computed(() => {
  const node = selected.value
  if (!node || !node.parentId) return ''
  let hit = ''
  tree.value.forEach((l1) => {
    if (l1.id === node.parentId) hit = l1.name
    ;(l1.children ?? []).forEach((l2) => {
      if (l2.id === node.parentId) hit = l2.name
    })
  })
  return hit
})

const parentPath = computed(() => {
  const node = selected.value
  if (!node) return []
  const names: string[] = []
  if (node.level === 3) {
    tree.value.forEach((l1) => {
      ;(l1.children ?? []).forEach((l2) => {
        if (l2.id === node.parentId) names.push(l1.name, l2.name)
      })
    })
  } else if (node.level === 2) {
    tree.value.forEach((l1) => {
      if (l1.id === node.parentId) names.push(l1.name)
    })
  }
  names.push(node.name)
  return names
})

const level1Options = computed(() => tree.value.map((node) => ({ id: node.id, name: node.name })))

function syncForm() {
  const node = selected.value
  if (!node) return
  form.name = node.name
  form.sort = node.sort ?? 1
  form.icon = node.icon || FALLBACK_ICON
  form.enabled = node.status !== 'DISABLED'
  form.parentId = node.parentId ?? 0
}

function iconOf(row: TreeRow) {
  if (row.depth === 1) return row.node.icon || FALLBACK_ICON
  return row.depth === 2 ? 'git-branch' : 'tag'
}

function toggle(row: TreeRow) {
  if (!row.hasChildren) return
  if (expanded.has(row.node.id)) expanded.delete(row.node.id)
  else expanded.add(row.node.id)
}

function expandAll() {
  const ids: number[] = []
  tree.value.forEach((l1) => {
    if (l1.children?.length) ids.push(l1.id)
    ;(l1.children ?? []).forEach((l2) => {
      if (l2.children?.length) ids.push(l2.id)
    })
  })
  if (expanded.size >= ids.length) expanded.clear()
  else ids.forEach((id) => expanded.add(id))
}

function select(node: Category) {
  creating.value = false
  selectedId.value = node.id
  syncForm()
}

function startCreate() {
  creating.value = true
  selectedId.value = null
  form.name = ''
  form.sort = 1
  form.icon = 'tag'
  form.enabled = true
  form.parentId = 0
}

function cancelEdit() {
  if (creating.value) {
    creating.value = false
    if (rows.value.length) select(rows.value[0].node)
    return
  }
  syncForm()
}

async function reload(keepSelection = true) {
  loading.value = true
  try {
    const list = await getCategoryTree()
    tree.value = list
    // 首次加载默认展开所有一级
    if (!expanded.size) list.forEach((node) => expanded.add(node.id))
    if (keepSelection && selectedId.value !== null && !selected.value) {
      selectedId.value = null
    }
    if (selected.value) syncForm()
  } finally {
    loading.value = false
  }
}

async function save() {
  const name = form.name.trim()
  if (!name) {
    ElMessage.warning('请填写分类名称')
    return
  }
  if (name.length > 20) {
    ElMessage.warning('分类名称不超过 20 个字')
    return
  }
  saving.value = true
  try {
    if (creating.value) {
      await createCategory({ parentId: form.parentId || undefined, name, icon: form.icon, sort: Number(form.sort) || 1 })
      ElMessage.success('分类已新增')
      creating.value = false
      await reload(false)
      return
    }
    const node = selected.value
    if (!node) return
    await updateCategory(node.id, { name, icon: form.icon, sort: Number(form.sort) || 1 })
    const shouldEnable = node.status === 'DISABLED'
    if (form.enabled === shouldEnable) {
      await updateCategoryStatus(node.id, form.enabled ? 'NORMAL' : 'DISABLED')
    }
    ElMessage.success('已保存')
    await reload()
  } catch {
    /* 拦截器已提示 */
  } finally {
    saving.value = false
  }
}

async function remove() {
  const node = selected.value
  if (!node) return
  if ((node.children?.length ?? 0) > 0) {
    ElMessage.warning('请先删除或迁移该分类下的子分类')
    return
  }
  try {
    await ElMessageBox.confirm(
      `删除分类「${node.name}」？删除为软删除并写入审计日志。`,
      '删除分类',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  acting.value = true
  try {
    await deleteCategory(node.id)
    ElMessage.success('已删除')
    selectedId.value = null
    await reload(false)
    if (rows.value.length) select(rows.value[0].node)
  } catch {
    /* 拦截器已提示（如类目下仍有商品） */
  } finally {
    acting.value = false
  }
}

onMounted(async () => {
  await reload(false)
  if (rows.value.length) select(rows.value[0].node)
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">分类管理</h1>
        <p class="page-desc">
          {{ stats.l1 }} 个一级 / {{ stats.l2 }} 个二级 / {{ stats.l3 }} 个三级；排序与状态改动即时作用于买家端导航与筛选（缓存 5 分钟内生效）。
        </p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-outline btn-sm" type="button" @click="expandAll">
          <AppIcon name="chevrons-down" :size="14" />展开 / 收起
        </button>
        <button class="btn btn-primary btn-sm" type="button" @click="startCreate">
          <AppIcon name="plus" :size="14" />新增分类
        </button>
      </div>
    </div>

    <div class="cat-layout">
      <section class="card" aria-labelledby="tree-title">
        <div class="card-head">
          <h2 id="tree-title" class="card-title">分类树 <span>三级结构</span></h2>
          <div class="cat-stats">
            <div class="cat-stat"><b class="num">{{ stats.l1 }}</b><span>一级</span></div>
            <div class="cat-stat"><b class="num">{{ stats.l2 }}</b><span>二级</span></div>
            <div class="cat-stat"><b class="num">{{ stats.l3 }}</b><span>三级</span></div>
          </div>
        </div>

        <div class="toolbar">
          <label class="search-field">
            <AppIcon name="search" :size="15" />
            <input v-model="keyword" type="search" placeholder="搜索分类名称" aria-label="搜索分类" />
          </label>
          <div class="select-wrap">
            <select v-model="statusFilter" class="select" aria-label="分类状态">
              <option value="">全部状态</option>
              <option value="NORMAL">已启用</option>
              <option value="DISABLED">已停用</option>
            </select>
          </div>
          <div class="toolbar-end">
            <span class="muted" style="font-size: 11px">共 {{ stats.total }} 个 · 停用 {{ disabledCount }} 个</span>
          </div>
        </div>

        <div class="tree" role="tree" aria-label="三级分类树">
          <div
            v-for="row in rows"
            :key="row.node.id"
            class="tree-row"
            :class="[
              row.depth === 2 ? 'tree-d2' : '',
              row.depth === 3 ? 'tree-d3' : '',
              row.open ? 'is-open' : '',
              row.node.id === selectedId && !creating ? 'is-active' : '',
              row.node.status === 'DISABLED' ? 'is-off' : '',
            ]"
            role="treeitem"
            :aria-level="row.depth"
            :aria-selected="row.node.id === selectedId"
            tabindex="0"
            @click="select(row.node)"
          >
            <button
              class="tree-toggle"
              :class="{ 'is-leaf': !row.hasChildren }"
              type="button"
              tabindex="-1"
              aria-label="展开或收起"
              @click.stop="toggle(row)"
            >
              <AppIcon name="chevron-right" :size="12" />
            </button>
            <AppIcon :name="iconOf(row)" :size="15" class="tree-ic" />
            <span class="tree-name">{{ row.node.name }}</span>
            <span v-if="row.countText" class="tree-count">{{ row.countText }}</span>
          </div>
          <div v-if="!rows.length" class="empty">
            <AppIcon name="inbox" :size="32" />
            <b>{{ loading ? '加载中…' : '没有匹配的分类' }}</b>
            <p>调整搜索词或状态筛选后重试。</p>
          </div>
        </div>

        <div class="card-foot">
          <span>
            <span class="tag" :class="disabledCount ? 'danger' : ''">{{ disabledCount }} 个停用</span>
            停用类目不会出现在买家端导航，但历史商品仍可访问。
          </span>
        </div>
      </section>

      <aside class="cat-panel" aria-label="分类编辑面板">
        <div class="card">
          <template v-if="creating">
            <div class="drawer-head">
              <div>
                <div class="drawer-no">新增分类</div>
                <h2>新建类目</h2>
              </div>
              <span class="tag">未保存</span>
            </div>
            <div class="drawer-body">
              <div class="form-section">
                <div class="form-grid">
                  <div class="field form-row">
                    <label for="cat-name">分类名称 <em>*</em><span class="counter">{{ form.name.length }} / 20</span></label>
                    <input id="cat-name" v-model="form.name" class="input" type="text" maxlength="20" placeholder="例如：宠物零食" />
                  </div>
                  <div class="field">
                    <label for="cat-parent">父级分类</label>
                    <div class="select-wrap" style="width: 100%">
                      <select id="cat-parent" v-model.number="form.parentId" class="select" style="width: 100%; max-width: none">
                        <option :value="0">无（一级分类）</option>
                        <option v-for="item in level1Options" :key="item.id" :value="item.id">{{ item.name }}</option>
                      </select>
                    </div>
                  </div>
                  <div class="field">
                    <label for="cat-sort">排序</label>
                    <div class="input-suffix">
                      <input id="cat-sort" v-model.number="form.sort" class="input num" type="number" min="1" max="99" />
                      <span>越小越前</span>
                    </div>
                  </div>
                  <div class="field form-row">
                    <label>分类图标</label>
                    <div class="icon-picker">
                      <button
                        v-for="icon in ICON_OPTIONS"
                        :key="icon"
                        class="icon-opt"
                        :class="{ 'is-on': form.icon === icon }"
                        type="button"
                        :aria-label="icon"
                        @click="form.icon = icon"
                      >
                        <AppIcon :name="icon" :size="16" />
                      </button>
                    </div>
                  </div>
                </div>
              </div>
              <div class="form-actions">
                <button class="btn btn-primary" type="button" :disabled="saving" @click="save">
                  <AppIcon name="check" :size="14" />保存
                </button>
                <button class="btn btn-outline" type="button" @click="cancelEdit">取消</button>
              </div>
              <div class="drawer-hint">
                <AppIcon name="info" :size="12" />新建二级分类会出现在所选一级分类下；三级分类请先建好二级再在其下新增。
              </div>
            </div>
          </template>

          <template v-else-if="selected">
            <div class="drawer-head">
              <div>
                <div class="drawer-no">分类 ID {{ selected.id }} · {{ selected.level }} 级</div>
                <h2>{{ selected.name }}</h2>
              </div>
              <span class="tag" :class="selected.status === 'NORMAL' ? 'success' : ''">
                {{ selected.status === 'NORMAL' ? '已启用' : '已停用' }}
              </span>
            </div>
            <div class="drawer-body">
              <div class="cat-path">
                <template v-for="(name, index) in parentPath" :key="index">
                  <AppIcon v-if="index" name="chevron-right" :size="11" />
                  <span>{{ name }}</span>
                </template>
              </div>

              <div class="form-section" style="margin-top: 14px">
                <div class="form-grid">
                  <div class="field form-row">
                    <label for="cat-name">分类名称 <em>*</em><span class="counter">{{ form.name.length }} / 20</span></label>
                    <input id="cat-name" v-model="form.name" class="input" type="text" maxlength="20" />
                    <span class="hint">买家端导航与筛选展示的文案，建议不超过 8 个汉字。</span>
                  </div>
                  <div class="field">
                    <label for="cat-parent">父级分类</label>
                    <div class="select-wrap" style="width: 100%">
                      <select id="cat-parent" class="select" style="width: 100%; max-width: none" disabled>
                        <option>{{ parentName || '无（一级分类）' }}</option>
                      </select>
                    </div>
                    <span class="hint">接口不支持迁移父级，如需调整请在目标父级下新增。</span>
                  </div>
                  <div class="field">
                    <label for="cat-sort">排序</label>
                    <div class="input-suffix">
                      <input id="cat-sort" v-model.number="form.sort" class="input num" type="number" min="1" max="99" />
                      <span>越小越前</span>
                    </div>
                  </div>
                  <div class="field form-row">
                    <label>分类图标</label>
                    <div class="icon-picker">
                      <button
                        v-for="icon in ICON_OPTIONS"
                        :key="icon"
                        class="icon-opt"
                        :class="{ 'is-on': form.icon === icon }"
                        type="button"
                        :aria-label="icon"
                        @click="form.icon = icon"
                      >
                        <AppIcon :name="icon" :size="16" />
                      </button>
                    </div>
                  </div>
                  <div class="field form-row">
                    <label>状态</label>
                    <label class="switch">
                      <input v-model="form.enabled" type="checkbox" />
                      <span class="switch-track" />
                      <span class="switch-state">{{ form.enabled ? '已启用（买家端可见）' : '已停用（买家端隐藏）' }}</span>
                    </label>
                  </div>
                </div>
              </div>

              <div class="drawer-block" style="margin-top: 16px; padding-top: 14px">
                <div class="drawer-label"><AppIcon name="eye" :size="13" />买家端预览</div>
                <div class="cat-preview">
                  <span class="cat-preview-ic"><AppIcon :name="form.icon || FALLBACK_ICON" :size="18" /></span>
                  <div>
                    <b>{{ form.name || '分类名称' }}</b>
                    <span>{{ parentPath.slice(0, 2).join(' / ') || '一级分类' }}</span>
                  </div>
                </div>
              </div>

              <div class="form-actions">
                <button class="btn btn-primary" type="button" :disabled="saving" @click="save">
                  <AppIcon name="check" :size="14" />保存
                </button>
                <button class="btn btn-outline" type="button" @click="cancelEdit">取消</button>
                <button
                  class="btn btn-outline danger"
                  type="button"
                  :class="{ 'is-disabled': (selected.children?.length ?? 0) > 0 }"
                  :aria-disabled="(selected.children?.length ?? 0) > 0"
                  :data-tip="(selected.children?.length ?? 0) > 0 ? '需先移出该分类下的子分类' : undefined"
                  :disabled="acting"
                  style="margin-left: auto"
                  @click="remove"
                >
                  删除
                </button>
              </div>
              <div class="drawer-hint">
                <AppIcon name="info" :size="12" />
                修改名称会同步更新买家端已缓存的分类文案（缓存 5 分钟）；删除为软删除并写入审计日志。
              </div>
            </div>
          </template>

          <div v-else class="empty">
            <AppIcon name="git-branch" :size="32" />
            <b>选择左侧分类</b>
            <p>查看并编辑名称、排序、图标与启用状态。</p>
          </div>
        </div>
      </aside>
    </div>
  </div>
</template>
