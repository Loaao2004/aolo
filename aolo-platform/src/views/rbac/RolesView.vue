<script setup lang="ts">
import { computed, nextTick, onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createRole,
  deleteRole,
  listMenus,
  listRoles,
  ROLE_STATUS,
  updateRole,
  updateRoleMenus,
  type PlatformMenu,
  type PlatformRole,
  type RolePayload,
} from '@/api/rbac'
import { formatDateTime } from '@/utils/format'

const loading = ref(false)
const roles = ref<PlatformRole[]>([])
const menus = ref<PlatformMenu[]>([])

const form = reactive({
  open: false,
  saving: false,
  id: 0,
  isEdit: false,
  roleKey: '',
  roleName: '',
  description: '',
  status: 'ENABLED',
})

const menuDialog = reactive({
  open: false,
  saving: false,
  role: null as PlatformRole | null,
  checkedIds: [] as number[],
})

const treeRef = ref<{
  setCheckedKeys: (keys: number[]) => void
  getCheckedKeys: () => number[]
} | null>(null)

const menuCount = computed(() => (role: PlatformRole) => (role.roleKey === 'SUPER_ADMIN' ? menus.value.length : role.menuIds.length))

async function load() {
  loading.value = true
  try {
    ;[roles.value, menus.value] = await Promise.all([listRoles(), listMenus()])
  } finally {
    loading.value = false
  }
}

function openCreate() {
  Object.assign(form, {
    open: true,
    saving: false,
    id: 0,
    isEdit: false,
    roleKey: '',
    roleName: '',
    description: '',
    status: 'ENABLED',
  })
}

function openEdit(role: PlatformRole) {
  Object.assign(form, {
    open: true,
    saving: false,
    id: role.id,
    isEdit: true,
    roleKey: role.roleKey,
    roleName: role.roleName,
    description: role.description ?? '',
    status: role.status,
  })
}

async function submitForm() {
  if (!form.roleName.trim()) {
    ElMessage.warning('请填写角色名称')
    return
  }
  if (!form.isEdit && !/^[A-Z][A-Z0-9_]{2,31}$/.test(form.roleKey.trim())) {
    ElMessage.warning('角色标识需为大写字母/数字/下划线，3-32 位')
    return
  }
  const payload: RolePayload = {
    roleName: form.roleName.trim(),
    description: form.description.trim(),
    status: form.status,
  }
  form.saving = true
  try {
    if (form.isEdit) {
      await updateRole(form.id, payload)
      ElMessage.success('角色已更新')
    } else {
      await createRole({ ...payload, roleKey: form.roleKey.trim() })
      ElMessage.success('角色已创建，请为它分配菜单')
    }
    form.open = false
    await load()
  } finally {
    form.saving = false
  }
}

async function openMenus(role: PlatformRole) {
  if (role.roleKey === 'SUPER_ADMIN') {
    ElMessage.info('超级管理员固定拥有全部菜单，无需单独授权')
    return
  }
  menuDialog.role = role
  menuDialog.checkedIds = [...role.menuIds]
  menuDialog.open = true
  await nextTick()
  treeRef.value?.setCheckedKeys(menuDialog.checkedIds)
}

async function submitMenus() {
  if (!menuDialog.role) return
  const checked = treeRef.value?.getCheckedKeys() ?? []
  menuDialog.saving = true
  try {
    await updateRoleMenus(menuDialog.role.id, checked)
    ElMessage.success('菜单权限已保存，相关账号重新登录后生效')
    menuDialog.open = false
    await load()
  } finally {
    menuDialog.saving = false
  }
}

async function remove(role: PlatformRole) {
  try {
    await ElMessageBox.confirm(`确定删除角色「${role.roleName}」？已绑定该角色的账号将无法登录，直到重新分配角色。`, '删除角色', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  await deleteRole(role.id)
  ElMessage.success('角色已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Access</span>
        <h1 class="page-title">角色权限</h1>
        <p class="page-sub">角色决定平台账号可访问的菜单与接口权限；超级管理员固定全部权限。</p>
      </div>
      <div class="page-actions">
        <el-button type="primary" @click="openCreate">新建角色</el-button>
      </div>
    </header>

    <div class="table-card">
      <el-table v-loading="loading" :data="roles" row-key="id">
        <el-table-column label="角色" min-width="220">
          <template #default="{ row }">
            <div class="cell-stack">
              <span class="strong">{{ row.roleName }}</span>
              <span class="mono meta">{{ row.roleKey }}</span>
            </div>
          </template>
        </el-table-column>
        <el-table-column label="说明" min-width="220">
          <template #default="{ row }">
            <span class="muted">{{ row.description || '—' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="菜单" width="100" align="center">
          <template #default="{ row }">
            <span class="mono">{{ menuCount(row) }}</span>
          </template>
        </el-table-column>
        <el-table-column label="类型" width="100" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="row.builtIn ? 'ok' : 'pending'">{{ row.builtIn ? '内置' : '自定义' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="状态" width="100" align="center">
          <template #default="{ row }">
            <span class="status-pill" :class="row.status === 'ENABLED' ? 'ok' : 'bad'">
              {{ ROLE_STATUS[row.status] ?? row.status }}
            </span>
          </template>
        </el-table-column>
        <el-table-column label="创建时间" width="170" align="center">
          <template #default="{ row }"><span class="mono muted">{{ formatDateTime(row.createTime) }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="240" align="center" fixed="right">
          <template #default="{ row }">
            <el-button link type="primary" @click="openMenus(row)">分配菜单</el-button>
            <el-button link type="primary" @click="openEdit(row)">编辑</el-button>
            <el-button
              v-if="!row.builtIn"
              link
              type="danger"
              @click="remove(row)"
            >删除</el-button>
          </template>
        </el-table-column>
        <template #empty>
          <el-empty description="暂无角色" :image-size="80" />
        </template>
      </el-table>
    </div>

    <el-dialog v-model="form.open" :title="form.isEdit ? '编辑角色' : '新建角色'" width="460px">
      <el-form label-position="top">
        <el-form-item label="角色标识">
          <el-input v-model="form.roleKey" :disabled="form.isEdit" placeholder="如 CUSTOMER_SERVICE" maxlength="32" />
        </el-form-item>
        <el-form-item label="角色名称">
          <el-input v-model="form.roleName" placeholder="如 客服专员" maxlength="32" />
        </el-form-item>
        <el-form-item label="说明">
          <el-input v-model="form.description" type="textarea" :rows="2" placeholder="这个角色负责什么" maxlength="200" />
        </el-form-item>
        <el-form-item label="状态">
          <el-switch
            v-model="form.status"
            active-value="ENABLED"
            inactive-value="DISABLED"
            active-text="启用"
            inactive-text="停用"
            :disabled="form.roleKey === 'SUPER_ADMIN'"
          />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="form.open = false">取消</el-button>
        <el-button type="primary" :loading="form.saving" @click="submitForm">保存</el-button>
      </template>
    </el-dialog>

    <el-dialog v-model="menuDialog.open" title="分配菜单" width="520px">
      <p class="dialog-tip">
        角色：<b>{{ menuDialog.role?.roleName }}</b>（{{ menuDialog.role?.roleKey }}）
      </p>
      <el-tree
        ref="treeRef"
        :data="menus"
        node-key="id"
        show-checkbox
        default-expand-all
        :props="{ label: 'name', children: 'children' }"
        class="menu-tree"
      >
        <template #default="{ data }">
          <span class="tree-node">
            <span>{{ data.name }}</span>
            <span class="mono meta">{{ data.path }}</span>
          </span>
        </template>
      </el-tree>
      <template #footer>
        <el-button @click="menuDialog.open = false">取消</el-button>
        <el-button type="primary" :loading="menuDialog.saving" @click="submitMenus">保存权限</el-button>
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

.menu-tree {
  max-height: 420px;
  overflow: auto;
  padding: 8px;
  border: 1px solid var(--border);
  border-radius: var(--radius-sm);
}

.tree-node {
  display: flex;
  align-items: center;
  gap: 10px;
}
</style>
