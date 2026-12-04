<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { changePassword, getProfile, updateProfile } from '@/api/member'
import { useAuthStore } from '@/stores/auth'

const router = useRouter()
const auth = useAuthStore()
const loading = ref(true)
const saving = ref(false)
const form = ref({ nickname: '', phone: '', avatar: '' })
const pwd = ref({ oldPassword: '', newPassword: '', confirm: '' })
const pwdLoading = ref(false)

async function load() {
  loading.value = true
  try {
    const me = await getProfile()
    form.value = { nickname: me.nickname || '', phone: me.phone || '', avatar: me.avatar || '' }
    auth.user = me
  } finally {
    loading.value = false
  }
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

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page">
    <h1 class="page-title">个人中心</h1>
    <p class="page-sub">管理你的资料与登录密码</p>

    <div class="profile-grid">
      <section class="card block">
        <div class="block-head">基本资料</div>
        <el-form label-position="top">
          <el-form-item label="用户名">
            <el-input :model-value="auth.user?.username || ''" disabled />
          </el-form-item>
          <el-form-item label="昵称">
            <el-input v-model="form.nickname" placeholder="给自己起个名字" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.phone" placeholder="11 位手机号" />
          </el-form-item>
          <el-button type="primary" :loading="saving" @click="save">保存资料</el-button>
        </el-form>
      </section>

      <section class="card block">
        <div class="block-head">修改密码</div>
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

      <section class="card block quick">
        <div class="block-head">快捷入口</div>
        <div class="quick-links">
          <router-link to="/orders" class="quick-link">我的订单 <span>→</span></router-link>
          <router-link to="/addresses" class="quick-link">收货地址 <span>→</span></router-link>
          <router-link to="/cart" class="quick-link">购物车 <span>→</span></router-link>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.profile-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 20px; }
.block { padding: 22px 24px; }
.block-head { font-size: 15px; font-weight: 800; margin-bottom: 16px; }
.quick { grid-column: 1 / -1; }
.quick-links { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; }
.quick-link { display: flex; justify-content: space-between; align-items: center; padding: 16px 18px; border: 1px solid var(--border); border-radius: 12px; font-size: 14px; font-weight: 600; }
.quick-link:hover { border-color: var(--accent); color: var(--accent); }
@media (max-width: 900px) { .profile-grid { grid-template-columns: 1fr; } .quick-links { grid-template-columns: 1fr; } }
</style>
