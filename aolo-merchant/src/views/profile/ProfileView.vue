<script setup lang="ts">
import { reactive, ref } from 'vue'
import { useRoute } from 'vue-router'
import { ElMessage } from 'element-plus'
import { useAuthStore } from '@/stores/auth'
import { changePassword } from '@/api/auth'

const route = useRoute()
const auth = useAuthStore()
const saving = ref(false)
const pwd = reactive({ oldPassword: '', newPassword: '', confirm: '' })

async function submitPassword() {
  if (!pwd.oldPassword || !pwd.newPassword) {
    ElMessage.warning('请填写旧密码和新密码')
    return
  }
  if (pwd.newPassword.length < 6) {
    ElMessage.warning('新密码至少 6 位')
    return
  }
  if (pwd.newPassword !== pwd.confirm) {
    ElMessage.warning('两次输入的新密码不一致')
    return
  }
  saving.value = true
  try {
    await changePassword({ oldPassword: pwd.oldPassword, newPassword: pwd.newPassword })
    ElMessage.success('密码已修改，请重新登录')
    await auth.logout()
    location.href = '/login'
  } catch {
    /* interceptor 已提示 */
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="page">
    <div class="page-head">
      <h1>个人中心</h1>
      <p>管理商家账号资料与登录密码。</p>
    </div>

    <div class="grid-2">
      <div class="card">
        <h2>账号资料</h2>
        <el-form label-position="top">
          <el-form-item label="商家名称">
            <el-input :model-value="auth.user?.merchantName" disabled />
          </el-form-item>
          <el-form-item label="登录账号">
            <el-input :model-value="auth.user?.username" disabled />
          </el-form-item>
          <el-form-item label="角色">
            <el-input :model-value="auth.user?.roleKey" disabled />
          </el-form-item>
          <el-form-item label="状态">
            <el-input :model-value="auth.user?.status === 'NORMAL' ? '正常' : auth.user?.status" disabled />
          </el-form-item>
        </el-form>
        <div class="notice info">资料由入驻信息生成，如需修改商家名称请联系平台运营。</div>
      </div>

      <div class="card">
        <h2>修改密码</h2>
        <el-form label-position="top" @submit.prevent="submitPassword">
          <el-form-item label="当前密码" required>
            <el-input v-model="pwd.oldPassword" type="password" show-password />
          </el-form-item>
          <el-form-item label="新密码" required>
            <el-input v-model="pwd.newPassword" type="password" show-password placeholder="至少 6 位" />
          </el-form-item>
          <el-form-item label="确认新密码" required>
            <el-input v-model="pwd.confirm" type="password" show-password />
          </el-form-item>
          <el-button type="primary" :loading="saving" @click="submitPassword">保存新密码</el-button>
        </el-form>
      </div>
    </div>
    <p style="color: var(--meta); font-size: 12px; margin-top: 14px">当前页面：{{ route.meta.title }}</p>
  </div>
</template>
