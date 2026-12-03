<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { listMerchantAccounts, updateMerchantAccountStatus } from '@/api/accounts'
import type { MerchantAccount } from '@/api/types'
import { ACCOUNT_STATUS, formatDateTime } from '@/utils/format'

type Filter = 'ALL' | 'APPROVED' | 'DISABLED'

const filter = ref<Filter>('ALL')
const keyword = ref('')
const loading = ref(false)
const rows = ref<MerchantAccount[]>([])
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })
const stats = reactive({ active: 0, disabled: 0 })

const tabs: Array<{ key: Filter; label: string; count: () => number }> = [
  { key: 'ALL', label: '全部', count: () => stats.active + stats.disabled },
  { key: 'APPROVED', label: '已启用', count: () => stats.active },
  { key: 'DISABLED', label: '已禁用', count: () => stats.disabled },
]

async function load() {
  loading.value = true
  try {
    const result = await listMerchantAccounts({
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
  const [normal, disabled] = await Promise.all([
    listMerchantAccounts({ status: 'APPROVED', pageNum: 1, pageSize: 1 }),
    listMerchantAccounts({ status: 'DISABLED', pageNum: 1, pageSize: 1 }),
  ])
  stats.active = normal.total
  stats.disabled = disabled.total
}

function pickFilter(key: Filter) {
  filter.value = key
  page.pageNum = 1
  load()
}

async function toggle(row: MerchantAccount) {
  const next = row.status === 'APPROVED' ? 'DISABLED' : 'APPROVED'
  const label = next === 'APPROVED' ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(
      next === 'DISABLED'
        ? `禁用「${row.merchantName}」后，该账号已登录的 Token 立即失效，店铺、商品、订单接口都会返回 403。确定禁用？`
        : `确定恢复「${row.merchantName}」的商家登录权限？`,
      `${label}商家账号`,
      { confirmButtonText: label, cancelButtonText: '取消', type: next === 'DISABLED' ? 'warning' : 'success' },
    )
  } catch {
    return
  }
  await updateMerchantAccountStatus(row.id, next)
  ElMessage.success(`已${label}`)
  await Promise.all([load(), loadStats()])
}

onMounted(async () => {
  await Promise.all([load(), loadStats()])
})
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Accounts</span>
        <h1 class="page-title">商家账号</h1>
      </div>
      <div class="page-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索商家名称或联系人"
          clearable
          style="width: 230px"
          @keyup.enter="page.pageNum = 1; load()"
          @clear="page.pageNum = 1; load()"
        />
        <el-button @click="load">刷新</el-button>
      </div>
    </header>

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
      <span class="toolbar-hint">禁用只影响商家登录态，不删除店铺与商品</span>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <el-table-column label="商家" min-width="220">
          <template #default="{ row }">
            <div class="cell-stack">
              <span class="strong">{{ row.merchantName }}</span>
              <span class="mono meta">{{ row.merchantNo }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="联系人" min-width="160">
          <template #default="{ row }">
            <div class="cell-stack">
              <span>{{ row.contactName }}</span>
              <span class="mono meta">{{ row.contactPhone }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="店铺" min-width="150">
          <template #default="{ row }">
            <span :class="row.storeName ? '' : 'muted'">{{ row.storeName ?? '未开店' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="开通时间" width="160" align="center">
          <template #default="{ row }"><span class="mono muted nowrap">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === 'APPROVED' ? 'normal' : 'disabled'">
              <span class="dot" />{{ ACCOUNT_STATUS[row.status] ?? row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="操作" width="110" align="center">
          <template #default="{ row }">
            <el-button
              link
              :type="row.status === 'APPROVED' ? 'danger' : 'primary'"
              :disabled="row.status !== 'APPROVED' && row.status !== 'DISABLED'"
              @click="toggle(row)"
            >
              {{ row.status === 'APPROVED' ? '禁用' : '启用' }}
            </el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有匹配的商家账号" :image-size="80" />
        </template>
      </el-table>

      <div v-if="page.total > 0" class="pager">
        <el-pagination
          v-model:current-page="page.pageNum"
          v-model:page-size="page.pageSize"
          :total="page.total"
          :page-sizes="[10, 20, 50]"
          layout="total, sizes, prev, pager, next"
          @current-change="load"
          @size-change="page.pageNum = 1; load()"
        />
      </div>
    </div>
  </div>
</template>

<style scoped>
.cell-stack {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.strong {
  font-weight: 600;
  color: var(--fg);
}

.meta {
  font-size: 11px;
  color: var(--meta);
}
</style>
