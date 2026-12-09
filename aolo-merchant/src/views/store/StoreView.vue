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
const form = reactive({ storeName: '', logo: '', description: '', shippingFee: 0, freeShippingThreshold: 0 })

const isCreate = computed(() => !store.value)
const statusLabel = computed(() => (store.value?.status === 'OPEN' ? '正常营业' : store.value?.status === 'CLOSED' ? '已打烊' : '已停用'))

const freightHint = computed(() => {
  const fee = Number(form.shippingFee || 0)
  const threshold = Number(form.freeShippingThreshold || 0)
  if (fee <= 0) return '当前全店包邮，结算时不收取运费。'
  if (threshold > 0) return `单店商品金额满 ¥${threshold.toFixed(2)} 包邮，未满收 ¥${fee.toFixed(2)} 运费。`
  return `每单收取 ¥${fee.toFixed(2)} 运费，不设包邮门槛。`
})

function freightLabel(data: StoreInfo | null) {
  if (!data) return '—'
  const fee = Number(data.shippingFee ?? 0)
  const threshold = Number(data.freeShippingThreshold ?? 0)
  if (fee <= 0) return '全店包邮'
  return threshold > 0 ? `运费 ¥${fee.toFixed(2)} · 满 ¥${threshold.toFixed(2)} 包邮` : `运费 ¥${fee.toFixed(2)}`
}

function fill(data: StoreInfo | null) {
  store.value = data
  if (data) {
    form.storeName = data.storeName
    form.logo = data.logo || ''
    form.description = data.description || ''
    form.shippingFee = Number(data.shippingFee ?? 0)
    form.freeShippingThreshold = Number(data.freeShippingThreshold ?? 0)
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

async function save(kind: 'store' | 'freight' = 'store') {
  if (!form.storeName.trim()) {
    ElMessage.warning('请填写店铺名称')
    return
  }
  if (!isCreate.value) {
    const fee = Number(form.shippingFee || 0)
    const threshold = Number(form.freeShippingThreshold || 0)
    if (fee < 0 || threshold < 0) {
      ElMessage.warning('运费与包邮门槛不能为负数')
      return
    }
  }
  saving.value = true
  try {
    const base = {
      storeName: form.storeName.trim(),
      logo: form.logo.trim() || undefined,
      description: form.description.trim() || undefined,
    }
    if (isCreate.value) {
      const data = await createStore(base)
      fill(data)
      auth.store = data
    } else {
      await updateStore({
        ...base,
        shippingFee: Number(form.shippingFee || 0),
        freeShippingThreshold: Number(form.freeShippingThreshold || 0),
      })
      // 更新接口不返回最新店铺，重新拉取，避免把本地 store 覆盖成 null
      const fresh = await auth.loadStore()
      if (fresh) {
        fill(fresh)
        auth.store = fresh
      }
    }
    ElMessage.success(isCreate.value ? '店铺创建成功' : kind === 'freight' ? '运费设置已保存' : '店铺信息已保存')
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
        <el-form label-position="top" @submit.prevent="save()">
          <el-form-item label="店铺名称" required>
            <el-input v-model="form.storeName" placeholder="例如：山野咖啡旗舰店" maxlength="30" show-word-limit />
          </el-form-item>
          <el-form-item label="店铺 Logo（图片 URL）">
            <el-input v-model="form.logo" placeholder="https://... 或 /uploads/..." />
          </el-form-item>
          <el-form-item label="店铺简介">
            <el-input v-model="form.description" type="textarea" :rows="4" maxlength="200" show-word-limit placeholder="一句话介绍你的店铺与主营类目" />
          </el-form-item>
          <el-button type="primary" :loading="saving" @click="save()">
            {{ isCreate ? '创建店铺' : '保存修改' }}
          </el-button>
        </el-form>
      </div>

      <div>
        <div v-if="!isCreate" class="card freight-card">
          <h2>运费设置</h2>
          <p class="hint">{{ freightHint }}</p>
          <el-form label-position="top">
            <div class="freight-grid">
              <el-form-item label="每单运费（元）">
                <el-input-number v-model="form.shippingFee" :min="0" :precision="2" :step="1" controls-position="right" style="width: 100%" />
              </el-form-item>
              <el-form-item label="满额包邮门槛（元）">
                <el-input-number v-model="form.freeShippingThreshold" :min="0" :precision="2" :step="1" controls-position="right" style="width: 100%" :disabled="Number(form.shippingFee || 0) <= 0" />
              </el-form-item>
            </div>
            <el-button type="primary" :loading="saving" @click="save('freight')">保存运费</el-button>
          </el-form>
        </div>

        <div class="card">
          <h2>店铺状态</h2>
          <div v-if="store" class="kv">
            <div class="kv-row"><span>店铺 ID</span><b class="mono">{{ store.id }}</b></div>
            <div class="kv-row"><span>状态</span><span class="status-pill" :class="store.status === 'OPEN' ? 'ok' : 'bad'">● {{ statusLabel }}</span></div>
            <div class="kv-row"><span>创建时间</span><b>{{ store.createTime?.replace('T', ' ').slice(0, 16) }}</b></div>
            <div class="kv-row"><span>运费</span><b>{{ freightLabel(store) }}</b></div>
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
.freight-card { margin-bottom: 16px; }
.hint { margin: 0 0 14px; color: var(--muted); font-size: 12.5px; line-height: 1.6; }
.freight-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
@media (max-width: 720px) {
  .freight-grid { grid-template-columns: 1fr; gap: 0; }
}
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
