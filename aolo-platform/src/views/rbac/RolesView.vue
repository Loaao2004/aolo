<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppIcon from '@/components/AppIcon.vue'
import { createRole, deleteRole, listAccounts, listMenus, listRoles, updateRoleMenus, type PlatformRole } from '@/api/rbac'
import type { PlatformMenu } from '@/api/types'

/** 与侧栏一致的 4 个分组；不在表内的按钮权限归「按钮权限」，其余归「其他」 */
const GROUP_PATHS: { label: string; paths: string[] }[] = [
  { label: '治理', paths: ['/dashboard', '/merchants', '/merchant-accounts', '/product-audits', '/penalties', '/audit-history'] },
  { label: '交易', paths: ['/orders', '/after-sales', '/settlements', '/withdrawals', '/commissions'] },
  { label: '运营', paths: ['/categories', '/coupons', '/banners', '/seckill'] },
  { label: '权限', paths: ['/roles', '/platform-accounts', '/audit-logs'] },
]

const roles = ref<PlatformRole[]>([])
const menus = ref<PlatformMenu[]>([])
const accountTotal = ref(0)
const selectedKey = ref<string | null>(null)
const draft = ref<Set<number>>(new Set())
const loading = ref(false)
const saving = ref(false)
const creating = ref(false)
const deleting = ref(false)

const selectedRole = computed(() => roles.value.find((role) => role.roleKey === selectedKey.value) ?? null)
const builtInCount = computed(() => roles.value.filter((role) => role.builtIn).length)
const checkedCount = computed(() => draft.value.size)

const groups = computed(() => {
  const sorted = [...menus.value].sort((a, b) => (a.sortOrder ?? 0) - (b.sortOrder ?? 0))
  const result: { label: string; items: PlatformMenu[] }[] = []
  GROUP_PATHS.forEach((group) => {
    const items = sorted.filter((menu) => group.paths.includes(menu.path))
    if (items.length) result.push({ label: group.label, items })
  })
  const rest = sorted.filter((menu) => !GROUP_PATHS.some((group) => group.paths.includes(menu.path)))
  if (rest.length) result.push({ label: rest.every((menu) => menu.type === 'BUTTON') ? '按钮权限' : '其他', items: rest })
  return result
})

function syncDraft() {
  draft.value = new Set(selectedRole.value?.menuIds ?? [])
}

function pickRole(role: PlatformRole) {
  selectedKey.value = role.roleKey
  syncDraft()
}

function toggleMenu(menu: PlatformMenu) {
  if (selectedRole.value?.builtIn) return
  const next = new Set(draft.value)
  if (next.has(menu.id)) next.delete(menu.id)
  else next.add(menu.id)
  draft.value = next
}

async function load(keepKey = true) {
  loading.value = true
  try {
    const [roleList, menuList, accounts] = await Promise.all([
      listRoles(),
      listMenus(),
      listAccounts({ pageNum: 1, pageSize: 1 }).catch(() => null),
    ])
    roles.value = roleList ?? []
    menus.value = menuList ?? []
    accountTotal.value = accounts?.total ?? 0
    const target =
      (keepKey && roles.value.find((role) => role.roleKey === selectedKey.value)) || roles.value[0] || null
    selectedKey.value = target?.roleKey ?? null
    syncDraft()
  } finally {
    loading.value = false
  }
}

function resetDraft() {
  syncDraft()
  ElMessage.info('已还原为已保存的权限')
}

async function save() {
  const role = selectedRole.value
  if (!role) return
  if (role.builtIn) {
    ElMessage.warning('内置角色为只读，不可修改权限')
    return
  }
  try {
    await ElMessageBox.confirm(`保存「${role.roleName}」的 ${draft.value.size} 项权限？保存后立即作用于侧栏与接口鉴权。`, '保存权限', {
      confirmButtonText: '保存',
      cancelButtonText: '取消',
      type: 'info',
    })
  } catch {
    return
  }
  saving.value = true
  try {
    await updateRoleMenus(role.id, [...draft.value])
    ElMessage.success('权限已保存')
    await load()
  } catch {
    /* 拦截器已提示 */
  } finally {
    saving.value = false
  }
}

async function removeRole() {
  const role = selectedRole.value
  if (!role) return
  if (role.builtIn) {
    ElMessage.warning('内置角色不可删除')
    return
  }
  const count = role.menuIds?.length ?? 0
  try {
    await ElMessageBox.confirm(
      `删除角色「${role.roleName}」后不可恢复，将同时移除其 ${count} 项菜单授权；若该角色下仍有账号，需先调整账号角色才能删除。`,
      '删除角色',
      { confirmButtonText: '删除', cancelButtonText: '取消', type: 'warning' },
    )
  } catch {
    return
  }
  deleting.value = true
  try {
    await deleteRole(role.id)
    ElMessage.success(`角色「${role.roleName}」已删除`)
    selectedKey.value = null
    await load(false)
  } catch {
    /* 拦截器已提示（如该角色下仍有账号） */
  } finally {
    deleting.value = false
  }
}

async function addRole() {
  if (creating.value) return
  let roleKey = ''
  let roleName = ''
  try {
    const keyResult = await ElMessageBox.prompt('请输入角色标识（大写字母/数字/下划线，如 CS_AGENT），创建后不可修改：', '新增角色 · 1/2', {
      confirmButtonText: '下一步',
      cancelButtonText: '取消',
      inputPlaceholder: '角色标识，如 CS_AGENT',
      inputValidator: (value: string) => {
        const text = (value || '').trim().toUpperCase()
        if (!/^[A-Z][A-Z0-9_]{2,29}$/.test(text)) return '需以大写字母开头，3~30 位大写字母 / 数字 / 下划线'
        if (roles.value.some((role) => role.roleKey === text)) return '角色标识已存在'
        return true
      },
    })
    roleKey = keyResult.value.trim().toUpperCase()
    const nameResult = await ElMessageBox.prompt('请输入角色名称（2~20 个字）：', '新增角色 · 2/2', {
      confirmButtonText: '创建',
      cancelButtonText: '取消',
      inputPlaceholder: '角色名称',
      inputValidator: (value: string) => {
        const text = (value || '').trim()
        if (text.length < 2 || text.length > 20) return '角色名称需 2~20 个字'
        return true
      },
    })
    roleName = nameResult.value.trim()
  } catch {
    return
  }
  creating.value = true
  try {
    const newId = await createRole({ roleKey, roleName, description: '' })
    ElMessage.success('角色已创建，请为其勾选权限后保存')
    await load(false)
    const created = roles.value.find((role) => (newId ? role.id === newId : role.roleKey === roleKey))
    if (created) {
      selectedKey.value = created.roleKey
      syncDraft()
    }
  } catch {
    /* 拦截器已提示 */
  } finally {
    creating.value = false
  }
}

watch(selectedKey, () => syncDraft())

onMounted(async () => {
  await load()
})
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1 class="page-title">角色权限</h1>
        <p class="page-desc">
          {{ roles.length }} 个角色（内置 {{ builtInCount }}），{{ accountTotal }} 个平台账号；权限按菜单授予，保存后立即作用于侧栏与接口鉴权。
        </p>
      </div>
      <div class="page-head-actions">
        <button class="btn btn-primary btn-sm" type="button" :disabled="creating" @click="addRole">
          <AppIcon name="plus" :size="14" />新增角色
        </button>
      </div>
    </div>

    <div class="role-layout">
      <section class="card" aria-labelledby="role-list-title">
        <div class="card-head">
          <h2 id="role-list-title" class="card-title">角色 <span>{{ roles.length }} 个</span></h2>
          <span class="tag">内置 {{ builtInCount }}</span>
        </div>
        <div class="card-body" style="padding: 12px">
          <div class="role-list">
            <button
              v-for="role in roles"
              :key="role.roleKey"
              class="role-card"
              :class="{ 'is-active': role.roleKey === selectedKey }"
              type="button"
              @click="pickRole(role)"
            >
              <h3>
                <AppIcon :name="role.builtIn ? 'shield' : 'key'" :size="15" />
                {{ role.roleName }}
                <span v-if="role.builtIn" class="tag" style="margin-left: 2px">内置</span>
              </h3>
              <p>{{ role.description || '暂无描述' }}</p>
              <div class="role-card-foot">
                <span class="tag" :class="role.status === 'ENABLED' ? 'success' : ''">
                  {{ role.status === 'ENABLED' ? '已启用' : '已停用' }}
                </span>
                <span class="role-members">{{ role.menuIds?.length ?? 0 }} 项权限</span>
              </div>
            </button>
            <div v-if="!roles.length" class="empty">
              <AppIcon name="inbox" :size="32" />
              <b>{{ loading ? '加载中…' : '暂无角色' }}</b>
            </div>
          </div>
        </div>
        <div class="card-foot">
          <span>账号总数 {{ accountTotal }} · 内置角色不可修改/删除</span>
        </div>
      </section>

      <section class="card" aria-labelledby="perm-title">
        <div class="card-head">
          <div>
            <h2 id="perm-title" class="card-title">
              权限矩阵 <span>{{ selectedRole?.roleName || '—' }}</span>
            </h2>
          </div>
          <div style="display: flex; align-items: center; gap: 8px">
            <span v-if="selectedRole?.builtIn" class="tag" data-tip="内置角色整表只读">只读</span>
            <template v-else-if="selectedRole">
              <span class="tag primary">可编辑</span>
              <button
                class="btn btn-outline danger btn-sm"
                type="button"
                :disabled="deleting"
                data-tip="非内置角色可删除；角色下仍有账号时需先调整账号角色"
                @click="removeRole"
              >
                <AppIcon name="x" :size="12" />删除角色
              </button>
            </template>
          </div>
        </div>

        <div class="table-wrap">
          <table class="perm-table">
            <thead>
              <tr>
                <th style="min-width: 240px">菜单模块 / 权限点</th>
                <th style="width: 96px; text-align: center">授权</th>
              </tr>
            </thead>
            <tbody>
              <template v-for="group in groups" :key="group.label">
                <tr class="perm-group-row">
                  <td colspan="2">{{ group.label }} · {{ group.items.length }} 项</td>
                </tr>
                <tr v-for="menu in group.items" :key="menu.id">
                  <td>
                    <span class="perm-module">
                      <AppIcon :name="menu.icon || 'dashboard'" :size="14" />
                      <span>{{ menu.name }}</span>
                      <code>{{ menu.permission }}</code>
                    </span>
                  </td>
                  <td style="text-align: center">
                    <input
                      type="checkbox"
                      :checked="draft.has(menu.id)"
                      :disabled="selectedRole?.builtIn"
                      :aria-label="`${menu.name} 授权`"
                      @change="toggleMenu(menu)"
                    />
                  </td>
                </tr>
              </template>
            </tbody>
          </table>
        </div>

        <div class="perm-foot">
          <span>已勾选 <b>{{ checkedCount }}</b> / {{ menus.length }} 项</span>
          <span class="tag gold">变更将写入审计日志</span>
          <div class="perm-foot-end">
            <button class="btn btn-outline btn-sm" type="button" :disabled="!!selectedRole?.builtIn" @click="resetDraft">重置</button>
            <button
              class="btn btn-primary btn-sm"
              :class="{ 'is-disabled': !!selectedRole?.builtIn }"
              type="button"
              :aria-disabled="!!selectedRole?.builtIn"
              :data-tip="selectedRole?.builtIn ? '内置角色只读' : undefined"
              :disabled="saving"
              @click="save"
            >
              <AppIcon name="check" :size="13" />保存权限
            </button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>
