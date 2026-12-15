<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import {
  createSubAccount,
  listSubAccounts,
  resetSubAccountPassword,
  roleLabel,
  SUB_ACCOUNT_STATUS,
  updateSubAccountStatus,
  type SubAccount,
} from '@/api/sub-accounts'
import MIcon from '@/components/MIcon.vue'

const auth = useAuthStore()
const canManage = computed(() => auth.has('merchant:sub-account:manage'))

const ROLES = [
  { key: 'MERCHANT_ADMIN', label: '商家管理员', desc: '店铺唯一负责人，拥有全部 8 项权限，含子账号管理与提现。', icon: 'shield', scope: ['商品与库存', '订单与发货', '售后与退款', '评价回复', '店铺设置', '子账号管理', '资金查看', '提现申请'] },
  { key: 'MERCHANT_MANAGER', label: '商家经理', desc: '负责日常经营全流程，可改价与上下架；不含子账号管理，可查看资金但不可提现。', icon: 'sliders', scope: ['商品与库存', '订单与发货', '售后与退款', '评价回复', '资金查看'] },
  { key: 'MERCHANT_STAFF', label: '商家员工', desc: '只做履约与客服，不可改价、不可下架；可查看资金与结算，不可提现。', icon: 'message-circle', scope: ['订单发货', '售后处理', '评价回复', '资金查看'] },
]

const loading = ref(false)
const allRows = ref<SubAccount[]>([])
const total = ref(0)
const pageNum = ref(1)
const pageSize = 20

const create = reactive({ open: false, username: '', password: '', roleKey: 'MERCHANT_STAFF', saving: false })
const reset = reactive({ open: false, id: 0, username: '', password: '', saving: false })

const currentRoleKey = computed(() => auth.user?.roleKey || '')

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
  create.username = ''
  create.password = ''
  create.roleKey = 'MERCHANT_STAFF'
  create.open = true
}

async function submitCreate() {
  if (!/^[A-Za-z0-9]{4,64}$/.test(create.username)) { ElMessage.warning('账号需为 4-64 位字母或数字'); return }
  if (create.password.length < 6) { ElMessage.warning('密码至少 6 位'); return }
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
    await ElMessageBox.confirm(`禁用后「${row.username}」会被强制下线，确认禁用？`, '禁用子账号', { type: 'warning' }).catch(() => Promise.reject())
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
  if (reset.password.length < 6) { ElMessage.warning('密码至少 6 位'); return }
  reset.saving = true
  try {
    await resetSubAccountPassword(reset.id, reset.password)
    ElMessage.success('密码已重置，该账号需重新登录')
    reset.open = false
  } finally {
    reset.saving = false
  }
}

function created(row: SubAccount) {
  return (row.createTime || '').slice(0, 16).replace('T', ' ')
}

onMounted(async () => {
  if (!auth.user) {
    try { await auth.loadProfile() } catch { /* ignore */ }
  }
  if (canManage.value) await load()
})
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">子账号</h1>
      <p class="page-desc">为客服与运营分配独立账号，按角色控制可见菜单与操作权限。密码遗失时由管理员重置。</p>
    </div>
    <div class="page-head-actions">
      <button v-if="canManage" class="btn btn-primary" type="button" @click="openCreate">
        <MIcon name="plus" />新增子账号
      </button>
    </div>
  </div>

  <div v-if="!canManage" class="card" style="padding: 48px 20px; text-align: center">
    <div class="empty">
      <MIcon name="shield" />
      <b>没有子账号管理权限</b>
      <p>当前角色为「{{ roleLabel(auth.user?.roleKey || '') }}」，仅商家管理员可管理子账号。</p>
    </div>
  </div>

  <template v-else>
    <section class="card">
      <div class="card-head">
        <h2 class="card-title">账号列表 <span>共 {{ total }} 个账号</span></h2>
        <span class="tag">当前账号 {{ roleLabel(currentRoleKey) }}</span>
      </div>

      <div class="table-wrap">
        <table class="data" aria-label="子账号列表">
          <thead>
            <tr>
              <th>用户名</th>
              <th>角色</th>
              <th>状态</th>
              <th>创建时间</th>
              <th>操作</th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in allRows" :key="row.id">
              <td>
                <div class="buyer-cell">
                  <b>{{ row.username }}<span v-if="row.merchantName" class="account-me">{{ row.merchantName }}</span></b>
                  <span>商家 #{{ row.merchantId }}</span>
                </div>
              </td>
              <td>
                <span class="tag" :class="row.roleKey === 'MERCHANT_ADMIN' ? 'primary' : row.roleKey === 'MERCHANT_MANAGER' ? 'gold' : ''">{{ roleLabel(row.roleKey) }}</span>
              </td>
              <td>
                <span class="pill" :class="row.status === 'NORMAL' ? 'success' : 'gray'">{{ SUB_ACCOUNT_STATUS[row.status] || row.status }}</span>
              </td>
              <td class="login-cell">{{ created(row) }}</td>
              <td>
                <div class="row-actions">
                  <button class="link-btn sep" type="button" @click="resetPwd(row)">重置密码</button>
                  <span v-if="row.roleKey === 'MERCHANT_ADMIN'" class="link-btn muted" aria-disabled="true" data-tip="管理员账号不可禁用">禁用</span>
                  <button v-else-if="row.status === 'NORMAL'" class="link-btn" type="button" @click="toggle(row)">禁用</button>
                  <button v-else class="link-btn" type="button" @click="toggle(row)">启用</button>
                </div>
              </td>
            </tr>
            <tr v-if="!allRows.length">
              <td colspan="5">
                <div class="empty">
                  <MIcon name="users" />
                  <b>还没有子账号</b>
                  <p>为同事创建独立账号，便于追责与离职回收</p>
                </div>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div class="card-foot">
        <span>账号创建后不可删除，只能禁用；被禁用账号立即失去登录权限</span>
      </div>
    </section>

    <section class="card" style="margin-top: 16px" aria-labelledby="roles-title">
      <div class="card-head">
        <h2 class="card-title" id="roles-title">角色说明 <span>角色由平台预置，不可自定义</span></h2>
        <span class="card-link">权限细则<MIcon name="arrow-right" /></span>
      </div>
      <div class="card-body">
        <div class="role-grid">
          <div v-for="r in ROLES" :key="r.key" class="role-card" :class="{ 'is-current': r.key === currentRoleKey }">
            <h4><MIcon :name="r.icon" />{{ r.label }}</h4>
            <p>{{ r.desc }}</p>
            <div class="scope-list">
              <span v-for="s in r.scope" :key="s" class="scope">{{ s }}</span>
            </div>
          </div>
        </div>

        <div class="notice-inline" style="margin-top: 14px">
          <MIcon name="info" />
          子账号与主账号共用同一店铺数据；建议为每位员工单独开号，便于追责与离职回收。
        </div>
      </div>
    </section>
  </template>

  <el-dialog v-model="create.open" title="新增子账号" width="440px">
    <div class="dialog-form">
      <label class="field">
        <span>登录账号</span>
        <input v-model="create.username" class="input" type="text" maxlength="64" placeholder="4-64 位，字母/数字" />
      </label>
      <label class="field">
        <span>初始密码</span>
        <input v-model="create.password" class="input" type="password" maxlength="32" placeholder="6-32 位" />
      </label>
      <label class="field">
        <span>角色</span>
        <el-select v-model="create.roleKey" style="width: 100%">
          <el-option label="商家经理" value="MERCHANT_MANAGER" />
          <el-option label="商家员工" value="MERCHANT_STAFF" />
        </el-select>
      </label>
    </div>
    <template #footer>
      <button class="btn btn-outline" type="button" @click="create.open = false">取消</button>
      <button class="btn btn-primary" type="button" :disabled="create.saving" @click="submitCreate">{{ create.saving ? '创建中…' : '创建账号' }}</button>
    </template>
  </el-dialog>

  <el-dialog v-model="reset.open" title="重置密码" width="420px">
    <p class="sub" style="margin-bottom: 10px">账号：{{ reset.username }}。重置后该账号会被强制下线。</p>
    <input v-model="reset.password" class="input" type="password" maxlength="32" placeholder="新密码，6-32 位" />
    <template #footer>
      <button class="btn btn-outline" type="button" @click="reset.open = false">取消</button>
      <button class="btn btn-primary" type="button" :disabled="reset.saving" @click="submitReset">{{ reset.saving ? '提交中…' : '确认重置' }}</button>
    </template>
  </el-dialog>
</template>

<style scoped>
.dialog-form { display: flex; flex-direction: column; gap: 12px; }
.dialog-form .field { display: flex; flex-direction: column; gap: 6px; font-size: 12.5px; color: var(--sub); }
.dialog-form .input { height: 38px; }
</style>
