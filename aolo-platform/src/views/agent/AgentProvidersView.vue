<script setup lang="ts">
import { onMounted, reactive, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import {
  createProvider,
  deleteProvider,
  listProviders,
  testProvider,
  toggleProvider,
  updateProvider,
  type AgentProvider,
  type AgentProviderPayload,
} from '@/api/agent'

const rows = ref<AgentProvider[]>([])
const loading = ref(false)
const testingId = ref<number | null>(null)

const dialog = reactive({
  open: false,
  mode: 'create' as 'create' | 'edit',
  saving: false,
  id: 0,
  form: {
    name: '',
    baseUrl: '',
    model: '',
    apiKey: '',
    weight: 1,
    timeoutMs: 30000,
    sortOrder: 0,
    enabled: true,
  },
})

function resetForm() {
  dialog.form = {
    name: '',
    baseUrl: '',
    model: '',
    apiKey: '',
    weight: 1,
    timeoutMs: 30000,
    sortOrder: 0,
    enabled: true,
  }
}

async function load() {
  loading.value = true
  try {
    rows.value = await listProviders()
  } finally {
    loading.value = false
  }
}

function openCreate() {
  dialog.mode = 'create'
  dialog.id = 0
  resetForm()
  dialog.open = true
}

function openEdit(row: AgentProvider) {
  dialog.mode = 'edit'
  dialog.id = row.id
  dialog.form = {
    name: row.name,
    baseUrl: row.baseUrl,
    model: row.model,
    apiKey: '',
    weight: row.weight,
    timeoutMs: row.timeoutMs,
    sortOrder: row.sortOrder,
    enabled: row.enabled,
  }
  dialog.open = true
}

async function save() {
  const form = dialog.form
  if (!form.name.trim() || !form.baseUrl.trim() || !form.model.trim()) {
    ElMessage.warning('请填写名称、Base URL 和模型')
    return
  }
  if (dialog.mode === 'create' && !form.apiKey.trim()) {
    ElMessage.warning('请填写 API Key')
    return
  }
  if (form.weight < 1 || form.weight > 10) {
    ElMessage.warning('权重需在 1～10 之间')
    return
  }
  if (form.timeoutMs < 1000 || form.timeoutMs > 120000) {
    ElMessage.warning('超时时间需在 1000～120000 毫秒之间')
    return
  }
  dialog.saving = true
  try {
    const payload: AgentProviderPayload = {
      name: form.name.trim(),
      baseUrl: form.baseUrl.trim(),
      model: form.model.trim(),
      weight: Number(form.weight) || 1,
      timeoutMs: Number(form.timeoutMs) || 30000,
      sortOrder: Number(form.sortOrder) || 0,
      enabled: form.enabled,
    }
    if (form.apiKey.trim()) {
      payload.apiKey = form.apiKey.trim()
    }
    if (dialog.mode === 'create') {
      await createProvider(payload)
      ElMessage.success('模型厂商已添加')
    } else {
      await updateProvider(dialog.id, payload)
      ElMessage.success('模型厂商已保存')
    }
    dialog.open = false
    await load()
  } finally {
    dialog.saving = false
  }
}

async function toggle(row: AgentProvider) {
  const enable = !row.enabled
  await ElMessageBox.confirm(
    enable ? `启用后该厂商会参与智能客服流量分流，确认启用「${row.name}」？` : `停用后该厂商不再接收智能客服请求，确认停用「${row.name}」？`,
    enable ? '启用模型厂商' : '停用模型厂商',
    { confirmButtonText: `确认${enable ? '启用' : '停用'}`, cancelButtonText: '取消', type: 'warning' },
  )
  await toggleProvider(row.id)
  ElMessage.success(enable ? '已启用' : '已停用')
  await load()
}

async function testConnection(row: AgentProvider) {
  testingId.value = row.id
  try {
    const result = await testProvider(row.id)
    if (result.ok) {
      ElMessage.success(`${result.message}（${result.latencyMs} ms）`)
    } else {
      ElMessage.error(`连接失败：${result.message}（${result.latencyMs} ms）`)
    }
  } finally {
    testingId.value = null
  }
}

async function remove(row: AgentProvider) {
  await ElMessageBox.confirm(`删除后不可恢复，已产生的历史会话仍会保留厂商名称快照。确认删除「${row.name}」？`, '删除模型厂商', {
    confirmButtonText: '确认删除',
    cancelButtonText: '取消',
    type: 'warning',
  })
  await deleteProvider(row.id)
  ElMessage.success('已删除')
  await load()
}

onMounted(load)
</script>

<template>
  <div class="page">
    <div class="page-head">
      <div>
        <h1>智能客服 · 模型接入</h1>
        <p class="page-sub">配置多个 OpenAI 兼容模型厂商；请求按“最少在途 + 权重”分流，故障自动切换下一家。API Key 加密存储，仅回显掩码。</p>
      </div>
      <el-button type="primary" @click="openCreate">新增厂商</el-button>
    </div>

    <div class="ai-tip">
      <span>Base URL 需包含版本前缀，例如 <code>https://api.deepseek.com/v1</code>；至少启用 1 个厂商后买家端智能客服才可回答。</span>
    </div>

    <div class="table-card" v-loading="loading">
      <el-table :data="rows" row-key="id">
        <el-table-column label="名称" min-width="140">
          <template #default="{ row }">
            <div class="title">{{ row.name }}</div>
            <div class="meta">排序 {{ row.sortOrder }}</div>
          </template>
        </el-table-column>
        <el-table-column label="模型" min-width="150">
          <template #default="{ row }"><span class="mono">{{ row.model }}</span></template>
        </el-table-column>
        <el-table-column label="Base URL" min-width="220" show-overflow-tooltip>
          <template #default="{ row }"><span class="mono">{{ row.baseUrl }}</span></template>
        </el-table-column>
        <el-table-column label="API Key" width="120">
          <template #default="{ row }"><span class="mono">{{ row.apiKeyMask }}</span></template>
        </el-table-column>
        <el-table-column label="权重" width="70">
          <template #default="{ row }"><span class="mono">{{ row.weight }}</span></template>
        </el-table-column>
        <el-table-column label="超时" width="90">
          <template #default="{ row }"><span class="mono">{{ row.timeoutMs }} ms</span></template>
        </el-table-column>
        <el-table-column label="状态" width="90">
          <template #default="{ row }">
            <span class="status-pill" :class="row.enabled ? 'ok' : 'draft'">{{ row.enabled ? '已启用' : '已停用' }}</span>
          </template>
        </el-table-column>
        <el-table-column label="更新时间" width="160">
          <template #default="{ row }"><span class="meta">{{ row.updatedAt || '—' }}</span></template>
        </el-table-column>
        <el-table-column label="操作" width="210" fixed="right">
          <template #default="{ row }">
            <button class="link" @click="openEdit(row)">编辑</button>
            <button class="link" :disabled="testingId === row.id" @click="testConnection(row)">
              {{ testingId === row.id ? '测试中…' : '测试' }}
            </button>
            <button class="link" @click="toggle(row)">{{ row.enabled ? '停用' : '启用' }}</button>
            <button class="link danger" @click="remove(row)">删除</button>
          </template>
        </el-table-column>
      </el-table>
      <div v-if="!rows.length && !loading" class="empty-hint">还没有配置模型厂商，点击右上角“新增厂商”开始接入。</div>
      <div class="pager">
        <span class="muted">共 {{ rows.length }} 个厂商</span>
      </div>
    </div>

    <el-dialog
      v-model="dialog.open"
      :title="dialog.mode === 'create' ? '新增模型厂商' : '编辑模型厂商'"
      width="560px"
      :close-on-click-modal="false"
    >
      <el-form label-position="top">
        <el-form-item label="名称" required>
          <el-input v-model="dialog.form.name" maxlength="64" placeholder="例如：DeepSeek 主力 / 通义千问备用" />
        </el-form-item>
        <el-form-item label="Base URL" required>
          <el-input v-model="dialog.form.baseUrl" placeholder="https://api.deepseek.com/v1" />
        </el-form-item>
        <el-form-item label="模型" required>
          <el-input v-model="dialog.form.model" placeholder="例如：deepseek-chat / qwen-plus" />
        </el-form-item>
        <el-form-item :label="dialog.mode === 'create' ? 'API Key' : 'API Key（留空表示不修改）'" :required="dialog.mode === 'create'">
          <el-input
            v-model="dialog.form.apiKey"
            type="password"
            show-password
            autocomplete="new-password"
            :placeholder="dialog.mode === 'create' ? '请输入 API Key' : `当前 ${rows.find((r) => r.id === dialog.id)?.apiKeyMask || '****'}，留空保持不变`"
          />
        </el-form-item>
        <div class="form-grid">
          <el-form-item label="权重（1～10）">
            <el-input-number v-model="dialog.form.weight" :min="1" :max="10" style="width: 100%" />
          </el-form-item>
          <el-form-item label="超时（毫秒）">
            <el-input-number v-model="dialog.form.timeoutMs" :min="1000" :max="120000" :step="1000" style="width: 100%" />
          </el-form-item>
          <el-form-item label="排序">
            <el-input-number v-model="dialog.form.sortOrder" :min="0" :max="9999" style="width: 100%" />
          </el-form-item>
        </div>
        <el-form-item label="状态">
          <el-switch v-model="dialog.form.enabled" active-text="启用" inactive-text="停用" />
        </el-form-item>
      </el-form>
      <template #footer>
        <el-button @click="dialog.open = false">取消</el-button>
        <el-button type="primary" :loading="dialog.saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.page-head { display: flex; align-items: flex-start; justify-content: space-between; gap: 16px; }
.page-sub { margin: 6px 0 0; color: var(--muted); font-size: 13px; max-width: 760px; line-height: 1.6; }
.ai-tip {
  margin: 14px 0 4px;
  padding: 10px 14px;
  border: 1px solid var(--line, #e6e4df);
  border-radius: 10px;
  background: var(--surface-2, #fbfaf8);
  color: var(--muted);
  font-size: 12.5px;
  line-height: 1.6;
}
.ai-tip code { color: var(--ink, #15181c); font-family: ui-monospace, SFMono-Regular, Menlo, monospace; }
.form-grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 12px; }
.empty-hint { padding: 18px 4px 4px; text-align: center; color: var(--muted); font-size: 13px; }
.link:disabled { opacity: 0.5; cursor: not-allowed; }
</style>
