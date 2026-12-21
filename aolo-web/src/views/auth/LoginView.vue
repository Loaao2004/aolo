<script setup lang="ts">
import { ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { useCartStore } from '@/stores/cart'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const cart = useCartStore()

const form = ref({ username: '', password: '' })
const loading = ref(false)

async function submit() {
  if (!form.value.username.trim() || !form.value.password) {
    ElMessage.warning('请输入账号和密码')
    return
  }
  loading.value = true
  try {
    await auth.login(form.value.username.trim(), form.value.password)
    await cart.refresh()
    ElMessage.success('登录成功')
    const raw = typeof route.query.redirect === 'string' ? route.query.redirect : '/'
    const redirect = raw.startsWith('/') && !raw.startsWith('//') ? raw : '/'
    router.push(redirect)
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
        <h1>登录 Aolo 商城</h1>
        <p>订单、购物车、收货地址，登录后一处管理。</p>
      </div>
      <div class="auth-foot">© 2026 Aolo</div>
    </div>

    <div class="auth-form-wrap">
      <div class="auth-form">
        <h2>账号登录</h2>
        <p class="muted">还没有账号？<router-link to="/register" class="link">立即注册</router-link></p>

        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="账号">
            <el-input v-model="form.username" size="large" placeholder="请输入用户名" autocomplete="username" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" size="large" type="password" show-password placeholder="请输入密码" autocomplete="current-password" @keyup.enter="submit" />
          </el-form-item>
          <el-button type="primary" size="large" class="submit" :loading="loading" @click="submit">登录</el-button>
        </el-form>

        <div class="hint">开发环境种子账号：buyer01 / 123456</div>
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
.auth-copy h1 { font-family: var(--font-display); font-size: 40px; line-height: 1.2; letter-spacing: -0.02em; margin: 0 0 16px; }
.auth-copy p { color: #6b5a52; font-size: 14px; }
.auth-foot { margin-top: auto; font-size: 12px; color: #9c8378; }
.auth-form-wrap { display: grid; place-items: center; padding: 40px; }
.auth-form { width: min(380px, 100%); }
.auth-form h2 { font-size: 28px; margin: 0 0 6px; letter-spacing: -0.02em; }
.auth-form .muted { font-size: 13px; margin: 0 0 26px; }
.link { color: var(--accent); font-weight: 600; }
.submit { width: 100%; margin-top: 6px; }
.hint { margin-top: 18px; font-size: 12px; color: var(--meta); text-align: center; }
@media (max-width: 900px) { .auth-page { grid-template-columns: 1fr; } .auth-panel { display: none; } }

/* ---------- T-1218 V4：墨色品牌面板 + 暖表单 ---------- */
.auth-panel { background: var(--grad-ink); color: #f5efe6; }
.auth-brand, .auth-copy h1 { color: #fff; }
.auth-copy p { color: #cfc6ba; }
.auth-foot { color: #9c968c; }
.auth-form h2 { font-family: var(--font-display); }
.auth-form-wrap { background: var(--surface); }
</style>
