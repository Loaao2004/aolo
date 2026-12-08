<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import {
  createPenalty,
  listPenalties,
  PENALTY_STATUS,
  PENALTY_TYPE,
  revokePenalty,
  type MerchantPenalty,
} from '@/api/governance'
import { listMerchantAccounts } from '@/api/accounts'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const rows = ref<MerchantPenalty[]>([])
const merchants = ref<Array<{ id: number; merchantName: string }>>([])
const status = ref('')
const keyword = ref('')
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })

const create = reactive({
  open: false,
  saving: false,
  merchantId: undefined as number | undefined,
  penaltyType: 'WARNING' as 'WARNING' | 'SUSPEND' | 'BAN',
  reason: '',
  endTime: '',
})

const revoke = reactive({ open: false, saving: false, row: null as MerchantPenalty | null, reason: '' })

const typeTone = (type: string) => (type === 'WARNING' ? 'pending' : type === 'SUSPEND' ? 'rejected' : 'bad')

async function load() {
  loading.value = true
  try {
    const result = await listPenalties({
      status: status.value || undefined,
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

function search() {
  page.pageNum = 1
  load()
}

async function openCreate() {
  Object.assign(create, { open: true, saving: false, merchantId: undefined, penaltyType: 'WARNING', reason: '', endTime: '' })
  if (!merchants.value.length) {
    const result = await listMerchantAccounts({ pageNum: 1, pageSize: 200 })
    merchants.value = result.list.map((m) => ({ id: m.id, merchantName: m.merchantName }))
  }
}

async function submitCreate() {
  if (!create.merchantId) {
    ElMessage.warning('请选择被处罚商家')
    return
  }
  if (!create.reason.trim()) {
    ElMessage.warning('请填写处罚原因')
    return
  }
  if (create.penaltyType !== 'WARNING' && !create.endTime) {
    ElMessage.warning('暂停/封禁需要选择结束时间')
    return
  }
  create.saving = true
  try {
    await createPenalty(create.merchantId, {
      penaltyType: create.penaltyType,
      reason: create.reason.trim(),
      endTime: create.penaltyType === 'WARNING' ? null : create.endTime.replace(' ', 'T'),
    })
    ElMessage.success('处罚已生效')
    create.open = false
    await load()
  } finally {
    create.saving = false
  }
}

function openRevoke(row: MerchantPenalty) {
  Object.assign(revoke, { open: true, saving: false, row, reason: '' })
}

async function submitRevoke() {
  if (!revoke.row) return
  if (!revoke.reason.trim()) {
    ElMessage.warning('请填写撤销原因')
    return
  }
  revoke.saving = true
  try {
    await revokePenalty(revoke.row.id, revoke.reason.trim())
    ElMessage.success('处罚已撤销')
    revoke.open = false
    await load()
  } finally {
    revoke.saving = false
  }
}

onMounted(load)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Governance</span>
        <h1 class="page-title">违规处罚</h1>
        <p class="page-sub">对违规商家发起警告、暂停营业或封禁；暂停/封禁会将商家置为禁用，撤销最后一条生效处罚后自动恢复。</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">新增处罚</el-button>
      </div>
    </header>

    <div class="toolbar-row">
      <div class="chip-row">
        <button class="f-chip" :class="{ 'is-active': !status }" @click="status = ''; search()">全部</button>
        <button class="f-chip" :class="{ 'is-active': status === 'ACTIVE' }" @click="status = 'ACTIVE'; search()">生效中</button>
        <button class="f-chip" :class="{ 'is-active': status === 'REVOKED' }" @click="status = 'REVOKED'; search()">已撤销</button>
      </div>
      <div class="toolbar-actions">
        <el-input
          v-model="keyword"
          placeholder="商家名称 / 处罚原因"
          clearable
          style="width: 220px"
          @keyup.enter="search"
          @clear="search"
        />
        <el-button @click="search">查询</el-button>
      </div>
    </div>

    <div class="table-card">
      <el-table v-loading="loading" :data="rows" row-key="id">
        <el-table-column label="商家" min-width="180">
          <template #default="{ row }">
            <div class="cell-stack">
              <span class="strong">{{ row.merchantName || `商家 #${row.merchantId}` }}</span>
              <span class="mono meta">ID {{ row.merchantId }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="120" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="typeTone(row.penaltyType)">{{ PENALTY_TYPE[row.penaltyType] ?? row.penaltyType }}</span>
          </template>
        </el-table-column>
        <el-table-column label="原因" min-width="240">
          <template #default="{ row }"><span class="muted">{{ row.reason }}</span></template>
        </el-table-column>
        <el-table-column label="状态" width="110" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === 'ACTIVE' ? 'rejected' : 'disabled'">
              {{ PENALTY_STATUS[row.status] ?? row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="生效区间" width="230" align="center">
          <template #default="{ row }">
            <span class="mono muted">
              {{ formatDateTime(row.startTime || row.createTime) }}
              <template v-if="row.endTime"> → {{ formatDateTime(row.endTime) }}</template>
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170" align="center">
          <template #default="{ row }"><span class="mono muted">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="120" align="center" fixed="right">
          <template #default="{ row }">
            <el-button v-if="row.status === 'ACTIVE'" link type="primary" @click="openRevoke(row)">撤销</el-button>
            <span v-else class="meta">—</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无处罚记录" :image-size="80" />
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

    <el-dialog v-model="create.open" title="新增处罚" width="520px">
      <el-form label-position="top">
        <el-form-item label="商家">
          <el-select v-model="create.merchantId" filterable placeholder="选择商家" class="w-full">
            <el-option v-for="m in merchants" :key="m.id" :label="`${m.merchantName}（#${m.id}）`" :value="m.id" />
          </el-select>
        </el-form-item>
        <el-form-item label="处罚类型">
          <el-radio-group v-model="create.penaltyType">
            <el-radio-button value="WARNING">警告</el-radio-button>
            <el-radio-button value="SUSPEND">暂停营业</el-radio-button>
            <el-radio-button value="BAN">封禁</el-radio-button>
          </el-radio-group>
        </el-form-item>
        <el-form-item v-if="create.penaltyType !== 'WARNING'" label="结束时间">
          <el-date-picker v-model="create.endTime" type="datetime" value-format="YYYY-MM-DD HH:mm:ss" class="w-full" />
        </el-form-item>
        <el-form-item label="处罚原因">
          <el-input v-model="create.reason" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="会展示给商家" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="create.open = false">取消</el-button>
        <el-button type="primary" :loading="create.saving" @click="submitCreate">确认处罚</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="revoke.open" title="撤销处罚" width="460px">
      <p class="dialog-tip">撤销「{{ revoke.row?.merchantName || `商家 #${revoke.row?.merchantId}` }}」的{{ PENALTY_TYPE[revoke.row?.penaltyType ?? ''] ?? revoke.row?.penaltyType }}处罚。</p>
      <el-input v-model="revoke.reason" type="textarea" :rows="3" maxlength="200" show-word-limit placeholder="撤销原因" />
      <template #footer>
        <el-button @click="revoke.open = false">取消</el-button>
        <el-button type="primary" :loading="revoke.saving" @click="submitRevoke">确认撤销</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-sub {
  margin: 6px 0 0;
  color: var(--muted);
  font-size: 13px;
}

.toolbar-actions {
  display: flex;
  gap: 8px;
}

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

.dialog-tip {
  margin: 0 0 12px;
  font-size: 13px;
  color: var(--muted);
}
</style>
