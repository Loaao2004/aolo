<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { createStore, updateStore } from '@/api/store'
import { useAuthStore } from '@/stores/auth'
import type { StoreInfo } from '@/api/types'

const auth = useAuthStore()
const loading = ref(false)
const saving = ref(false)
const store = ref<StoreInfo | null>(null)
const form = reactive({ storeName: '', logo: '', description: '' })

const isCreate = computed(() => !store.value)
const statusLabel = computed(() => (store.value?.status === 'OPEN' ? '正常营业' : store.value?.status === 'CLOSED' ? '已打烊' : '已停用'))

function fill(data: StoreInfo | null) {
  store.value = data
  if (data) {
    form.storeName = data.storeName
    form.logo = data.logo || ''
    form.description = data.description || ''
  }
}

onMounted(async () => {
  loading.value = true
  try {
    fill(await auth.loadStore())
  } finally {
    loading.value = false
  }
})

async function save() {
  if (!form.storeName.trim()) {
    ElMessage.warning('请填写店铺名称')
    return
  }
  saving.value = true
  try {
    const payload = {
      storeName: form.storeName.trim(),
      logo: form.logo.trim() || undefined,
      description: form.description.trim() || undefined,
    }
    const data = isCreate.value
      ? await createStore(payload)
      : await updateStore(payload)
    fill(data)
    auth.store = data
    ElMessage.success(isCreate.value ? '店铺创建成功' : '店铺信息已保存')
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
      <h1>店铺设置</h1>
      <p>{{ isCreate ? '你的商家账号还没有店铺，先创建一家店铺，商品与订单都会挂在店铺下。' : '店铺信息会展示在买家端的店铺页。' }}</p>
    </div>

    <div v-loading="loading" class="grid-2" style="align-items: start">
      <div class="card">
        <h2>{{ isCreate ? '创建店铺' : '店铺资料' }}</h2>
        <el-form label-position="top" @submit.prevent="save">
          <el-form-item label="店铺名称" required>
            <el-input v-model="form.storeName" placeholder="例如：山野咖啡旗舰店" maxlength="30" show-word-limit />
          </el-form-item>
          <el-form-item label="店铺 Logo（图片 URL）">
            <el-input v-model="form.logo" placeholder="https://... 或 /uploads/..." />
          </el-form-item>
          <el-form-item label="店铺简介">
            <el-input v-model="form.description" type="textarea" :rows="4" maxlength="200" show-word-limit placeholder="一句话介绍你的店铺与主营类目" />
          </el-form-item>
          <el-button type="primary" :loading="saving" @click="save">
            {{ isCreate ? '创建店铺' : '保存修改' }}
          </el-button>
        </el-form>
      </div>

      <div>
        <div class="card">
          <h2>店铺状态</h2>
          <div v-if="store" class="kv">
            <div class="kv-row"><span>店铺 ID</span><b class="mono">{{ store.id }}</b></div>
            <div class="kv-row"><span>状态</span><span class="status-pill" :class="store.status === 'OPEN' ? 'ok' : 'bad'">● {{ statusLabel }}</span></div>
            <div class="kv-row"><span>创建时间</span><b>{{ store.createTime?.replace('T', ' ').slice(0, 16) }}</b></div>
            <div class="kv-row"><span>最近更新</span><b>{{ store.updateTime?.replace('T', ' ').slice(0, 16) }}</b></div>
          </div>
          <div v-else class="empty-state" style="padding: 28px 0">
            <h3>还没有店铺</h3>
            <p>填写左侧表单即可创建</p>
          </div>
        </div>

        <div class="card">
          <h2>接下来</h2>
          <div class="next-list">
            <RouterLink to="/products" class="next-item">
              <div><b>发布商品</b><small>创建 SPU / SKU，提交平台审核</small></div>
              <span>T-1204-02 →</span>
            </RouterLink>
            <RouterLink to="/orders" class="next-item">
              <div><b>处理订单</b><small>查看待发货订单并发货</small></div>
              <span>T-1204-03 →</span>
            </RouterLink>
          </div>
        </div>
      </div>
    </div>
  </div>
</template>

<style scoped>
.kv { display: grid; gap: 10px; }
.kv-row { display: flex; justify-content: space-between; font-size: 13px; color: var(--muted); padding-bottom: 10px; border-bottom: 1px dashed var(--border); }
.kv-row:last-child { border-bottom: none; padding-bottom: 0; }
.kv-row b { color: var(--fg); font-weight: 600; }
.next-list { display: grid; gap: 10px; }
.next-item { display: flex; justify-content: space-between; align-items: center; padding: 12px 14px; border: 1px solid var(--border); border-radius: 10px; transition: border-color .15s; }
.next-item:hover { border-color: var(--accent); }
.next-item b { display: block; font-size: 13.5px; }
.next-item small { color: var(--muted); font-size: 12px; }
.next-item span { color: var(--accent); font-size: 12px; }
</style>
