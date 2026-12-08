<template>
  <div class="page">
    <div class="page-head">
      <div>
        <p class="eyebrow">GOVERNANCE</p>
        <h1>处罚记录</h1>
        <p class="page-sub">平台针对违规经营发起的警告、暂停营业与封禁记录。暂停/封禁到期或被撤销后自动解除。</p>
      </div>
    </div>

    <div class="callout" v-if="activeCount > 0">
      <el-icon :size="18"><Warning /></el-icon>
      <span>当前有 {{ activeCount }} 条处罚生效中，请及时登录商家中心查看处理。</span>
    </div>

    <div class="chips">
      <button v-for="c in chips" :key="c.key" class="chip" :class="{ on: status === c.key }" @click="pick(c.key)">
        {{ c.label }}<span class="chip-count">{{ counts[c.key] }}</span>
      </button>
    </div>

    <div class="card table-card">
      <el-table :data="rows" v-loading="loading" class="w-full">
        <el-table-column label="类型" width="130">
          <template #default="{ row }">
            <span class="status-pill" :class="typeTone(row.penaltyType)">{{ penaltyTypeLabel(row.penaltyType) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="处罚原因" min-width="260">
          <template #default="{ row }"><span class="reason">{{ row.reason }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="110">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === 'ACTIVE' ? 'bad' : 'ok'">{{ PENALTY_STATUS[row.status] ?? row.status }}</span>
          </template>
        </el-table-column>
        <el-table-column label="生效区间" width="240">
          <template #default="{ row }">
            <span class="meta mono">
              {{ formatDateTime(row.startTime || row.createTime) }}
              <template v-if="row.endTime"> → {{ formatDateTime(row.endTime) }}</template>
              <template v-else> 起长期有效</template>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="处理人" width="120">
          <template #default="{ row }"><span class="meta">{{ row.operatorName || '平台' }}</span></template>
        </el-table-column>
        <el-table-column label="撤销时间" width="170">
          <template #default="{ row }">
            <span class="meta mono">{{ row.revokeTime ? formatDateTime(row.revokeTime) : '—' }}</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无处罚记录，保持合规经营" :image-size="80" />
        </template>
      </el-table>
      <div class="pager" v-if="total > 0">
        <span class="meta">共 {{ total }} 条</span>
        <el-pagination v-model:current-page="pageNum" :page-size="pageSize" layout="prev, pager, next" :total="total" @current-change="load" />
      </div>
    </div>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Warning } from '@element-plus/icons-vue'
import { formatDateTime } from '@/utils/format'
import {
  listMerchantPenalties,
  PENALTY_STATUS,
  penaltyTypeLabel,
  type MerchantPenalty,
} from '@/api/penalties'

const status = ref('')
const loading = ref(false)
const rows = ref<MerchantPenalty[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 10

const chips = [
  { key: '', label: '全部' },
  { key: 'ACTIVE', label: '生效中' },
  { key: 'REVOKED', label: '已撤销' },
  { key: 'EXPIRED', label: '已过期' },
]

const counts = computed<Record<string, number>>(() => {
  const base: Record<string, number> = { '': total.value, ACTIVE: 0, REVOKED: 0, EXPIRED: 0 }
  rows.value.forEach((row) => {
    base[row.status] = (base[row.status] ?? 0) + 1
  })
  return base
})

const activeCount = computed(() => rows.value.filter((row) => row.status === 'ACTIVE').length)

function typeTone(type: string) {
  return type === 'WARNING' ? 'warn' : 'bad'
}

async function load() {
  loading.value = true
  try {
    const result = await listMerchantPenalties({
      status: status.value || undefined,
      pageNum: pageNum.value,
      pageSize,
    })
    rows.value = result.list
    total.value = result.total
  } finally {
    loading.value = false
  }
}

function pick(key: string) {
  status.value = key
  pageNum.value = 1
  load()
}

onMounted(load)
</script>

<style scoped>
.callout {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 16px;
  padding: 12px 16px;
  border: 1px solid #f0c7c2;
  border-radius: 10px;
  background: #fdf0ee;
  color: var(--danger, #c0392b);
  font-size: 13px;
}

.reason {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 13px;
  color: var(--fg);
}
</style>
