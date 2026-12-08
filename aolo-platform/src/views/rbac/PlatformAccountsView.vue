<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  ACCOUNT_STATUS,
  createAccount,
  listAccounts,
  listRoles,
  resetAccountPassword,
  updateAccountRole,
  updateAccountStatus,
  type PlatformAccount,
  type PlatformRole,
} from '@/api/rbac'
import { useAuthStore } from '@/stores/auth'
import { formatDateTime } from '@/utils/format'

const auth = useAuthStore()

const loading = ref(false)
const rows = ref<PlatformAccount[]>([])
const roles = ref<PlatformRole[]>([])
const keyword = ref('')
const status = ref('')
const page = reactive({ pageNum: 1, pageSize: 10, total: 0 })

const create = reactive({ open: false, saving: false, username: '', password: '', roleKey: 'PLATFORM_ADMIN' })
const roleDialog = reactive({ open: false, saving: false, row: null as PlatformAccount | null, roleKey: '' })
const pwd = reactive({ open: false, saving: false, row: null as PlatformAccount | null, password: '' })

const roleLabel = (key: string) => roles.value.find((role) => role.roleKey === key)?.roleName ?? key

async function load() {
  loading.value = true
  try {
    const result = await listAccounts({
      keyword: keyword.value.trim() || undefined,
      status: status.value || undefined,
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

function openCreate() {
  Object.assign(create, { open: true, saving: false, username: '', password: '', roleKey: 'PLATFORM_ADMIN' })
}

async function submitCreate() {
  if (!/^[A-Za-z0-9_]{4,32}$/.test(create.username.trim())) {
    ElMessage.warning('登录账号需为 4-32 位字母/数字/下划线')
    return
  }
  if (create.password.length < 6) {
    ElMessage.warning('初始密码至少 6 位')
    return
  }
  create.saving = true
  try {
    await createAccount({ username: create.username.trim(), password: create.password, roleKey: create.roleKey })
    ElMessage.success('平台账号已创建')
    create.open = false
    await load()
  } finally {
    create.saving = false
  }
}

function openRole(row: PlatformAccount) {
  Object.assign(roleDialog, { open: true, saving: false, row, roleKey: row.roleKey })
}

async function submitRole() {
  if (!roleDialog.row) return
  roleDialog.saving = true
  try {
    await updateAccountRole(roleDialog.row.id, roleDialog.roleKey)
    ElMessage.success('角色已调整，该账号下次登录生效')
    roleDialog.open = false
    await load()
  } finally {
    roleDialog.saving = false
  }
}

function openPassword(row: PlatformAccount) {
  Object.assign(pwd, { open: true, saving: false, row, password: '' })
}

async function submitPassword() {
  if (!pwd.row) return
  if (pwd.password.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  pwd.saving = true
  try {
    await resetAccountPassword(pwd.row.id, pwd.password)
    ElMessage.success('密码已重置，该账号会被强制下线')
    pwd.open = false
  } finally {
    pwd.saving = false
  }
}

async function toggle(row: PlatformAccount) {
  if (row.id === auth.user?.id) {
    ElMessage.warning('不能操作当前登录账号')
    return
  }
  const next = row.status === 'NORMAL' ? 'DISABLED' : 'NORMAL'
  const label = next === 'NORMAL' ? '启用' : '禁用'
  try {
    await ElMessageBox.confirm(
      next === 'DISABLED'
        ? `禁用「${row.username}」后该账号立即被踢下线，且无法登录。确定禁用？`
        : `确定恢复「${row.username}」的登录权限？`,
      `${label}平台账号`,
      { confirmButtonText: label, cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  await updateAccountStatus(row.id, next)
  ElMessage.success(`已${label}`)
  await load()
}

onMounted(async () => {
  roles.value = await listRoles().catch(() => [])
  await load()
})
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Accounts</span>
        <h1 class="page-title">平台账号</h1>
        <p class="page-sub">平台员工的登录账号与角色分配，禁用或换角色会立即踢下线。</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">新增账号</el-button>
      </div>
    </header>

    <div class="toolbar-row">
      <div class="chip-row">
        <button class="f-chip" :class="{ 'is-active': !status }" @click="status = ''; search()">全部</button>
        <button class="f-chip" :class="{ 'is-active': status === 'NORMAL' }" @click="status = 'NORMAL'; search()">已启用</button>
        <button class="f-chip" :class="{ 'is-active': status === 'DISABLED' }" @click="status = 'DISABLED'; search()">已禁用</button>
      </div>
      <div class="toolbar-actions">
        <el-input
          v-model="keyword"
          placeholder="搜索登录账号"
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
        <el-table-column label="登录账号" min-width="220">
          <template #default="{ row }">
            <div class="cell-stack">
              <span class="strong">{{ row.username }}</span>
              <span class="mono meta">ID {{ row.id }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="角色" min-width="160">
          <template #default="{ row }">
            <div class="cell-stack">
              <span>{{ row.roleName || roleLabel(row.roleKey) }}</span>
              <span class="mono meta">{{ row.roleKey }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="120" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === 'NORMAL' ? 'normal' : 'disabled'">
              <span class="dot" />{{ ACCOUNT_STATUS[row.status] ?? row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="180" align="center">
          <template #default="{ row }"><span class="mono muted">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="260" align="center" fixed="right">
          <template #default="{ row }">
            <template v-if="row.id !== auth.user?.id">
              <el-button link type="primary" @click="openRole(row)">换角色</el-button>
              <el-button link type="primary" @click="openPassword(row)">重置密码</el-button>
              <el-button link :type="row.status === 'NORMAL' ? 'danger' : 'primary'" @click="toggle(row)">
                {{ row.status === 'NORMAL' ? '禁用' : '启用' }}
              </el-button>
            </template>
            <span v-else class="meta">当前账号</span>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="没有匹配的平台账号" :image-size="80" />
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

    <el-dialog v-model="create.open" title="新增平台账号" width="440px">
      <el-form label-position="top">
        <el-form-item label="登录账号">
          <el-input v-model="create.username" placeholder="4-32 位字母/数字/下划线" maxlength="32" />
        </el-form-item>
        <el-form-item label="初始密码">
          <el-input v-model="create.password" type="password" show-password placeholder="至少 6 位" maxlength="32" />
        </el-form-item>
        <el-form-item label="角色">
          <el-select v-model="create.roleKey" class="w-full">
            <el-option v-for="role in roles" :key="role.roleKey" :label="role.roleName" :value="role.roleKey" />
          </el-select>
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="create.open = false">取消</el-button>
        <el-button type="primary" :loading="create.saving" @click="submitCreate">创建账号</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="roleDialog.open" title="调整角色" width="420px">
      <p class="dialog-tip">账号：{{ roleDialog.row?.username }}，调整后该账号会被强制下线。</p>
      <el-select v-model="roleDialog.roleKey" class="w-full">
        <el-option v-for="role in roles" :key="role.roleKey" :label="role.roleName" :value="role.roleKey" />
      </el-select>
      <template #footer>
        <el-button @click="roleDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="roleDialog.saving" @click="submitRole">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="pwd.open" title="重置密码" width="420px">
      <p class="dialog-tip">账号：{{ pwd.row?.username }}，重置后该账号会被强制下线。</p>
      <el-input v-model="pwd.password" type="password" show-password placeholder="新密码，至少 6 位" maxlength="32" />
      <template #footer>
        <el-button @click="pwd.open = false">取消</el-button>
        <el-button type="primary" :loading="pwd.saving" @click="submitPassword">确认重置</el-button>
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
