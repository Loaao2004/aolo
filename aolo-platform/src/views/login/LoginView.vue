<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { useAuthStore } from '@/stores/auth'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()

const formRef = ref<FormInstance>()
const loading = ref(false)

const form = reactive({
  username: '',
  password: '',
})

const rules: FormRules = {
  username: [{ required: true, message: '请输入账号', trigger: 'blur' }],
  password: [{ required: true, message: '请输入密码', trigger: 'blur' }],
}

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return

  loading.value = true
  try {
    await auth.login(form.username, form.password)
    ElMessage.success('登录成功')
    const redirect = typeof route.query.redirect === 'string' ? route.query.redirect : '/merchants'
    router.replace(redirect)
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login">
    <section class="intro">
      <div class="intro-brand">
        <span class="brand-mark">A</span>
        <div class="brand-text">
          <span class="brand-name">Aolo</span>
          <span class="brand-sub">平台管理后台</span>
        </div>
      </div>

      <h1>平台管理控制台</h1>
      <p class="intro-desc">商家入驻审核、商品审核与分类维护等平台治理功能。</p>

      <ul class="intro-list">
        <li>商家入驻审核与启停</li>
        <li>商品审核与违规处罚</li>
        <li>分类、优惠券与秒杀配置</li>
      </ul>
    </section>

    <section class="panel">
      <div class="panel-inner">
        <h2>账号登录</h2>
        <p class="panel-sub">请使用平台管理员账号登录</p>

        <el-form ref="formRef" :model="form" :rules="rules" size="large" @submit.prevent="submit">
          <el-form-item prop="username">
            <el-input v-model="form.username" placeholder="账号" autocomplete="username" />
          </el-form-item>
          <el-form-item prop="password">
            <el-input
              v-model="form.password"
              type="password"
              placeholder="密码"
              show-password
              autocomplete="current-password"
              @keyup.enter="submit"
            />
          </el-form-item>
          <el-button type="primary" class="submit" :loading="loading" @click="submit">登 录</el-button>
        </el-form>

        <p class="hint">开发环境种子账号：admin / admin123</p>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login {
  display: grid;
  grid-template-columns: minmax(0, 1.05fr) minmax(440px, 0.95fr);
  min-height: 100%;
  background: var(--bg);
}

.intro {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 64px clamp(40px, 6vw, 88px);
  color: var(--fg);
  background: var(--surface-warm);
  border-right: 1px solid var(--border);
}

.intro-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-bottom: 56px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 36px;
  height: 36px;
  border-radius: 9px;
  background: var(--accent);
  font-family: var(--font-display);
  font-weight: 700;
  font-size: 19px;
  color: #fff;
}

.brand-text {
  display: flex;
  flex-direction: column;
  line-height: 1.2;
}

.brand-name {
  font-family: var(--font-display);
  font-weight: 600;
  font-size: 19px;
  color: var(--fg);
  letter-spacing: 0.02em;
}

.brand-sub {
  font-size: 11px;
  color: var(--muted);
}

.intro h1 {
  margin: 0 0 14px;
  font-size: clamp(30px, 3.4vw, 42px);
  line-height: 1.15;
  color: var(--fg);
  max-width: 520px;
}

.intro-desc {
  max-width: 460px;
  margin: 0 0 32px;
  color: var(--muted);
  line-height: 1.7;
}

.intro-list {
  margin: 0;
  padding: 0 0 0 18px;
  list-style: disc;
  display: grid;
  gap: 8px;
  color: var(--muted);
  font-size: 13px;
  line-height: 1.6;
}

.panel {
  display: grid;
  place-items: center;
  padding: 48px 24px;
  background: var(--bg);
}

.panel-inner {
  width: min(360px, 100%);
}

.panel h2 {
  margin: 0 0 8px;
  font-size: 24px;
  color: var(--fg);
}

.panel-sub {
  margin: 0 0 28px;
  color: var(--muted);
  font-size: 13px;
}

.submit {
  width: 100%;
  height: 42px;
  margin-top: 4px;
  letter-spacing: 0.2em;
}

.hint {
  margin: 20px 0 0;
  font-family: var(--font-mono);
  font-size: 11px;
  color: var(--meta);
  text-align: center;
}

@media (max-width: 960px) {
  .login {
    grid-template-columns: 1fr;
  }

  .intro {
    display: none;
  }
}
</style>
