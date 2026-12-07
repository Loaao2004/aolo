<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  BANNER_POSITION,
  BANNER_STATUS,
  createBanner,
  deleteBanner,
  disableBanner,
  enableBanner,
  listBanners,
  updateBanner,
  type Banner,
  type BannerPayload,
} from '@/api/banners'
import { formatDateTime } from '@/utils/format'

const rows = ref<Banner[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = ref(10)
const status = ref('ALL')
const loading = ref(false)

const dialog = reactive({
  open: false,
  mode: 'create' as 'create' | 'edit',
  saving: false,
  id: 0,
  form: {
    title: '',
    imageUrl: '',
    linkUrl: '',
    position: 'HOME_TOP',
    sortOrder: 0,
    enabled: true,
    range: [] as string[],
  },
})

function resetForm() {
  dialog.form = {
    title: '',
    imageUrl: '',
    linkUrl: '',
    position: 'HOME_TOP',
    sortOrder: 0,
    enabled: true,
    range: [],
  }
}

async function load() {
  loading.value = true
  try {
    const res = await listBanners({
      status: status.value === 'ALL' ? undefined : status.value,
      pageNum: pageNum.value,
      pageSize: pageSize.value,
    })
    rows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function applyStatus(v: string) {
  status.value = v
  pageNum.value = 1
  load()
}

function openCreate() {
  dialog.mode = 'create'
  dialog.id = 0
  resetForm()
  dialog.open = true
}

function openEdit(row: Banner) {
  dialog.mode = 'edit'
  dialog.id = row.id
  dialog.form = {
    title: row.title,
    imageUrl: row.imageUrl,
    linkUrl: row.linkUrl || '',
    position: row.position || 'HOME_TOP',
    sortOrder: row.sortOrder || 0,
    enabled: row.status !== 'DISABLED',
    range: row.startTime && row.endTime ? [row.startTime, row.endTime] : [],
  }
  dialog.open = true
}

async function save() {
  if (!dialog.form.title.trim() || !dialog.form.imageUrl.trim()) {
    ElMessage.warning('请填写标题和图片地址')
    return
  }
  dialog.saving = true
  try {
    const payload: BannerPayload = {
      title: dialog.form.title.trim(),
      imageUrl: dialog.form.imageUrl.trim(),
      linkUrl: dialog.form.linkUrl.trim() || undefined,
      position: dialog.form.position,
      sortOrder: Number(dialog.form.sortOrder) || 0,
      enabled: dialog.form.enabled,
      startTime: dialog.form.range?.[0] || undefined,
      endTime: dialog.form.range?.[1] || undefined,
    }
    if (dialog.mode === 'create') {
      await createBanner(payload)
      ElMessage.success('Banner 已创建')
    } else {
      await updateBanner(dialog.id, payload)
      ElMessage.success('Banner 已保存')
    }
    dialog.open = false
    await load()
  } finally {
    dialog.saving = false
  }
}

async function toggle(row: Banner) {
  const enable = row.status !== 'ENABLED'
  await ElMessageBox.confirm(
    enable ? `启用后该 Banner 会在首页展示，确认启用？` : `停用后该 Banner 将立即从首页隐藏，确认停用？`,
    enable ? '启用 Banner' : '停用 Banner',
    { confirmButtonText: `确认${enable ? '启用' : '停用'}`, cancelButtonText: '取消', type: 'warning' },
  )
  if (enable) await enableBanner(row.id)
  else await disableBanner(row.id)
  ElMessage.success(enable ? '已启用' : '已停用')
  await load()
}

async function remove(row: Banner) {
  await ElMessageBox.confirm(`删除后不可恢复，确认删除「${row.title}」？`, '删除 Banner', {
    confirmButtonText: '确认删除',
    cancelButtonText: '取消',
    type: 'warning',
  })
  await deleteBanner(row.id)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <div class="eyebrow">HOMEPAGE</div>
        <h1>首页 Banner</h1>
        <p class="page-sub">配置买家首页轮播图，启用后按排序展示，支持投放时间窗。</p>
      </div>
      <el-button type="primary" @click="openCreate">新建 Banner</el-button>
    </div>

    <div class="chip-row">
      <button class="f-chip" :class="{ 'is-active': status === 'ALL' }" @click="applyStatus('ALL')">全部</button>
      <button class="f-chip" :class="{ 'is-active': status === 'ENABLED' }" @click="applyStatus('ENABLED')">已启用</button>
      <button class="f-chip" :class="{ 'is-active': status === 'DISABLED' }" @click="applyStatus('DISABLED')">已停用</button>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" row-key="id">
        <el-table-column label="Banner" min-width="280">
          <template #default="{ row }">
            <div class="banner-cell">
              <img :src="row.imageUrl" :alt="row.title" />
              <div>
                <div class="title">{{ row.title }}</div>
                <div class="meta">{{ row.linkUrl || '未设置跳转' }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="位置" width="110">
          <template #default="{ row }">{{ BANNER_POSITION[row.position] || row.position }}</template>
        </el-table-column>
        <el-table-column label="排序" width="80">
          <template #default="{ row }"><span class="mono">{{ row.sortOrder }}</span></template>
        </el-table-column>
        <el-table-column label="投放时间" min-width="200">
          <template #default="{ row }">
            <template v-if="row.startTime || row.endTime">
              <div class="time">{{ formatDateTime(row.startTime) }}</div>
              <div class="time muted">至 {{ formatDateTime(row.endTime) }}</div>
            </template>
            <span v-else class="muted">长期有效</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === 'ENABLED' ? 'ok' : 'draft'">
              {{ BANNER_STATUS[row.status] || row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="170" fixed="right">
          <template #default="{ row }">
            <button class="link" @click="openEdit(row)">编辑</button>
            <button class="link" @click="toggle(row)">{{ row.status === 'ENABLED' ? '停用' : '启用' }}</button>
            <button class="link danger" @click="remove(row)">删除</button>
          </template>
        </el-table-column>
      </el-table>
      <div class="pager">
        <span class="muted">共 {{ total }} 张</span>
        <el-pagination
          v-model:current-page="pageNum"
          v-model:page-size="pageSize"
          :total="total"
          :page-sizes="[10, 20, 50]"
          layout="sizes, prev, pager, next"
          @current-change="load"
          @size-change="load"
        />
      </div>
    </div>

    <el-dialog v-model="dialog.open" :title="dialog.mode === 'create' ? '新建 Banner' : '编辑 Banner'" width="560px" :close-on-click-modal="false">
      <el-form label-position="top">
        <el-form-item label="标题" required>
          <el-input v-model="dialog.form.title" maxlength="40" show-word-limit />
        </el-form-item>
        <el-form-item label="图片地址" required>
          <el-input v-model="dialog.form.imageUrl" placeholder="https://... 或 /uploads/..." />
        </el-form-item>
        <el-form-item label="跳转链接">
          <el-input v-model="dialog.form.linkUrl" placeholder="站内 /products/1，或外部 https://..." />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="展示位置">
            <el-select v-model="dialog.form.position" style="width: 100%">
              <el-option v-for="(label, key) in BANNER_POSITION" :key="key" :label="label" :value="key" />
            </el-select>
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="dialog.form.sortOrder" :min="0" :max="999" />
          </el-form-item>
        </div>
        <el-form-item label="投放时间">
          <el-date-picker
            v-model="dialog.form.range"
            type="datetimerange"
            start-placeholder="开始时间"
            end-placeholder="结束时间"
            value-format="YYYY-MM-DDTHH:mm:ss"
            style="width: 100%"
          />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch v-model="dialog.form.enabled" active-text="启用" inactive-text="停用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.chip-row { display: flex; gap: 8px; margin: 16px 0 12px; }
.table-card { margin-top: 0; }
.banner-cell { display: flex; align-items: center; gap: 12px; }
.banner-cell img { width: 96px; height: 54px; border-radius: 7px; object-fit: cover; background: #111; border: 1px solid var(--border); }
.title { font-weight: 600; }
.meta { margin-top: 3px; font-size: 11.5px; color: var(--meta); max-width: 320px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.mono { font-family: ui-monospace, SFMono-Regular, Menlo, Consolas, monospace; }
.time { font-size: 12.5px; }
.muted { color: var(--meta); font-size: 12px; }
.link { border: 0; background: none; color: var(--accent); cursor: pointer; padding: 0 8px 0 0; font-size: 13px; }
.link.danger { color: #ff5a5a; }
.link:hover { text-decoration: underline; }
.pager { display: flex; align-items: center; justify-content: space-between; padding: 12px 16px; border-top: 1px solid var(--border); }
.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }
</style>
