<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  addItem,
  createActivity,
  deleteActivity,
  deleteItem,
  disableActivity,
  enableActivity,
  getActivity,
  listActivities,
  SECKILL_STATUS,
  secTone,
  updateActivity,
  updateItem,
  type SeckillActivity,
  type SeckillDetail,
  type SeckillItem,
} from '@/api/seckill'

const loading = ref(false)
const rows = ref<SeckillActivity[]>([])
const total = ref(0)
const page = ref(1)
const pageSize = ref(10)
const filterStatus = ref('')

const dialog = reactive({
  open: false,
  mode: 'create' as 'create' | 'edit',
  id: 0,
  saving: false,
  form: { name: '', description: '', startTime: '', endTime: '' },
})

const drawer = reactive({
  open: false,
  loading: false,
  detail: null as SeckillDetail | null,
})

const itemDialog = reactive({
  open: false,
  mode: 'create' as 'create' | 'edit',
  id: 0,
  saving: false,
  form: { productId: 1, skuId: 1, seckillPrice: 99, seckillStock: 10, perMemberLimit: 1, sortOrder: 0 },
})

async function load() {
  loading.value = true
  try {
    const res = await listActivities({
      pageNum: page.value,
      pageSize: pageSize.value,
      status: filterStatus.value || undefined,
    })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function setStatus(value: string) {
  filterStatus.value = value
  page.value = 1
  load()
}

function openCreate() {
  dialog.mode = 'create'
  dialog.id = 0
  dialog.form = { name: '', description: '', startTime: '', endTime: '' }
  dialog.open = true
}

function openEdit(row: SeckillActivity) {
  dialog.mode = 'edit'
  dialog.id = row.id
  dialog.form = {
    name: row.name,
    description: row.description || '',
    startTime: row.startTime,
    endTime: row.endTime,
  }
  dialog.open = true
}

async function save() {
  if (!dialog.form.name.trim()) return ElMessage.warning('请填写活动名称')
  if (!dialog.form.startTime || !dialog.form.endTime) return ElMessage.warning('请选择活动时间')
  dialog.saving = true
  try {
    if (dialog.mode === 'create') {
      await createActivity({ ...dialog.form })
      ElMessage.success('活动已创建')
    } else {
      await updateActivity(dialog.id, { ...dialog.form })
      ElMessage.success('活动已更新')
    }
    dialog.open = false
    load()
  } finally {
    dialog.saving = false
  }
}

async function toggle(row: SeckillActivity, enable: boolean) {
  const action = enable ? '启用' : '停用'
  await ElMessageBox.confirm(`${action}后${enable ? '买家可参与' : '买家将无法参与'}「${row.name}」，确认${action}？`, `确认${action}`, {
    type: 'warning',
  })
  if (enable) await enableActivity(row.id)
  else await disableActivity(row.id)
  ElMessage.success(`已${action}`)
  load()
}

async function remove(row: SeckillActivity) {
  await ElMessageBox.confirm(`确认删除秒杀活动「${row.name}」？删除后不可恢复。`, '删除活动', { type: 'warning' })
  await deleteActivity(row.id)
  ElMessage.success('已删除')
  load()
}

async function openItems(row: SeckillActivity) {
  drawer.open = true
  drawer.loading = true
  try {
    drawer.detail = await getActivity(row.id)
  } finally {
    drawer.loading = false
  }
}

async function refreshItems() {
  if (!drawer.detail) return
  drawer.detail = await getActivity(drawer.detail.id)
}

function openAddItem() {
  itemDialog.mode = 'create'
  itemDialog.id = 0
  itemDialog.form = { productId: 1, skuId: 1, seckillPrice: 99, seckillStock: 10, perMemberLimit: 1, sortOrder: 0 }
  itemDialog.open = true
}

function openEditItem(item: SeckillItem) {
  itemDialog.mode = 'edit'
  itemDialog.id = item.id
  itemDialog.form = {
    productId: item.productId,
    skuId: item.skuId,
    seckillPrice: item.seckillPrice,
    seckillStock: item.seckillStock,
    perMemberLimit: item.perMemberLimit,
    sortOrder: item.sortOrder,
  }
  itemDialog.open = true
}

async function saveItem() {
  if (!drawer.detail) return
  itemDialog.saving = true
  try {
    if (itemDialog.mode === 'create') {
      await addItem(drawer.detail.id, { ...itemDialog.form })
      ElMessage.success('商品已加入秒杀')
    } else {
      await updateItem(drawer.detail.id, itemDialog.id, {
        seckillPrice: itemDialog.form.seckillPrice,
        seckillStock: itemDialog.form.seckillStock,
        perMemberLimit: itemDialog.form.perMemberLimit,
        sortOrder: itemDialog.form.sortOrder,
      })
      ElMessage.success('商品已更新')
    }
    itemDialog.open = false
    refreshItems()
  } finally {
    itemDialog.saving = false
  }
}

async function removeItem(item: SeckillItem) {
  if (!drawer.detail) return
  await ElMessageBox.confirm(`确认移除「${item.productName}」？`, '移除商品', { type: 'warning' })
  await deleteItem(drawer.detail.id, item.id)
  ElMessage.success('已移除')
  refreshItems()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="eyebrow">SECKILL</div>
        <h1>限时秒杀</h1>
        <p class="page-sub">创建秒杀活动、配置商品与限购。买家端仅展示已启用且未结束的活动。</p>
      </div>
      <button class="btn btn-primary" @click="openCreate">新建活动</button>
    </div>

    <div class="filters">
      <button class="f-chip" :class="{ on: filterStatus === '' }" @click="setStatus('')">全部</button>
      <button class="f-chip" :class="{ on: filterStatus === 'ENABLED' }" @click="setStatus('ENABLED')">已启用</button>
      <button class="f-chip" :class="{ on: filterStatus === 'DISABLED' }" @click="setStatus('DISABLED')">已停用</button>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" style="width: 100%">
        <el-table-column label="活动" min-width="220">
          <template #default="{ row }">
            <div class="name">{{ row.name }}</div>
            <div class="sub">{{ row.description || '—' }}</div>
          </template>
        </el-table-column>
        <el-table-column label="时间" min-width="260">
          <template #default="{ row }">
            <div class="sub">{{ row.startTime.replace('T', ' ') }}</div>
            <div class="sub">至 {{ row.endTime.replace('T', ' ') }}</div>
          </template>
        </el-table-column>
        <el-table-column label="商品" width="80">
          <template #default="{ row }">{{ row.itemCount }} 件</template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-pill" :class="secTone(row.status)">{{ SECKILL_STATUS[row.status] || row.status }}</span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="260" fixed="right">
          <template #default="{ row }">
            <button class="link" @click="openItems(row)">商品</button>
            <button class="link" @click="openEdit(row)">编辑</button>
            <button class="link" v-if="row.status === 'ENABLED'" @click="toggle(row, false)">停用</button>
            <button class="link" v-else @click="toggle(row, true)">启用</button>
            <button class="link danger" @click="remove(row)">删除</button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <span class="sub">共 {{ total }} 个活动</span>
        <el-pagination v-model:current-page="page" :total="total" :page-size="pageSize" layout="prev, pager, next" @current-change="load" />
      </div>
    </div>

    <el-dialog v-model="dialog.open" :title="dialog.mode === 'create' ? '新建秒杀活动' : '编辑秒杀活动'" width="520px">
      <el-form label-width="80px">
        <el-form-item label="活动名称" required>
          <el-input v-model="dialog.form.name" maxlength="60" show-word-limit />
        </el-form-item>
        <el-form-item label="活动说明">
          <el-input v-model="dialog.form.description" type="textarea" :rows="2" maxlength="200" />
        </el-form-item>
        <el-form-item label="开始时间" required>
          <el-date-picker v-model="dialog.form.startTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" />
        </el-form-item>
        <el-form-item label="结束时间" required>
          <el-date-picker v-model="dialog.form.endTime" type="datetime" value-format="YYYY-MM-DDTHH:mm:ss" style="width: 100%" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>

    <el-drawer v-model="drawer.open" size="720px" :title="drawer.detail?.name || '秒杀商品'">
      <div v-loading="drawer.loading">
        <div class="drawer-head">
          <div class="sub">{{ drawer.detail?.startTime?.replace('T', ' ') }} 至 {{ drawer.detail?.endTime?.replace('T', ' ') }}</div>
          <button class="btn btn-ghost" @click="openAddItem">添加商品</button>
        </div>
        <el-table :data="drawer.detail?.items || []">
          <el-table-column label="商品" min-width="200">
            <template #default="{ row }">
              <div class="name">{{ row.productName }}</div>
              <div class="sub">{{ row.skuSpec }} · SKU {{ row.skuId }}</div>
            </template>
          </el-table-column>
          <el-table-column label="秒杀价" width="100">
            <template #default="{ row }">¥{{ row.seckillPrice }}</template>
          </el-table-column>
          <el-table-column label="库存/已售" width="110">
            <template #default="{ row }">{{ row.remainingStock }}/{{ row.seckillStock }}</template>
          </el-table-column>
          <el-table-column label="限购" width="70" prop="perMemberLimit" />
          <el-table-column label="操作" width="120">
            <template #default="{ row }">
              <button class="link" @click="openEditItem(row)">编辑</button>
              <button class="link danger" @click="removeItem(row)">移除</button>
            </template>
          </el-table-column>
        </el-table>
      </div>
    </el-drawer>

    <el-dialog v-model="itemDialog.open" :title="itemDialog.mode === 'create' ? '添加秒杀商品' : '编辑秒杀商品'" width="480px">
      <el-form label-width="90px">
        <el-form-item v-if="itemDialog.mode === 'create'" label="商品 ID">
          <el-input-number v-model="itemDialog.form.productId" :min="1" />
        </el-form-item>
        <el-form-item v-if="itemDialog.mode === 'create'" label="SKU ID">
          <el-input-number v-model="itemDialog.form.skuId" :min="1" />
        </el-form-item>
        <el-form-item label="秒杀价">
          <el-input-number v-model="itemDialog.form.seckillPrice" :min="0.01" :precision="2" />
        </el-form-item>
        <el-form-item label="秒杀库存">
          <el-input-number v-model="itemDialog.form.seckillStock" :min="1" />
        </el-form-item>
        <el-form-item label="每人限购">
          <el-input-number v-model="itemDialog.form.perMemberLimit" :min="1" />
        </el-form-item>
        <el-form-item label="排序">
          <el-input-number v-model="itemDialog.form.sortOrder" :min="0" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="itemDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="itemDialog.saving" @click="saveItem">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.btn { border: 1px solid var(--border); background: transparent; color: var(--fg); border-radius: 8px; padding: 7px 16px; font-size: 13px; cursor: pointer; }
.btn-primary { background: var(--accent); border-color: var(--accent); color: #04161f; font-weight: 600; }
.btn-ghost { border-color: var(--accent); color: var(--accent); }
.filters { display: flex; gap: 8px; margin: 16px 0; }
.f-chip { border: 1px solid var(--border); background: transparent; color: var(--muted); border-radius: 999px; padding: 5px 14px; cursor: pointer; }
.f-chip.on { border-color: var(--accent); color: var(--accent); background: rgba(4, 159, 217, 0.08); }
.table-card { padding: 16px; }
.name { color: var(--fg); font-size: 13.5px; }
.sub { color: var(--meta); font-size: 12px; }
.link { border: 0; background: none; color: var(--accent); cursor: pointer; padding: 0 6px; font-size: 13px; }
.link.danger { color: #ff6b6b; }
.pager { display: flex; justify-content: space-between; align-items: center; padding-top: 12px; }
.drawer-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
</style>
