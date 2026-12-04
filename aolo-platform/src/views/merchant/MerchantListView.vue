<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { approveMerchant, getMerchant, listMerchants, rejectMerchant } from '@/api/merchant'
import type { MerchantApply } from '@/api/types'
import { formatDateTime, MERCHANT_STATUS, statusTone } from '@/utils/format'

type Filter = 'ALL' | 'PENDING' | 'APPROVED' | 'REJECTED'

const filter = ref<Filter>('ALL')
const keyword = ref('')
const loading = ref(false)
const rows = ref<MerchantApply[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const stats = reactive({ pending: 0, approved: 0, rejected: 0 })

const drawer = reactive({
  open: false,
  loading: false,
  data: null as MerchantApply | null,
  actionLoading: false,
  rejectOpen: false,
  remark: '',
})

const tabs: Array<{ key: Filter; label: string; count: () => number }> = [
  { key: 'ALL', label: '全部', count: () => page.total },
  { key: 'PENDING', label: '待审核', count: () => stats.pending },
  { key: 'APPROVED', label: '已通过', count: () => stats.approved },
  { key: 'REJECTED', label: '已驳回', count: () => stats.rejected },
]

async function load() {
  loading.value = true
  try {
    const result = await listMerchants({
      status: filter.value === 'ALL' ? undefined : filter.value,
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
    listMerchants({ status: 'PENDING', pageNum: 1, pageSize: 1 }),
    listMerchants({ status: 'APPROVED', pageNum: 1, pageSize: 1 }),
    listMerchants({ status: 'REJECTED', pageNum: 1, pageSize: 1 }),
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

async function openDetail(row: MerchantApply) {
  drawer.open = true
  drawer.loading = true
  drawer.rejectOpen = false
  drawer.remark = ''
  try {
    drawer.data = await getMerchant(row.id)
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
    await ElMessageBox.confirm(`确认通过「${drawer.data.merchantName}」的入驻申请？通过后会自动创建商家与管理员账号。`, '通过入驻', {
      confirmButtonText: '通过',
      cancelButtonText: '取消',
      type: 'success',
    })
  } catch {
    return
  }
  drawer.actionLoading = true
  try {
    await approveMerchant(drawer.data.id, drawer.remark.trim())
    ElMessage.success('已通过入驻申请')
    closeDrawer()
    await Promise.all([load(), loadStats()])
  } finally {
    drawer.actionLoading = false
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
    await rejectMerchant(drawer.data.id, remark)
    ElMessage.success('已驳回入驻申请')
    closeDrawer()
    await Promise.all([load(), loadStats()])
  } finally {
    drawer.actionLoading = false
  }
}

onMounted(async () => {
  await Promise.all([load(), loadStats()])
})
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Merchant Review</span>
        <h1 class="page-title">商家审核</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索店铺或联系人"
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
        <div class="stat-foot">入驻申请等待处理</div>
      </div>
      <div class="stat is-ok">
        <div class="stat-label">已通过</div>
        <div class="stat-value">{{ stats.approved }}</div>
        <div class="stat-foot">已创建商家与管理员账号</div>
      </div>
      <div class="stat">
        <div class="stat-label">已驳回</div>
        <div class="stat-value">{{ stats.rejected }}</div>
        <div class="stat-foot">驳回原因对商家可见</div>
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
      <span class="toolbar-hint">点击行查看入驻材料</span>
    </div>

    <div class="table-card">
      <el-table
        v-loading="loading"
        :data="rows"
        row-key="id"
        @row-click="openDetail"
      >
        <el-table-column label="商家" min-width="230">
          <template #default="{ row }">
            <div class="shop-cell">
              <span class="avatar">{{ row.merchantName.slice(0, 1) }}</span>
              <div>
                <div class="shop-name">{{ row.merchantName }}</div>
                <div class="shop-id mono">{{ row.applyNo }}</div>
              </div>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="联系人" min-width="150">
          <template #default="{ row }">
            <div class="contact">{{ row.contactName }}</div>
            <div class="phone mono">{{ row.contactPhone }}</div>
          </template>
        </el-table-column>
        <el-table-column label="登录账号" min-width="130">
          <template #default="{ row }">
            <span class="mono muted">{{ row.username }}</span>
          </template>
        </el-table-column>
        <el-table-column label="提交时间" min-width="150">
          <template #default="{ row }">
            <span class="mono muted nowrap">{{ formatDateTime(row.createTime) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="statusTone(row.status, 'merchant')">
              <span class="dot" />{{ MERCHANT_STATUS[row.status] ?? row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="90" align="center">
          <template #default="{ row }">
            <el-button link type="primary" @click.stop="openDetail(row)">查看</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有匹配的商家申请" :image-size="80" />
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

    <el-drawer v-model="drawer.open" size="440px" :with-header="false" @closed="drawer.data = null">
      <div v-loading="drawer.loading" class="drawer-body">
        <template v-if="drawer.data">
          <div class="drawer-head">
            <div>
              <h2 class="drawer-title">{{ drawer.data.merchantName }}</h2>
              <div class="drawer-sub mono">{{ drawer.data.applyNo }}</div>
            </div>
            <span class="status-pill" :class="statusTone(drawer.data.status, 'merchant')">
              <span class="dot" />{{ MERCHANT_STATUS[drawer.data.status] ?? drawer.data.status }}
            </span>
          </div>

          <p class="section-label">主体信息</p>
          <div class="form-grid">
            <div><div class="field-k">店铺名称</div><div class="field-v">{{ drawer.data.merchantName }}</div></div>
            <div><div class="field-k">登录账号</div><div class="field-v mono">{{ drawer.data.username }}</div></div>
            <div><div class="field-k">联系人</div><div class="field-v">{{ drawer.data.contactName }}</div></div>
            <div><div class="field-k">联系电话</div><div class="field-v mono">{{ drawer.data.contactPhone }}</div></div>
            <div><div class="field-k">执照编号</div><div class="field-v mono">{{ drawer.data.licenseNo || '—' }}</div></div>
            <div><div class="field-k">提交时间</div><div class="field-v mono">{{ formatDateTime(drawer.data.createTime) }}</div></div>
          </div>

          <p class="section-label" style="margin-top: 24px">资质材料</p>
          <div v-if="drawer.data.licenseImage" class="license">
            <img :src="drawer.data.licenseImage" alt="营业执照" class="license-img" />
            <div class="license-meta">
              <div class="field-v">营业执照</div>
              <div class="field-k">商家提交的证照图片</div>
            </div>
          </div>
          <div v-else class="license empty-license">
            <span class="muted">未上传执照图片</span>
            <span class="meta">执照编号 {{ drawer.data.licenseNo || '未填写' }}</span>
          </div>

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
              placeholder="说明资质缺失或信息不一致的地方，商家会看到这段内容"
            />
          </div>

          <div v-if="drawer.data.status === 'PENDING'" class="drawer-actions">
            <el-button :loading="drawer.actionLoading" @click="reject">
              {{ drawer.rejectOpen ? '确认驳回' : '驳回' }}
            </el-button>
            <el-button type="primary" :loading="drawer.actionLoading" @click="approve">通过入驻</el-button>
          </div>
          <div v-else class="drawer-done">
            该申请{{ MERCHANT_STATUS[drawer.data.status] ?? drawer.data.status }}，无需再次处理。
          </div>
        </template>
      </div>
    </el-drawer>
  </div>
</template>

<style scoped>
.shop-cell {
  display: flex;
  align-items: center;
  gap: 12px;
}

.avatar {
  display: grid;
  place-items: center;
  width: 32px;
  height: 32px;
  flex: 0 0 32px;
  border-radius: 9px;
  background: var(--accent-soft);
  border: 1px solid rgba(4, 159, 217, 0.35);
  color: var(--accent-hover);
  font-weight: 600;
  font-size: 13px;
}

.shop-name {
  font-weight: 600;
  font-size: 14px;
  color: var(--fg);
}

.shop-id {
  font-size: 11px;
  color: var(--meta);
}

.contact {
  color: var(--fg);
}

.phone {
  font-size: 11px;
  color: var(--meta);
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
  margin-bottom: 20px;
}

.drawer-title {
  font-size: 22px;
  color: var(--fg);
}

.drawer-sub {
  margin-top: 4px;
  font-size: 12px;
  color: var(--meta);
}

.license {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 12px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
  background: var(--surface-2);
}

.license-img {
  width: 84px;
  height: 60px;
  object-fit: cover;
  border-radius: 6px;
  border: 1px solid var(--border);
  background: var(--head);
}

.empty-license {
  flex-direction: column;
  align-items: flex-start;
  gap: 4px;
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
