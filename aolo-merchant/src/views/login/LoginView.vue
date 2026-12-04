<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import { Lock, User } from '@element-plus/icons-vue'
import { useAuthStore } from '@/stores/auth'

const auth = useAuthStore()
const router = useRouter()
const route = useRoute()
const loading = ref(false)
const form = reactive({ username: '', password: '' })

async function submit() {
  if (!form.username || !form.password) {
    ElMessage.warning('请输入商家账号和密码')
    return
  }
  loading.value = true
  try {
    const res = await auth.login(form.username.trim(), form.password)
    ElMessage.success('登录成功')
    const redirect = (route.query.redirect as string) || ''
    if (redirect) router.replace(redirect)
    else router.replace(res.hasStore ? '/' : '/store')
  } catch {
    /* interceptor 已提示 */
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="login-page">
    <section class="login-intro">
      <div class="intro-brand">
        <div class="mark">A</div>
        <div>
          <div class="ib-t">Aolo 商家</div>
          <div class="ib-s">MERCHANT CENTER</div>
        </div>
      </div>
      <div class="intro-copy">
        <div class="eyebrow">SELL ON AOLO</div>
        <h1>把店开好，<br />把生意做大。</h1>
        <p>店铺、商品、订单、佣金，一个后台管完。</p>
      </div>
      <ul class="intro-list">
        <li>入驻审核通过后即可创建店铺</li>
        <li>商品提交平台审核，通过后上架</li>
        <li>订单发货、佣金结算全流程可查</li>
      </ul>
      <div class="intro-foot">Aolo Merchant · v0.1</div>
    </section>

    <section class="login-panel">
      <div class="panel-inner">
        <h2>商家登录</h2>
        <p class="panel-sub">使用入驻申请时填写的账号登录</p>
        <el-form label-position="top" @submit.prevent="submit">
          <el-form-item label="商家账号">
            <el-input v-model="form.username" size="large" placeholder="请输入账号" :prefix-icon="User" />
          </el-form-item>
          <el-form-item label="密码">
            <el-input v-model="form.password" size="large" type="password" show-password placeholder="请输入密码" :prefix-icon="Lock" @keyup.enter="submit" />
          </el-form-item>
          <el-button type="primary" size="large" style="width: 100%; margin-top: 4px" :loading="loading" @click="submit">
            登录
          </el-button>
        </el-form>
        <div class="panel-links">
          <RouterLink to="/apply">还没有店铺？提交入驻申请 →</RouterLink>
        </div>
        <div class="panel-hint">开发环境种子账号：merchant01 / 123456（奥洛数码旗舰店）</div>
      </div>
    </section>
  </div>
</template>

<style scoped>
.login-page { display: grid; grid-template-columns: 1.05fr 1fr; min-height: 100vh; background: #fff; }
.login-intro { background: #141918; color: #cfd6d1; padding: 44px 56px; display: flex; flex-direction: column; position: relative; overflow: hidden; }
.login-intro::after { content: ''; position: absolute; width: 520px; height: 520px; right: -180px; bottom: -200px; border: 1px solid rgba(232, 85, 47, .28); border-radius: 50%; }
.login-intro::before { content: ''; position: absolute; width: 360px; height: 360px; right: -100px; bottom: -120px; border: 1px solid rgba(255, 255, 255, .08); border-radius: 50%; }
.intro-brand { display: flex; align-items: center; gap: 12px; }
.intro-brand .mark { width: 38px; height: 38px; border-radius: 10px; background: var(--accent); color: #fff; display: grid; place-items: center; font-weight: 800; font-size: 19px; }
.ib-t { color: #fff; font-weight: 700; font-size: 17px; }
.ib-s { color: #6f7a74; font-size: 10px; letter-spacing: .16em; }
.intro-copy { margin-top: 14vh; }
.eyebrow { color: var(--accent); font-size: 11px; letter-spacing: .22em; font-weight: 700; }
.intro-copy h1 { color: #fff; font-size: 50px; line-height: 1.1; letter-spacing: -.03em; margin: 14px 0 16px; }
.intro-copy p { color: #9aa39d; font-size: 14px; margin: 0; }
.intro-list { list-style: none; padding: 0; margin: 44px 0 0; display: grid; gap: 12px; }
.intro-list li { font-size: 13px; color: #9aa39d; display: flex; gap: 10px; align-items: center; }
.intro-list li::before { content: ''; width: 5px; height: 5px; border-radius: 50%; background: var(--accent); }
.intro-foot { margin-top: auto; color: #5c6661; font-size: 11px; letter-spacing: .08em; }
.login-panel { display: grid; place-items: center; padding: 40px; }
.panel-inner { width: 100%; max-width: 380px; }
.panel-inner h2 { font-size: 28px; margin: 0 0 6px; letter-spacing: -.02em; }
.panel-sub { color: var(--muted); font-size: 13px; margin: 0 0 26px; }
.panel-links { margin-top: 18px; font-size: 13px; }
.panel-links a { color: var(--accent); }
.panel-hint { margin-top: 28px; color: var(--meta); font-size: 12px; }
@media (max-width: 960px) { .login-intro { display: none; } .login-page { grid-template-columns: 1fr; } }
</style>
