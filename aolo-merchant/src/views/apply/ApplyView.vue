<script setup lang="ts">
import { reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { applyMerchant } from '@/api/store'
import type { ApplyResult } from '@/api/types'

const loading = ref(false)
const result = ref<ApplyResult | null>(null)
const form = reactive({
  merchantName: '',
  contactName: '',
  contactPhone: '',
  username: '',
  password: '',
  confirmPassword: '',
  licenseNo: '',
})

const rules = {
  contactPhone: /^1\d{10}$/,
}

async function submit() {
  if (!form.merchantName.trim() || !form.contactName.trim() || !form.username.trim() || !form.password) {
    ElMessage.warning('请填写商家名称、联系人、账号和密码')
    return
  }
  if (!rules.contactPhone.test(form.contactPhone)) {
    ElMessage.warning('请输入 11 位手机号')
    return
  }
  if (form.password.length < 6) {
    ElMessage.warning('密码至少 6 位')
    return
  }
  if (form.password !== form.confirmPassword) {
    ElMessage.warning('两次输入的密码不一致')
    return
  }
  loading.value = true
  try {
    result.value = await applyMerchant({
      merchantName: form.merchantName.trim(),
      contactName: form.contactName.trim(),
      contactPhone: form.contactPhone,
      username: form.username.trim(),
      password: form.password,
      licenseNo: form.licenseNo.trim() || undefined,
    })
  } catch {
    /* interceptor 已提示 */
  } finally {
    loading.value = false
  }
}
</script>

<template>
  <div class="apply-page">
    <div class="apply-box">
      <div class="apply-head">
        <RouterLink to="/login" class="back">← 返回登录</RouterLink>
        <h1>Aolo 商家入驻</h1>
        <p>提交后由平台审核，通常 1 个工作日内完成。审核通过后用申请账号登录创建店铺。</p>
      </div>

      <div v-if="result" class="apply-done">
        <div class="done-icon">✓</div>
        <h2>入驻申请已提交</h2>
        <p>申请编号 <b class="mono">{{ result.applyNo }}</b>，当前状态 <span class="status-pill warn">审核中</span></p>
        <div class="notice info" style="margin: 18px 0">
          审核通过后，用账号 <b>{{ form.username }}</b> 登录商家中心创建店铺；若被驳回，平台会注明原因，可修改后重新申请。
        </div>
        <RouterLink to="/login"><el-button type="primary">去登录</el-button></RouterLink>
      </div>

      <el-form v-else label-position="top" class="apply-form" @submit.prevent="submit">
        <h3>商家信息</h3>
        <div class="grid-2">
          <el-form-item label="商家名称" required>
            <el-input v-model="form.merchantName" placeholder="例如：山野咖啡" />
          </el-form-item>
          <el-form-item label="营业执照号">
            <el-input v-model="form.licenseNo" placeholder="选填" />
          </el-form-item>
        </div>
        <div class="grid-2">
          <el-form-item label="联系人" required>
            <el-input v-model="form.contactName" placeholder="真实姓名" />
          </el-form-item>
          <el-form-item label="联系电话" required>
            <el-input v-model="form.contactPhone" placeholder="11 位手机号" maxlength="11" />
          </el-form-item>
        </div>

        <h3>登录账号</h3>
        <div class="grid-2">
          <el-form-item label="账号" required>
            <el-input v-model="form.username" placeholder="字母/数字，登录用" />
          </el-form-item>
          <div />
          <el-form-item label="密码" required>
            <el-input v-model="form.password" type="password" show-password placeholder="至少 6 位" />
          </el-form-item>
          <el-form-item label="确认密码" required>
            <el-input v-model="form.confirmPassword" type="password" show-password placeholder="再输一次" />
          </el-form-item>
        </div>

        <div class="notice info" style="margin-bottom: 16px">
          提交后账号会被锁定为待审核状态，审核通过前无法登录商家中心。
        </div>
        <el-button type="primary" size="large" :loading="loading" style="width: 100%" @click="submit">
          提交入驻申请
        </el-button>
      </el-form>
    </div>
  </div>
</template>

<style scoped>
.apply-page { min-height: 100vh; background: var(--bg); padding: 40px 20px; }
.apply-box { max-width: 720px; margin: 0 auto; background: #fff; border: 1px solid var(--border); border-radius: 16px; padding: 34px 38px; box-shadow: var(--shadow); }
.apply-head .back { color: var(--muted); font-size: 12.5px; }
.apply-head h1 { margin: 16px 0 6px; font-size: 30px; letter-spacing: -.02em; }
.apply-head p { margin: 0 0 26px; color: var(--muted); font-size: 13px; line-height: 1.7; }
.apply-form h3 { font-size: 14px; margin: 18px 0 12px; padding-top: 14px; border-top: 1px solid var(--border); }
.apply-form h3:first-of-type { border-top: none; padding-top: 0; margin-top: 0; }
.apply-done { text-align: center; padding: 24px 0 8px; }
.done-icon { width: 52px; height: 52px; margin: 0 auto 14px; border-radius: 50%; background: var(--green-soft); color: var(--green); display: grid; place-items: center; font-size: 24px; font-weight: 700; }
.apply-done h2 { margin: 0 0 8px; font-size: 22px; }
.apply-done p { color: var(--muted); margin: 0; }
</style>
