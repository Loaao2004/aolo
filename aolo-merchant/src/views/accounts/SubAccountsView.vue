<template>
  <div class="page">
    <div class="page-head">
      <div>
        <p class="eyebrow">TEAM</p>
        <h1>子账号</h1>
        <p class="page-sub">给店铺同事分配登录账号，管理员可启停与重置密码。</p>
      </div>
      <el-button v-if="canManage" type="primary" @click="openCreate">新增子账号</el-button>
    </div>

    <div v-if="!canManage" class="card denied">
      <el-icon :size="28"><Lock /></el-icon>
      <h2>没有子账号管理权限</h2>
      <p>当前账号角色为「{{ roleLabel(auth.user?.roleKey || '') }}」，仅商家管理员可管理子账号。</p>
    </div>

    <template v-else>
      <div class="chips">
        <button v-for="c in chips" :key="c.key" class="chip" :class="{ on: filter === c.key }" @click="filter = c.key">
          {{ c.label }}<span class="chip-count">{{ c.count() }}</span>
        </button>
      </div>

      <div class="card matrix-card">
        <div class="matrix-head">
          <div>
            <h2>角色权限矩阵</h2>
            <p class="page-sub">权限由后端按接口校验，以下为当前三档角色的能力边界。</p>
          </div>
        </div>
        <div class="matrix">
          <div class="matrix-row matrix-title">
            <span>能力</span>
            <span>管理员</span>
            <span>经理</span>
            <span>员工</span>
          </div>
          <div v-for="m in PERMISSION_MATRIX" :key="m.key" class="matrix-row">
            <span class="matrix-perm">{{ m.label }}<i>{{ m.key }}</i></span>
            <span v-for="(ok, i) in m.roles" :key="i" class="matrix-cell" :class="{ on: ok }">{{ ok ? '✓' : '—' }}</span>
          </div>
        </div>
      </div>

      <div class="card table-card">
        <el-table :data="rows" v-loading="loading" class="w-full">
          <el-table-column label="登录账号" min-width="200">
            <template #default="{ row }">
              <div class="user-cell">
                <span class="avatar">{{ row.username.slice(0, 1).toUpperCase() }}</span>
                <div>
                  <div class="uname">{{ row.username }}</div>
                  <div class="usub">创建于 {{ formatDate(row.createTime) }}</div>
                </div>
              </div>
            </template>
          </el-table-column>
          <el-table-column label="角色" width="150">
            <template #default="{ row }">
              <span class="status-pill" :class="row.roleKey === 'MERCHANT_ADMIN' ? 'warn' : 'ok'">
                {{ roleLabel(row.roleKey) }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="状态" width="120">
            <template #default="{ row }">
              <span class="status-pill" :class="row.status === 'NORMAL' ? 'ok' : 'bad'">
                {{ SUB_ACCOUNT_STATUS[row.status] || row.status }}
              </span>
            </template>
          </el-table-column>
          <el-table-column label="操作" width="200" fixed="right">
            <template #default="{ row }">
              <template v-if="row.roleKey !== 'MERCHANT_ADMIN'">
                <el-button link type="primary" @click="resetPwd(row)">重置密码</el-button>
                <el-button link :type="row.status === 'NORMAL' ? 'danger' : 'primary'" @click="toggle(row)">
                  {{ row.status === 'NORMAL' ? '禁用' : '启用' }}
                </el-button>
              </template>
              <span v-else class="meta">管理员账号</span>
            </template>
          </el-table-column>
        </el-table>
        <div class="pager">
          <span class="meta">共 {{ total }} 个账号</span>
          <el-pagination v-model:current-page="pageNum" :page-size="pageSize" layout="prev, pager, next" :total="total" @current-change="load" />
        </div>
      </div>
    </template>

    <el-dialog v-model="create.open" title="新增子账号" width="440px" @closed="resetCreate">
      <el-form label-position="top">
        <el-form-item label="登录账号">
          <el-input v-model="create.username" placeholder="4-64 位，字母/数字" maxlength="64" />
        </el-form-item>
        <el-form-item label="初始密码">
          <el-input v-model="create.password" type="password" show-password placeholder="6-32 位" maxlength="32" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="create.roleKey" class="w-full">
            <el-option label="商家经理" value="MERCHANT_MANAGER" />
            <el-option label="商家员工" value="MERCHANT_STAFF" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="create.open = false">取消</el-button>
        <el-button type="primary" :loading="create.saving" @click="submitCreate">创建账号</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="reset.open" title="重置密码" width="420px" @closed="reset.id = 0">
      <p class="dialog-tip">账号：{{ reset.username }}。重置后该账号会被强制下线。</p>
      <el-input v-model="reset.password" type="password" show-password placeholder="新密码，6-32 位" maxlength="32" />
      <template #footer>
        <el-button @click="reset.open = false">取消</el-button>
        <el-button type="primary" :loading="reset.saving" @click="submitReset">确认重置</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { Lock } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'
import { formatDate } from '@/utils/format'
import {
  createSubAccount,
  listSubAccounts,
  resetSubAccountPassword,
  roleLabel,
  SUB_ACCOUNT_STATUS,
  updateSubAccountStatus,
  type SubAccount,
} from '@/api/sub-accounts'

const auth = useAuthStore()
const canManage = computed(() => auth.has('merchant:sub-account:manage'))

const PERMISSION_MATRIX: Array<{ key: string; label: string; roles: boolean[] }> = [
  { key: 'merchant:store:manage', label: '店铺创建/修改', roles: [true, false, false] },
  { key: 'merchant:sub-account:manage', label: '子账号管理', roles: [true, false, false] },
  { key: 'merchant:product:write', label: '商品创建/编辑/上下架', roles: [true, true, false] },
  { key: 'merchant:file:upload', label: '文件上传', roles: [true, true, false] },
  { key: 'merchant:order:ship', label: '订单发货', roles: [true, true, true] },
  { key: 'merchant:after-sale:handle', label: '售后处理', roles: [true, true, false] },
  { key: 'merchant:review:reply', label: '评价回复', roles: [true, true, false] },
]
const loading = ref(false)
const allRows = ref<SubAccount[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 20
const filter = ref<'ALL' | 'NORMAL' | 'DISABLED'>('ALL')
const rows = computed(() => (filter.value === 'ALL' ? allRows.value : allRows.value.filter(r => r.status === filter.value)))

const chips = [
  { key: 'ALL' as const, label: '全部', count: () => allRows.value.length },
  { key: 'NORMAL' as const, label: '已启用', count: () => allRows.value.filter(r => r.status === 'NORMAL').length },
  { key: 'DISABLED' as const, label: '已禁用', count: () => allRows.value.filter(r => r.status === 'DISABLED').length },
]

const create = reactive({ open: false, username: '', password: '', roleKey: 'MERCHANT_STAFF', saving: false })
const reset = reactive({ open: false, id: 0, username: '', password: '', saving: false })

async function load() {
  loading.value = true
  try {
    const res = await listSubAccounts(pageNum.value, pageSize)
    allRows.value = res.list
    total.value = res.total
  } finally {
    loading.value = false
  }
}

function openCreate() {
  create.open = true
}

function resetCreate() {
  create.username = ''
  create.password = ''
  create.roleKey = 'MERCHANT_STAFF'
  create.saving = false
}

async function submitCreate() {
  if (!/^[A-Za-z0-9]{4,64}$/.test(create.username)) return ElMessage.warning('账号需为 4-64 位字母或数字')
  if (create.password.length < 6) return ElMessage.warning('密码至少 6 位')
  create.saving = true
  try {
    await createSubAccount({ username: create.username, password: create.password, roleKey: create.roleKey })
    ElMessage.success('子账号已创建')
    create.open = false
    pageNum.value = 1
    await load()
  } finally {
    create.saving = false
  }
}

async function toggle(row: SubAccount) {
  const next = row.status === 'NORMAL' ? 'DISABLED' : 'NORMAL'
  if (next === 'DISABLED') {
    await ElMessageBox.confirm(`禁用后「${row.username}」会被强制下线，确认禁用？`, '禁用子账号', { type: 'warning' })
  }
  await updateSubAccountStatus(row.id, next)
  ElMessage.success(next === 'DISABLED' ? '已禁用并踢下线' : '已启用')
  await load()
}

function resetPwd(row: SubAccount) {
  reset.id = row.id
  reset.username = row.username
  reset.password = ''
  reset.open = true
}

async function submitReset() {
  if (reset.password.length < 6) return ElMessage.warning('密码至少 6 位')
  reset.saving = true
  try {
    await resetSubAccountPassword(reset.id, reset.password)
    ElMessage.success('密码已重置，该账号需重新登录')
    reset.open = false
  } finally {
    reset.saving = false
  }
}

onMounted(async () => {
  if (!auth.user) {
    try { await auth.loadProfile() } catch { /* ignore */ }
  }
  if (canManage.value) await load()
})

</script>

<style scoped>
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 16px; margin-bottom: 22px; }
.eyebrow { font-size: 11px; letter-spacing: .16em; color: var(--accent); margin: 0 0 6px; font-weight: 700; }
h1 { margin: 0; font-size: 26px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; }
.chips { display: flex; gap: 8px; margin-bottom: 16px; }
.chip { border: 1px solid var(--border); background: var(--surface); color: var(--muted); border-radius: 999px; padding: 7px 14px; font-size: 12.5px; cursor: pointer; display: inline-flex; gap: 6px; align-items: center; }
.chip.on { background: var(--accent); border-color: var(--accent); color: #fff; }
.chip-count { opacity: .75; font-family: ui-monospace, monospace; font-size: 11px; }
.card { background: var(--surface); border: 1px solid var(--border); border-radius: 16px; }
.table-card { overflow: hidden; }
.user-cell { display: flex; align-items: center; gap: 10px; }
.avatar { width: 32px; height: 32px; border-radius: 10px; background: var(--accent-soft); color: var(--accent); display: grid; place-items: center; font-weight: 700; font-size: 13px; }
.uname { font-size: 13.5px; color: var(--fg); font-weight: 600; }
.usub { font-size: 11.5px; color: var(--meta); margin-top: 2px; }
.meta { color: var(--meta); font-size: 12px; }
.pager { display: flex; justify-content: space-between; align-items: center; padding: 12px 18px; border-top: 1px solid var(--border); }
.denied { padding: 64px 24px; text-align: center; color: var(--muted); }
.denied h2 { margin: 14px 0 6px; color: var(--fg); font-size: 18px; }
.dialog-tip { color: var(--muted); font-size: 12.5px; margin: 0 0 12px; }
.w-full { width: 100%; }
.matrix-card { padding: 18px 20px; margin-bottom: 16px; }
.matrix-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.matrix-head h2 { margin: 0; font-size: 16px; }
.matrix { margin-top: 14px; border: 1px solid var(--border); border-radius: 12px; overflow: hidden; }
.matrix-row { display: grid; grid-template-columns: 1fr 90px 90px 90px; align-items: center; padding: 9px 14px; border-bottom: 1px solid var(--border); font-size: 12.5px; }
.matrix-row:last-child { border-bottom: none; }
.matrix-title { background: #faf7f4; color: var(--muted); font-weight: 600; font-size: 11.5px; letter-spacing: .04em; }
.matrix-perm i { display: block; font-style: normal; font-size: 10.5px; color: var(--meta); font-family: ui-monospace, monospace; margin-top: 1px; }
.matrix-cell { text-align: center; color: var(--meta); }
.matrix-cell.on { color: var(--green); font-weight: 700; }

@media (max-width: 900px) {
  .matrix-card { padding: 16px 12px; }
  .matrix-row { grid-template-columns: 1fr 50px 50px 50px; padding: 8px 10px; }
  .matrix-title { font-size: 11px; }
  .matrix-perm i { font-size: 10px; }
}
</style>
