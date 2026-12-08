<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { ElMessage, type FormInstance, type FormRules } from 'element-plus'
import { changePassword } from '@/api/auth'
import { useAuthStore } from '@/stores/auth'
import { formatDateTime } from '@/utils/format'

const auth = useAuthStore()
const formRef = ref<FormInstance>()
const saving = ref(false)

const form = reactive({ oldPassword: '', newPassword: '', confirmPassword: '' })

const rules: FormRules = {
  oldPassword: [{ required: true, message: '请输入当前密码', trigger: 'blur' }],
  newPassword: [
    { required: true, message: '请输入新密码', trigger: 'blur' },
    { min: 6, max: 32, message: '密码长度 6-32 位', trigger: 'blur' },
  ],
  confirmPassword: [
    { required: true, message: '请再次输入新密码', trigger: 'blur' },
    {
      validator: (_r, value, callback) => {
        if (value !== form.newPassword) callback(new Error('两次输入的密码不一致'))
        else callback()
      },
      trigger: 'blur',
    },
  ],
}

const roleLabel = computed(() => {
  const labels: Record<string, string> = {
    SUPER_ADMIN: '超级管理员',
    PLATFORM_ADMIN: '平台运营',
    PLATFORM_AUDITOR: '审核专员',
  }
  const key = auth.user?.roleKey ?? ''
  return auth.user?.roleName ?? labels[key] ?? key ?? '—'
})

async function submit() {
  if (!formRef.value) return
  const valid = await formRef.value.validate().catch(() => false)
  if (!valid) return
  saving.value = true
  try {
    await changePassword({ oldPassword: form.oldPassword, newPassword: form.newPassword })
    ElMessage.success('密码已更新，下次登录使用新密码')
    form.oldPassword = ''
    form.newPassword = ''
    form.confirmPassword = ''
    formRef.value.resetFields()
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="page">
    <header class="page-head">
      <div>
        <span class="eyebrow">Account</span>
        <h1 class="page-title">个人中心</h1>
      </div>
    </header>

    <div class="cards">
      <section class="card">
        <p class="section-label">账号信息</p>
        <div class="profile">
          <span class="avatar">{{ (auth.user?.username ?? 'U').slice(0, 1).toUpperCase() }}</span>
          <div>
            <div class="name">{{ auth.user?.username ?? '未登录' }}</div>
            <div class="role">{{ roleLabel }}</div>
          </div>
        </div>
        <div class="form-grid" style="margin-top: 20px">
          <div><div class="field-k">用户 ID</div><div class="field-v mono">{{ auth.user?.id ?? '—' }}</div></div>
          <div><div class="field-k">账号状态</div><div class="field-v">{{ auth.user?.status === 'NORMAL' ? '正常' : auth.user?.status ?? '—' }}</div></div>
          <div><div class="field-k">角色</div><div class="field-v mono">{{ auth.user?.roleName ?? '—' }} · {{ auth.user?.roleKey ?? '—' }}</div></div>
          <div><div class="field-k">创建时间</div><div class="field-v mono">{{ formatDateTime(auth.user?.createTime) }}</div></div>
        </div>
      </section>

      <section class="card">
        <p class="section-label">修改密码</p>
        <el-form ref="formRef" :model="form" :rules="rules" label-position="top" style="max-width: 360px">
          <el-form-item label="当前密码" prop="oldPassword">
            <el-input v-model="form.oldPassword" type="password" show-password autocomplete="current-password" />
          </el-form-item>
          <el-form-item label="新密码" prop="newPassword">
            <el-input v-model="form.newPassword" type="password" show-password autocomplete="new-password" />
          </el-form-item>
          <el-form-item label="确认新密码" prop="confirmPassword">
            <el-input v-model="form.confirmPassword" type="password" show-password autocomplete="new-password" />
          </el-form-item>
          <el-button type="primary" :loading="saving" @click="submit">保存新密码</el-button>
        </el-form>
        <p class="tip">修改后当前登录态保留，其他设备需要重新登录。</p>
      </section>
    </div>
  </div>
</template>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: minmax(0, 1.1fr) minmax(0, 0.9fr);
  gap: 16px;
  margin-top: 20px;
}

.card {
  padding: 24px;
  border: 1px solid var(--border);
  border-radius: var(--radius-md);
  background: var(--surface);
}

.profile {
  display: flex;
  align-items: center;
  gap: 14px;
}

.avatar {
  display: grid;
  place-items: center;
  width: 48px;
  height: 48px;
  border-radius: 12px;
  background: var(--accent-soft);
  border: 1px solid rgba(4, 159, 217, 0.35);
  color: var(--accent-hover);
  font-family: var(--font-display);
  font-weight: 700;
  font-size: 20px;
}

.name {
  font-family: var(--font-display);
  font-size: 20px;
  font-weight: 600;
  color: var(--fg);
}

.role {
  font-size: 12px;
  color: var(--meta);
  letter-spacing: 0.06em;
}

.tip {
  margin: 14px 0 0;
  font-size: 12px;
  color: var(--meta);
}

@media (max-width: 1100px) {
  .cards {
    grid-template-columns: 1fr;
  }
}
</style>
