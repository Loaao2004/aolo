<script setup lang="ts">
import { ref } from 'vue'
import { useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { register } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'

const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()

const form = ref({ username: '', password: '', confirm: '', nickname: '', phone: '' })
const loading = ref(false)

async function submit() {
  const { username, password, confirm, nickname, phone } = form.value
  if (!username.trim() || !password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  if (password.length < 6) {
    ElMessage.warning('密码至少 6 位')
    return
  }
  if (password !== confirm) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  loading.value = true
  try {
    await register({
      username: username.trim(),
      password,
      confirmPassword: confirm,
      nickname: nickname.trim() || undefined,
      phone: phone.trim() || undefined,
    })
    await auth.login(username.trim(), password)
    await cart.refresh()
    ElMessage.success('注册成功，已自动登录')
    router.push('/')
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="auth-page">
    <div class="auth-panel">
      <router-link to="/" class="auth-brand">
        <img src="/logo.svg" alt="Aolo" />
        <span>Aolo 商城</span>
      </router-link>
      <div class="auth-copy">
        <div class="eyebrow">JOIN AOLO</div>
        <h1>第一次来？<br />先注册一个。</h1>
        <p>注册后可保存购物车、下单与查看物流进度。</p>
      </div>
      <div class="auth-foot">© 2026 Aolo</div>
    </div>

    <div class="auth-form-wrap">
      <div class="auth-form">
        <h2>注册账号</h2>
        <p class="muted">已有账号？<router-link to="/login" class="link">直接登录</router-link></p>

        <el-form label-position="top">
          <el-form-item label="用户名">
            <el-input v-model="form.username" size="large" placeholder="登录用，4-20 位字母或数字" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" size="large" type="password" show-password placeholder="至少 6 位" />
          </el-form-item>
          <el-form-item label="确认密码">
            <el-input v-model="form.confirm" size="large" type="password" show-password placeholder="再输入一次密码" />
          </el-form-item>
          <el-form-item label="昵称（选填）">
            <el-input v-model="form.nickname" size="large" placeholder="显示在个人中心" />
          </el-form-item>
          <el-form-item label="手机号（选填）">
            <el-input v-model="form.phone" size="large" placeholder="11 位手机号" />
          </el-form-item>
          <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">注册并登录</el-button>
        </el-form>
      </div>
    </div>
  </div>
</template>

<style scoped>
.auth-page { min-height: 100vh; display: grid; grid-template-columns: 1fr 1fr; background: var(--surface); }
.auth-panel { background: linear-gradient(150deg, #fff4ee, #ffe7db 55%, #f6d9c9); padding: 40px 48px; display: flex; flex-direction: column; }
.auth-brand { display: flex; align-items: center; gap: 10px; font-weight: 800; font-size: 20px; }
.auth-brand img { width: 32px; height: 32px; border-radius: 9px; }
.auth-copy { margin-top: auto; }
.eyebrow { font-size: 12px; font-weight: 800; letter-spacing: 0.18em; color: var(--accent); margin-bottom: 16px; }
.auth-copy h1 { font-size: 46px; line-height: 1.15; letter-spacing: -0.03em; margin: 0 0 16px; }
.auth-copy p { color: #6b5a52; font-size: 14px; }
.auth-foot { margin-top: auto; font-size: 12px; color: #9c8378; }
.auth-form-wrap { display: grid; place-items: center; padding: 40px; }
.auth-form { width: min(380px, 100%); }
.auth-form h2 { font-size: 28px; margin: 0 0 6px; letter-spacing: -0.02em; }
.auth-form .muted { font-size: 13px; margin: 0 0 22px; }
.link { color: var(--accent); font-weight: 600; }
.submit { width: 100%; margin-top: 6px; }
@media (max-width: 900px) { .auth-page { grid-template-columns: 1fr; } .auth-panel { display: none; } }
</style>
