<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import Icon from '@/components/Icon.vue'
import { changePassword, getProfile, listAddresses, listOrders, updateProfile } from '@/api/member'
import { listAfterSales } from '@/api/after-sales'
import { useAuthStore } from '@/stores/auth'
import { formatDateTime } from '@/utils/format'
import type { Address } from '@/api/types'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(true)
const saving = ref(false)
const editVisible = ref(false)
const form = ref({ nickname: '', phone: '', avatar: '' })
const pwd = ref({ oldPassword: '', newPassword: '', confirm: '' })
const pwdLoading = ref(false)
const addresses = ref<Address[]>([])
const counts = ref({ UNPAID: 0, PAID: 0, COMPLETED: 0, AFTER_SALES: 0 })

const displayName = computed(() => auth.user?.nickname || auth.user?.username || '买家')
const initial = computed(() => displayName.value.slice(0, 1))
const defaultAddress = computed(() => addresses.value.find((a) => a.isDefault) || addresses.value[0])
const membersSince = computed(() =>
  auth.user?.createTime ? formatDateTime(auth.user.createTime).slice(0, 10) : '—',
)
const fullAddress = (a: Address) => `${a.province}${a.city}${a.district} ${a.detailAddress}`

const statCards = computed(() => [
  { label: '待支付', value: counts.value.UNPAID, icon: 'credit-card', to: '/orders?status=UNPAID' },
  { label: '待发货', value: counts.value.PAID, icon: 'package', to: '/orders?status=PAID' },
  { label: '已完成', value: counts.value.COMPLETED, icon: 'check', to: '/orders?status=COMPLETED' },
  { label: '退款/售后', value: counts.value.AFTER_SALES, icon: 'refresh-ccw', to: '/after-sales' },
])

async function load() {
  loading.value = true
  try {
    const [me, list] = await Promise.all([getProfile(), listAddresses()])
    auth.user = me
    addresses.value = list
    form.value = { nickname: me.nickname || '', phone: me.phone || '', avatar: me.avatar || '' }
  } finally {
    loading.value = false
  }
  loadCounts()
}

async function loadCounts() {
  const safe = async (p: Promise<{ total: number }>) => {
    try {
      return (await p).total
    } catch {
      return 0
    }
  }
  const [unpaid, paid, completed, afterSales] = await Promise.all([
    safe(listOrders({ status: 'UNPAID', pageNum: 1, pageSize: 1 })),
    safe(listOrders({ status: 'PAID', pageNum: 1, pageSize: 1 })),
    safe(listOrders({ status: 'COMPLETED', pageNum: 1, pageSize: 1 })),
    safe(listAfterSales({ pageNum: 1, pageSize: 1 }) as Promise<{ total: number }>),
  ])
  counts.value = { UNPAID: unpaid, PAID: paid, COMPLETED: completed, AFTER_SALES: afterSales }
}

async function save() {
  saving.value = true
  try {
    const me = await updateProfile({
      nickname: form.value.nickname.trim() || undefined,
      phone: form.value.phone.trim() || undefined,
      avatar: form.value.avatar.trim() || undefined,
    })
    auth.user = me
    editVisible.value = false
    ElMessage.success('资料已保存')
  } finally {
    saving.value = false
  }
}

async function submitPassword() {
  if (!pwd.value.oldPassword || !pwd.value.newPassword) {
    ElMessage.warning('请填写完整')
    return
  }
  if (pwd.value.newPassword.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  if (pwd.value.newPassword !== pwd.value.confirm) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  pwdLoading.value = true
  try {
    await changePassword(pwd.value.oldPassword, pwd.value.newPassword)
    ElMessage.success('密码已修改，请重新登录')
    await auth.logout()
    router.push('/login')
  } finally {
    pwdLoading.value = false
  }
}

async function onLogout() {
  try {
    await ElMessageBox.confirm('退出后需要重新登录才能查看订单与购物车。', '退出登录', {
      confirmButtonText: '退出登录',
      cancelButtonText: '再想想',
      type: 'warning',
    })
  } catch {
    return
  }
  await auth.logout()
  ElMessage.success('已退出登录')
  router.replace('/login')
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page profile-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <span class="sep">/</span>
      <span class="current">个人中心</span>
    </nav>

    <header class="page-head">
      <div>
        <p class="eyebrow">MY ACCOUNT</p>
        <h1 class="page-title">个人中心</h1>
        <p class="page-sub">账号资料、订单状态与常用入口，都收在这一页。</p>
      </div>
    </header>

    <div class="profile-grid">
      <div class="profile-main">
        <section class="card block profile-hero">
          <span class="avatar">{{ initial }}</span>
          <div class="identity">
            <h2 class="name">{{ displayName }}</h2>
            <p class="meta">{{ auth.user?.username }}<template v-if="auth.user?.phone"> · {{ auth.user.phone }}</template></p>
            <p class="meta since">会员自 {{ membersSince }}</p>
          </div>
          <el-button class="edit-btn" @click="editVisible = true"><Icon name="user" :size="14" /> 编辑资料</el-button>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>订单状态</span>
            <router-link to="/orders" class="more">全部订单 →</router-link>
          </div>
          <div class="stats-grid">
            <router-link v-for="s in statCards" :key="s.label" :to="s.to" class="stat-card">
              <span class="stat-icon"><Icon :name="s.icon" :size="16" /></span>
              <span class="stat-num">{{ s.value }}</span>
              <span class="stat-label">{{ s.label }}</span>
            </router-link>
          </div>
        </section>

        <section class="card block">
          <div class="block-head">
            <span>收货地址</span>
            <router-link to="/addresses" class="more">管理地址 →</router-link>
          </div>
          <div v-if="defaultAddress" class="addr">
            <div class="addr-top">
              <b>{{ defaultAddress.receiverName }}</b>
              <span class="muted">{{ defaultAddress.receiverPhone }}</span>
              <span v-if="defaultAddress.isDefault" class="tag">默认</span>
            </div>
            <p class="addr-line">{{ fullAddress(defaultAddress) }}</p>
          </div>
          <div v-else class="empty-row">
            还没有收货地址，<router-link to="/addresses" class="link">去添加 →</router-link>
          </div>
        </section>
      </div>

      <aside class="profile-side">
        <section class="card block">
          <div class="block-head"><span>账号资料</span></div>
          <dl class="kv">
            <div><dt>用户名</dt><dd>{{ auth.user?.username || '—' }}</dd></div>
            <div><dt>昵称</dt><dd>{{ auth.user?.nickname || '—' }}</dd></div>
            <div><dt>手机号</dt><dd>{{ auth.user?.phone || '—' }}</dd></div>
            <div><dt>注册时间</dt><dd>{{ membersSince }}</dd></div>
          </dl>
        </section>

        <section class="card block">
          <div class="block-head"><span>修改密码</span></div>
          <el-form label-position="top">
            <el-form-item label="当前密码">
              <el-input v-model="pwd.oldPassword" type="password" show-password />
            </el-form-item>
            <el-form-item label="新密码">
              <el-input v-model="pwd.newPassword" type="password" show-password placeholder="至少 6 位" />
            </el-form-item>
            <el-form-item label="确认新密码">
              <el-input v-model="pwd.confirm" type="password" show-password />
            </el-form-item>
            <el-button :loading="pwdLoading" @click="submitPassword">修改密码</el-button>
          </el-form>
        </section>

        <button type="button" class="logout-btn" @click="onLogout"><Icon name="log-out" :size="15" /> 退出登录</button>
      </aside>
    </div>

    <el-dialog v-model="editVisible" title="编辑资料" width="420px">
      <el-form label-position="top">
        <el-form-item label="昵称">
          <el-input v-model="form.nickname" placeholder="给自己起个名字" maxlength="20" show-word-limit />
        </el-form-item>
        <el-form-item label="手机号">
          <el-input v-model="form.phone" placeholder="11 位手机号" maxlength="11" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="editVisible = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存资料</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.block { padding: 20px 22px; }
.block-head { font-size: 14px; font-weight: 700; margin-bottom: 6px; }
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.crumbs .sep { color: var(--border-strong); }
.page-head { padding: 14px 0 22px; }
.eyebrow { font: 700 10.5px/1 var(--font-mono, monospace); letter-spacing: 0.22em; color: var(--accent-deep); margin: 0 0 10px; }
.page-title { font-size: clamp(26px, 3.2vw, 36px); font-weight: 800; letter-spacing: -0.02em; margin: 0 0 6px; }
.page-sub { color: var(--muted); font-size: 13px; margin: 0; }

.profile-grid { display: grid; grid-template-columns: minmax(0, 2fr) minmax(280px, 1fr); gap: 20px; align-items: start; }
.profile-main { display: flex; flex-direction: column; gap: 20px; }
.profile-side { display: flex; flex-direction: column; gap: 20px; position: sticky; top: 88px; }

.profile-hero { display: flex; align-items: center; gap: 18px; padding: 24px; }
.avatar { width: 64px; height: 64px; border-radius: 50%; background: var(--accent-soft); color: var(--accent-deep); display: grid; place-items: center; font-size: 24px; font-weight: 700; flex-shrink: 0; }
.identity { min-width: 0; flex: 1; }
.name { font-size: 20px; font-weight: 800; margin: 0 0 4px; }
.meta { color: var(--muted); font-size: 12.5px; margin: 0; }
.meta.since { margin-top: 3px; color: var(--muted-2); }
.edit-btn { display: inline-flex; align-items: center; gap: 6px; }

.block-head { display: flex; align-items: center; justify-content: space-between; }
.more { color: var(--muted); font-size: 12.5px; }
.more:hover { color: var(--accent); }

.stats-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 12px; padding: 16px 0; }
.stat-card { border: 1px solid var(--border); border-radius: var(--radius-md); padding: 14px 12px; background: var(--surface); display: flex; flex-direction: column; align-items: flex-start; gap: 4px; transition: border-color 0.15s ease, transform 0.15s ease; }
.stat-card:hover { border-color: var(--accent-line); transform: translateY(-1px); }
.stat-icon { width: 30px; height: 30px; border-radius: 9px; background: var(--accent-soft); color: var(--accent-deep); display: grid; place-items: center; margin-bottom: 4px; }
.stat-num { font-size: 22px; font-weight: 800; color: var(--ink); line-height: 1; }
.stat-label { font-size: 12px; color: var(--muted); }

.addr { padding: 14px 0 2px; }
.addr-top { display: flex; align-items: center; gap: 10px; }
.addr-top b { font-size: 14px; }
.muted { color: var(--muted); font-size: 12.5px; }
.tag { background: var(--accent-soft); color: var(--accent-deep); border-radius: 5px; font-size: 11px; padding: 1px 7px; }
.addr-line { margin: 8px 0 0; color: var(--ink-2); font-size: 13.5px; }
.empty-row { padding: 18px 0 10px; color: var(--muted); font-size: 13px; }
.link { color: var(--accent); font-weight: 600; }

.kv { margin: 6px 0 0; padding: 4px 0 0; }
.kv div { display: flex; align-items: baseline; justify-content: space-between; gap: 12px; padding: 8px 0; border-bottom: 1px dashed var(--border); }
.kv div:last-child { border-bottom: none; }
.kv dt { color: var(--muted); font-size: 12px; }
.kv dd { margin: 0; font-size: 13px; color: var(--ink); max-width: 65%; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }

.logout-btn { display: inline-flex; align-items: center; justify-content: center; gap: 7px; width: 100%; border: 1px solid var(--red-line, #f0c4c0); color: #b94a3f; background: var(--surface); border-radius: var(--radius-md); padding: 12px; font-size: 13px; font-weight: 600; cursor: pointer; }
.logout-btn:hover { background: #fdf1ef; }
.logout-btn svg { width: 15px; height: 15px; }

@media (max-width: 1023px) {
  .profile-grid { grid-template-columns: minmax(0, 1fr); }
  .profile-side { position: static; }
}
@media (max-width: 720px) {
  .profile-hero { padding: 18px; gap: 14px; }
  .avatar { width: 54px; height: 54px; font-size: 20px; }
  .stats-grid { grid-template-columns: repeat(2, 1fr); }
  .edit-btn { padding: 6px 10px; font-size: 12px; }
  .edit-btn :deep(.icon), .edit-btn svg { width: 13px; height: 13px; }
}
</style>
