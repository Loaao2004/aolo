<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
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
        <span class="brand-text">Aolo</span>
      </div>
      <h1>平台管理控制台</h1>
      <p class="intro-desc">商家入驻审核、商品合规审核、分类体系维护，一个入口完成。</p>
      <ul class="intro-list">
        <li>入驻材料一站式审核，状态全程留痕</li>
        <li>商品审核与销售状态分离，权责清晰</li>
        <li>三级分类树维护，支持启停与排序</li>
      </ul>
      <div class="intro-foot">Aolo Platform · v0.1</div>
    </section>

    <section class="panel">
      <div class="panel-inner">
        <h2>账号登录</h2>
        <p class="panel-sub">请使用平台管理员账号登录</p>

        <el-form ref="formRef" :model="form" :rules="rules" size="large" @submit.prevent="submit">
          <el-form-item prop="username">
            <el-input v-model="form.username" placeholder="账号" :prefix-icon="User" autocomplete="username" />
          </el-form-item>
          <el-form-item prop="password">
            <el-input
              v-model="form.password"
              type="password"
              placeholder="密码"
              :prefix-icon="Lock"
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
  grid-template-columns: minmax(0, 1.1fr) minmax(420px, 0.9fr);
  min-height: 100%;
  background: #fff;
}

.intro {
  position: relative;
  display: flex;
  flex-direction: column;
  justify-content: center;
  padding: 64px clamp(40px, 7vw, 96px);
  color: #eaf0ff;
  background:
    radial-gradient(circle at 15% 20%, rgba(79, 139, 255, 0.35), transparent 45%),
    radial-gradient(circle at 80% 85%, rgba(47, 107, 255, 0.25), transparent 40%),
    #0d1526;
  overflow: hidden;
}

.intro-brand {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 40px;
}

.brand-mark {
  display: grid;
  place-items: center;
  width: 34px;
  height: 34px;
  border-radius: 9px;
  background: linear-gradient(135deg, #5b93ff, #2f6bff);
  font-weight: 700;
  color: #fff;
}

.brand-text {
  font-size: 18px;
  font-weight: 600;
  letter-spacing: 1px;
}

.intro h1 {
  margin: 0 0 14px;
  font-size: clamp(26px, 3vw, 38px);
  line-height: 1.25;
  color: #fff;
}

.intro-desc {
  max-width: 460px;
  margin: 0 0 28px;
  color: #9fb0cc;
  line-height: 1.7;
}

.intro-list {
  margin: 0;
  padding: 0;
  list-style: none;
  display: grid;
  gap: 12px;
  color: #c7d4ea;
}

.intro-list li {
  position: relative;
  padding-left: 20px;
}

.intro-list li::before {
  content: '';
  position: absolute;
  left: 0;
  top: 8px;
  width: 7px;
  height: 7px;
  border-radius: 50%;
  background: #4f8bff;
}

.intro-foot {
  margin-top: 56px;
  font-size: 12px;
  color: #5f708c;
}

.panel {
  display: grid;
  place-items: center;
  padding: 48px 24px;
  background: #fff;
}

.panel-inner {
  width: min(360px, 100%);
}

.panel h2 {
  margin: 0 0 8px;
  font-size: 24px;
}

.panel-sub {
  margin: 0 0 28px;
  color: var(--aolo-text-secondary);
  font-size: 13px;
}

.submit {
  width: 100%;
  margin-top: 4px;
}

.hint {
  margin-top: 18px;
  font-size: 12px;
  color: #9aa3af;
  text-align: center;
}

@media (max-width: 900px) {
  .login {
    grid-template-columns: 1fr;
  }

  .intro {
    display: none;
  }
}
</style>
