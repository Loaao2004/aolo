<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { ElMessage } from 'element-plus'
import { useRouter } from 'vue-router'
import { createStore, getStore, updateStore } from '@/api/store'
import { listProducts, uploadImage } from '@/api/products'
import type { StoreInfo } from '@/api/types'
import MIcon from '@/components/MIcon.vue'

const router = useRouter()
const store = ref<StoreInfo | null>(null)
const loading = ref(false)
const saving = ref(false)
const uploading = ref(false)
const updatedAt = ref('')
const onSaleCount = ref(0)

const form = ref({
  storeName: '',
  description: '',
  status: 'OPEN',
  shippingFee: 0,
  freeShippingThreshold: 0,
  logo: '',
})

const isOpen = computed(() => form.value.status === 'OPEN')
const initial = computed(() => (form.value.storeName || '店').slice(0, 1))

async function fill() {
  loading.value = true
  try {
    store.value = await getStore()
    const s = store.value
    form.value = {
      storeName: s?.storeName || '',
      description: s?.description || '',
      status: s?.status || 'OPEN',
      shippingFee: Number(s?.shippingFee ?? 0),
      freeShippingThreshold: Number(s?.freeShippingThreshold ?? 0),
      logo: s?.logo || '',
    }
  } finally {
    loading.value = false
  }
}

async function loadStats() {
  try {
    const res = await listProducts({ saleStatus: 'ON_SALE', pageNum: 1, pageSize: 1 })
    onSaleCount.value = res.total || 0
  } catch { onSaleCount.value = 0 }
}

onMounted(async () => {
  await Promise.all([fill(), loadStats()])
})

function toggleOpen() {
  form.value.status = isOpen.value ? 'CLOSED' : 'OPEN'
}

async function onLogoChange(e: Event) {
  const file = (e.target as HTMLInputElement).files?.[0]
  if (!file) return
  if (!/\.(jpe?g|png|webp)$/i.test(file.name)) {
    ElMessage.error('仅支持 jpg / png / webp 图片')
    return
  }
  if (file.size > 5 * 1024 * 1024) {
    ElMessage.error('图片不能超过 5MB')
    return
  }
  uploading.value = true
  try {
    const r = await uploadImage(file)
    form.value.logo = r.url
    ElMessage.success('图片已上传，保存后生效')
  } finally {
    uploading.value = false
  }
  ;(e.target as HTMLInputElement).value = ''
}

function clearLogo() {
  form.value.logo = ''
}

function routerPushHome() {
  router.push('/')
}

async function save(kind: 'base' | 'config') {
  if (!form.value.storeName.trim()) {
    ElMessage.warning('请填写店铺名称')
    return
  }
  saving.value = true
  try {
    if (kind === 'base') {
      if (store.value) {
        await updateStore({ storeName: form.value.storeName.trim(), description: form.value.description, logo: form.value.logo || undefined })
      } else {
        await createStore({ storeName: form.value.storeName.trim(), description: form.value.description, logo: form.value.logo || undefined })
      }
      ElMessage.success('店铺资料已保存')
    } else {
      await updateStore({
        status: form.value.status,
        shippingFee: Number(form.value.shippingFee) || 0,
        freeShippingThreshold: Number(form.value.freeShippingThreshold) || 0,
      })
      ElMessage.success('营业与运费设置已保存')
    }
    updatedAt.value = new Date().toLocaleTimeString('zh-CN', { hour12: false }).slice(0, 5)
    await fill()
  } finally {
    saving.value = false
  }
}

function reset() {
  fill()
  ElMessage.info('已恢复为上次保存的内容')
}
</script>

<template>
  <div class="page-head">
    <div>
      <h1 class="page-title">店铺设置</h1>
      <p class="page-desc">店铺资料会展示在商品详情页与店铺主页，修改后立即生效。</p>
    </div>
    <div class="page-head-actions">
      <span v-if="updatedAt" class="tag">上次保存 {{ updatedAt }}</span>
      <button class="btn btn-outline btn-sm" type="button" @click="routerPushHome">
        <MIcon name="eye" />查看店铺主页
      </button>
    </div>
  </div>

  <div class="store-layout">
    <form class="card" @submit.prevent>
      <div class="card-head">
        <h2 class="card-title">店铺资料 <span>带 * 为必填项</span></h2>
        <span class="tag" :class="isOpen ? 'ok' : 'gray'">{{ isOpen ? '营业中' : '已打烊' }}</span>
      </div>
      <div class="card-body">
        <div class="form-section">
          <div class="form-section-title">基础信息</div>
          <div class="form-grid">
            <div class="field">
              <label for="store-name">店铺名称 <em>*</em></label>
              <input id="store-name" v-model="form.storeName" class="input" type="text" maxlength="30" placeholder="4–30 个字符" />
              <div class="hint">展示在商品详情页店铺栏</div>
            </div>
            <div class="field">
              <label>营业状态</label>
              <label class="switch">
                <input type="checkbox" :checked="isOpen" @change="toggleOpen" />
                <span class="switch-track" aria-hidden="true"></span>
                <span class="switch-state">{{ isOpen ? '营业中 · 可正常接单' : '已打烊 · 暂不接单' }}</span>
              </label>
              <div class="hint">打烊后商品仍可浏览，但无法下单</div>
            </div>
            <div class="field form-row">
              <label for="store-desc">店铺简介 <span class="counter">{{ form.description.length }} / 200</span></label>
              <textarea id="store-desc" v-model="form.description" class="textarea" maxlength="200" />
              <div class="hint">建议说明产地、选品标准，会展示在店铺主页</div>
            </div>
          </div>
        </div>

        <div class="form-section">
          <div class="form-section-title">营业与运费</div>
          <div class="form-grid">
            <div class="field">
              <label for="store-fee">默认运费</label>
              <div class="input-suffix">
                <input id="store-fee" v-model.number="form.shippingFee" class="input" type="number" min="0" step="0.01" />
                <span>元</span>
              </div>
              <div class="hint">未满包邮门槛时收取的运费</div>
            </div>
            <div class="field">
              <label for="store-free">包邮门槛</label>
              <div class="input-suffix">
                <input id="store-free" v-model.number="form.freeShippingThreshold" class="input" type="number" min="0" step="0.01" />
                <span>元</span>
              </div>
              <div class="hint">订单商品金额满此金额自动包邮，填 0 表示不包邮</div>
            </div>
          </div>
        </div>

        <div class="form-actions">
          <button class="btn btn-primary" type="button" :disabled="saving" @click="save('base')">{{ saving ? '保存中…' : '保存修改' }}</button>
          <button class="btn btn-outline" type="button" :disabled="saving" @click="save('config')">保存营业与运费</button>
          <button class="btn btn-ghost" type="button" @click="reset">重置</button>
          <span class="hint">修改店铺名称需平台复核，约 1 个工作日</span>
        </div>
      </div>
    </form>

    <div class="dash-col">
      <section class="card preview-card" aria-labelledby="preview-title">
        <div class="card-head">
          <h2 class="card-title" id="preview-title">店铺封面与 Logo</h2>
          <span class="tag">预览</span>
        </div>
        <div class="cover-preview">
          <img v-if="form.logo" :src="form.logo" alt="店铺 Logo 预览" />
          <div v-else class="cover-fallback">{{ initial }}</div>
          <span class="cover-badge"><i></i>{{ isOpen ? '营业中' : '已打烊' }}</span>
        </div>
        <div class="logo-preview" aria-hidden="true">
          <img v-if="form.logo" :src="form.logo" alt="" />
          <template v-else>{{ initial }}</template>
        </div>
        <div class="preview-body">
          <div class="preview-name">{{ form.storeName || '未命名店铺' }}</div>
          <p class="preview-desc">{{ form.description || '还没有填写店铺简介' }}</p>
          <div class="preview-stats">
            <div><b class="num">{{ onSaleCount }}</b><span>在售商品</span></div>
            <div><b class="num">¥{{ form.shippingFee }}</b><span>默认运费</span></div>
            <div><b class="num">¥{{ form.freeShippingThreshold }}</b><span>包邮门槛</span></div>
          </div>
          <div class="preview-note">
            建议上传 1:1、≥ 400 px 的 Logo；未上传时展示店铺名称首字占位。
          </div>
          <div class="panel-actions" style="margin-top: 12px">
            <label class="btn btn-outline btn-sm btn-block" style="cursor: pointer">
              <MIcon name="upload" />{{ uploading ? '上传中…' : '上传 Logo' }}
              <input type="file" accept="image/jpeg,image/png,image/webp" hidden @change="onLogoChange" />
            </label>
            <button v-if="form.logo" class="btn btn-ghost btn-sm btn-block" type="button" @click="clearLogo">移除 Logo</button>
          </div>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.cover-fallback {
  width: 100%;
  height: 100%;
  display: flex;
  align-items: center;
  justify-content: center;
  font-family: var(--font-display);
  font-size: 64px;
  color: #fff;
  background: linear-gradient(135deg, #e35d2f, #b7791f);
}
.logo-preview img {
  width: 100%;
  height: 100%;
  object-fit: cover;
  border-radius: 14px;
}
</style>
