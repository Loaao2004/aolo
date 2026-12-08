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
          <span class="brand-sub">Platform Console</span>
        </div>
      </div>

      <span class="eyebrow">Aolo Platform</span>
      <h1>平台管理控制台</h1>
      <p class="intro-desc">商家入驻审核、商品合规审核、三级分类维护，一个入口完成。</p>

      <ul class="intro-list">
        <li><span class="idx">01</span>入驻材料一站式审核，状态全程留痕</li>
        <li><span class="idx">02</span>商品审核与销售状态分离，权责清晰</li>
        <li><span class="idx">03</span>三级分类树维护，支持启停与排序</li>
      </ul>

      <div class="intro-foot">Aolo Platform · v0.1 · Console</div>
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
  background:
    radial-gradient(circle at 18% 16%, rgba(232, 85, 47, 0.10), transparent 46%),
    radial-gradient(circle at 84% 88%, rgba(240, 180, 41, 0.12), transparent 42%),
    linear-gradient(118deg, #fff4ee, #ffe9df 62%, #fdf6ec);
  border-right: 1px solid var(--border);
  overflow: hidden;
}

.intro::after {
  content: '';
  position: absolute;
  inset: 0;
  background-image: linear-gradient(rgba(160, 120, 90, 0.06) 1px, transparent 1px),
    linear-gradient(90deg, rgba(160, 120, 90, 0.06) 1px, transparent 1px);
  background-size: 48px 48px;
  mask-image: radial-gradient(circle at 30% 40%, #000, transparent 72%);
  pointer-events: none;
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
  font-size: 10px;
  letter-spacing: 0.16em;
  text-transform: uppercase;
  color: var(--muted);
}

.intro .eyebrow {
  margin-bottom: 10px;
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
  padding: 0;
  list-style: none;
  display: grid;
  gap: 14px;
  color: var(--muted);
  font-size: 13px;
}

.intro-list li {
  display: flex;
  align-items: center;
  gap: 12px;
}

.intro-list .idx {
  font-family: var(--font-mono);
  font-size: 10px;
  letter-spacing: 0.08em;
  color: var(--accent);
  border: 1px solid rgba(232, 85, 47, 0.3);
  background: var(--accent-soft);
  border-radius: 999px;
  padding: 2px 8px;
}

.intro-foot {
  margin-top: 64px;
  font-size: 11px;
  letter-spacing: 0.12em;
  text-transform: uppercase;
  color: var(--meta);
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
