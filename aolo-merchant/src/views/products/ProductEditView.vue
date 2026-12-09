<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage } from 'element-plus'
import type { UploadRequestOptions } from 'element-plus'
import { ArrowLeft, Delete, Plus } from '@element-plus/icons-vue'
import {
  AUDIT_LABEL, createProduct, flattenLeaves, getCategoryTree, getProduct, submitAudit, updateProduct, uploadImage,
} from '@/api/products'
import type { CategoryOption } from '@/api/products'
import type { ProductSavePayload, ProductSku } from '@/api/product-types'
import { useAuthStore } from '@/stores/auth'

interface SkuRow {
  id?: number
  skuCode: string
  specText: string
  price: number
  stock: number
}

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const id = Number(route.params.id || 0)
const isEdit = computed(() => id > 0)

const loading = ref(false)
const saving = ref(false)
const categories = ref<CategoryOption[]>([])
const uploadingMain = ref(false)
const uploadingGallery = ref(false)
const previewVisible = ref(false)
const detail = ref<{ auditStatus: string; auditRemark?: string | null } | null>(null)

const form = reactive({
  name: '',
  subtitle: '',
  categoryId: undefined as number | undefined,
  mainImage: '',
  detailHtml: '',
  images: [] as string[],
  skus: [] as SkuRow[],
})

const canSubmit = computed(() => !isEdit.value || detail.value?.auditStatus === 'DRAFT' || detail.value?.auditStatus === 'REJECTED')

const previewHtml = computed(() => sanitize(form.detailHtml))

function sanitize(html: string) {
  if (!html) return ''
  return html
    .replace(/<script[\s\S]*?<\/script>/gi, '')
    .replace(/<style[\s\S]*?<\/style>/gi, '')
    .replace(/\son\w+\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)/gi, '')
    .replace(/javascript:/gi, '')
}

function uid() {
  return Math.random().toString(36).slice(2, 6).toUpperCase()
}

function newSku(): SkuRow {
  return { skuCode: `SKU${Date.now().toString(36).toUpperCase()}${uid()}`, specText: '', price: 0, stock: 0 }
}

function parseSpec(text: string): Record<string, string> | undefined {
  const map: Record<string, string> = {}
  text.split(/[\/,，;；]/).forEach((part) => {
    const m = part.split(/[:：]/)
    if (m.length >= 2) {
      const k = m[0].trim()
      const v = m.slice(1).join(':').trim()
      if (k && v) map[k] = v
    }
  })
  return Object.keys(map).length ? map : undefined
}

onMounted(async () => {
  loading.value = true
  try {
    if (!auth.store) await auth.loadStore()
    categories.value = flattenLeaves(await getCategoryTree())
    if (isEdit.value) {
      const data = await getProduct(id)
      form.name = data.name
      form.subtitle = data.subtitle || ''
      form.categoryId = data.categoryId
      form.mainImage = data.mainImage || ''
      form.detailHtml = data.detailHtml || ''
      form.images = (data.images || []).map((i) => i.url)
      form.skus = (data.skus || []).map((s: ProductSku) => ({
        id: s.id,
        skuCode: s.skuCode,
        specText: s.specText || '',
        price: s.price,
        stock: s.stock,
      }))
      detail.value = { auditStatus: data.auditStatus, auditRemark: data.auditRemark }
    } else {
      form.skus = [newSku()]
    }
  } catch {
    /* interceptor 已提示 */
  } finally {
    loading.value = false
  }
})

async function onMainUpload(options: UploadRequestOptions) {
  uploadingMain.value = true
  try {
    const res = await uploadImage(options.file)
    form.mainImage = res.url
    options.onSuccess(res)
  } catch (e) {
    options.onError(e as any)
  } finally {
    uploadingMain.value = false
  }
}

async function onGalleryUpload(options: UploadRequestOptions) {
  uploadingGallery.value = true
  try {
    const res = await uploadImage(options.file)
    form.images.push(res.url)
    options.onSuccess(res)
  } catch (e) {
    options.onError(e as any)
  } finally {
    uploadingGallery.value = false
  }
}

function addSku() {
  form.skus.push(newSku())
}

function removeSku(index: number) {
  if (form.skus.length <= 1) {
    ElMessage.warning('至少保留一个 SKU')
    return
  }
  form.skus.splice(index, 1)
}

function validate(): string | null {
  if (!form.name.trim()) return '请填写商品名称'
  if (!form.categoryId) return '请选择商品分类（末级分类）'
  if (!form.skus.length) return '至少添加一个 SKU'
  const codes = new Set<string>()
  for (const [i, sku] of form.skus.entries()) {
    if (!sku.skuCode.trim()) return `第 ${i + 1} 个 SKU 缺少编码`
    if (codes.has(sku.skuCode.trim())) return `SKU 编码重复：${sku.skuCode}`
    codes.add(sku.skuCode.trim())
    if (!(sku.price > 0)) return `第 ${i + 1} 个 SKU 价格必须大于 0`
    if (sku.stock < 0) return `第 ${i + 1} 个 SKU 库存不能为负`
  }
  return null
}

async function save(submitAfter = false) {
  const err = validate()
  if (err) {
    ElMessage.warning(err)
    return
  }
  const payload: ProductSavePayload = {
    name: form.name.trim(),
    subtitle: form.subtitle.trim() || undefined,
    categoryId: form.categoryId as number,
    mainImage: form.mainImage || undefined,
    detailHtml: form.detailHtml || undefined,
    images: form.images.map((url, i) => ({ url, sort: i })),
    skus: form.skus.map((s) => ({
      id: s.id,
      skuCode: s.skuCode.trim(),
      specText: s.specText.trim() || undefined,
      specJson: parseSpec(s.specText),
      price: Number(s.price),
      stock: Number(s.stock),
    })),
  }
  saving.value = true
  try {
    if (isEdit.value) {
      await updateProduct(id, payload)
      if (submitAfter) {
        await submitAudit(id)
        ElMessage.success('已提交审核')
      } else {
        ElMessage.success('商品已保存')
      }
    } else {
      const res = await createProduct(payload)
      if (submitAfter) {
        await submitAudit(res.productId)
        ElMessage.success('商品已创建并提交审核')
      } else {
        ElMessage.success('商品已创建')
      }
    }
    router.push('/products')
  } catch {
    /* interceptor 已提示 */
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div class="page" v-loading="loading">
    <div class="edit-head">
      <a class="back" @click="router.push('/products')"><el-icon><ArrowLeft /></el-icon> 返回商品列表</a>
      <div class="head-row">
        <div>
          <h1>{{ isEdit ? '编辑商品' : '发布商品' }}</h1>
          <p>{{ isEdit ? `商品 ID ${id}` : '填写基础信息、图片与全部 SKU，保存后可再提交审核。' }}</p>
        </div>
        <div class="head-actions">
          <span v-if="detail" class="status-pill" :class="detail.auditStatus === 'APPROVED' ? 'ok' : detail.auditStatus === 'REJECTED' ? 'bad' : 'warn'">
            {{ AUDIT_LABEL[detail.auditStatus] || detail.auditStatus }}
          </span>
          <el-button @click="router.push('/products')">取消</el-button>
          <el-button v-if="canSubmit" :loading="saving" @click="save(true)">
            {{ detail?.auditStatus === 'REJECTED' ? '重新提交' : '提交审核' }}
          </el-button>
          <el-button type="primary" :loading="saving" @click="save(false)">保存商品</el-button>
        </div>
      </div>
      <div v-if="detail?.auditRemark" class="notice warn" style="margin-top: 12px">
        平台驳回原因：{{ detail.auditRemark }}。修改后点「保存商品」，再点「重新提交」。
      </div>
    </div>

    <div class="edit-grid">
      <div>
        <div class="card">
          <h2>基础信息</h2>
          <el-form label-position="top">
            <el-form-item label="商品名称" required>
              <el-input v-model="form.name" maxlength="200" show-word-limit placeholder="例如：奥洛 X Pro Max 智能手机" />
            </el-form-item>
            <el-form-item label="副标题">
              <el-input v-model="form.subtitle" maxlength="255" show-word-limit placeholder="一句话卖点，展示在商品名下方" />
            </el-form-item>
            <el-form-item label="商品分类" required>
              <el-select v-model="form.categoryId" filterable placeholder="选择末级分类" style="width: 100%">
                <el-option v-for="c in categories" :key="c.id" :label="c.label" :value="c.id" />
              </el-select>
            </el-form-item>
          </el-form>
        </div>

        <div class="card">
          <div class="card-head">
            <h2>商品详情</h2>
            <el-button text @click="previewVisible = true">预览</el-button>
          </div>
          <el-input v-model="form.detailHtml" type="textarea" :rows="8" placeholder="支持 HTML，例如 <p>6.7 英寸高刷屏，5000mAh 大电池。</p>" />
          <p class="hint">详情会在买家端脱敏后渲染，避免粘贴 script 与内联事件。</p>
        </div>

        <div class="card">
          <div class="card-head">
            <h2>SKU 列表</h2>
            <el-button text type="primary" :icon="Plus" @click="addSku">添加 SKU</el-button>
          </div>
          <div class="sku-table">
            <div class="sku-row sku-head">
              <span>规格（存储:128GB / 颜色:黑色）</span>
              <span>SKU 编码</span>
              <span>价格（元）</span>
              <span>库存</span>
              <span />
            </div>
            <div v-for="(sku, index) in form.skus" :key="index" class="sku-row">
              <el-input v-model="sku.specText" placeholder="存储:128GB / 颜色:黑色" />
              <el-input v-model="sku.skuCode" placeholder="唯一编码" />
              <el-input-number v-model="sku.price" :min="0.01" :precision="2" :step="10" controls-position="right" style="width: 100%" />
              <el-input-number v-model="sku.stock" :min="0" :step="1" controls-position="right" style="width: 100%" />
              <el-button text type="danger" :icon="Delete" @click="removeSku(index)" />
            </div>
          </div>
          <p class="hint">规格写法 `键:值`，多个规格用 `/` 分隔；不填则作为无规格商品。</p>
        </div>
      </div>

      <div>
        <div class="card">
          <h2>主图</h2>
          <el-upload :show-file-list="false" :http-request="onMainUpload" accept="image/*">
            <div class="upload-main" v-loading="uploadingMain">
              <img v-if="form.mainImage" :src="form.mainImage" alt="主图" />
              <div v-else class="upload-empty"><el-icon><Plus /></el-icon><span>上传主图</span></div>
            </div>
          </el-upload>
          <el-input v-model="form.mainImage" size="small" placeholder="或直接粘贴图片 URL" style="margin-top: 10px" />
        </div>

        <div class="card">
          <h2>商品图集</h2>
          <div class="gallery">
            <div v-for="(url, i) in form.images" :key="url + i" class="gallery-item">
              <img :src="url" alt="" />
              <span class="gallery-del" @click="form.images.splice(i, 1)">×</span>
            </div>
            <el-upload :show-file-list="false" :http-request="onGalleryUpload" accept="image/*" multiple>
              <div class="gallery-add" v-loading="uploadingGallery"><el-icon><Plus /></el-icon></div>
            </el-upload>
          </div>
          <p class="hint">建议 3–5 张，第一张可作为详情页轮播。</p>
        </div>

        <div class="card">
          <h2>发布说明</h2>
          <ul class="tips">
            <li>保存后商品为「草稿」，需点「提交审核」才进入待审核；平台通过后才会出现在买家端。</li>
            <li>审核通过后可在列表点「上架」；下架不删除数据。</li>
            <li>SKU 编码全平台唯一，冲突会被后端拒绝。</li>
            <li>修改分类、主图、标题或 SKU 会重新触发审核（价格与库存不触发）。</li>
          </ul>
        </div>
      </div>
    </div>

    <el-dialog v-model="previewVisible" title="详情预览" width="640px">
      <div class="detail-preview" v-html="previewHtml || '<p style=color:#999>暂无详情</p>'" />
    </el-dialog>
  </div>
</template>

<style scoped>
.edit-head { margin-bottom: 16px; }
.back { display: inline-flex; align-items: center; gap: 4px; color: var(--muted); font-size: 12.5px; cursor: pointer; margin-bottom: 12px; }
.head-row { display: flex; justify-content: space-between; align-items: flex-end; gap: 16px; }
.head-row h1 { margin: 0 0 6px; font-size: 26px; letter-spacing: -.02em; }
.head-row p { margin: 0; color: var(--muted); font-size: 13px; }
.head-actions { display: flex; align-items: center; gap: 10px; }
.edit-grid { display: grid; grid-template-columns: 1fr 320px; gap: 16px; align-items: start; }
.card-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 12px; }
.card-head h2 { margin: 0; }
.hint { color: var(--meta); font-size: 11.5px; margin: 8px 0 0; }
.sku-table { border: 1px solid var(--border); border-radius: 10px; overflow: hidden; }
.sku-row { display: grid; grid-template-columns: 1.4fr 1.1fr 120px 100px 36px; gap: 8px; align-items: center; padding: 8px 10px; border-top: 1px solid var(--border); }
.sku-row:first-child { border-top: none; }
.sku-head { background: #faf9f6; font-size: 11.5px; color: var(--muted); padding: 8px 10px; }
.upload-main { width: 100%; aspect-ratio: 1; border: 1px dashed var(--border); border-radius: 10px; overflow: hidden; display: grid; place-items: center; background: #fbfaf8; cursor: pointer; }
.upload-main img { width: 100%; height: 100%; object-fit: cover; }
.upload-empty { display: grid; place-items: center; gap: 6px; color: var(--meta); font-size: 12px; }
.upload-empty .el-icon { font-size: 22px; }
.gallery { display: grid; grid-template-columns: repeat(3, 1fr); gap: 8px; }
.gallery-item { position: relative; aspect-ratio: 1; border-radius: 8px; overflow: hidden; border: 1px solid var(--border); }
.gallery-item img { width: 100%; height: 100%; object-fit: cover; }
.gallery-del { position: absolute; top: 4px; right: 4px; width: 18px; height: 18px; border-radius: 50%; background: rgba(0,0,0,.55); color: #fff; display: grid; place-items: center; font-size: 12px; cursor: pointer; }
.gallery-add { aspect-ratio: 1; border: 1px dashed var(--border); border-radius: 8px; display: grid; place-items: center; color: var(--meta); cursor: pointer; background: #fbfaf8; }
.tips { margin: 0; padding-left: 16px; color: var(--muted); font-size: 12.5px; line-height: 1.9; }
.detail-preview { max-height: 50vh; overflow: auto; font-size: 14px; line-height: 1.8; }
@media (max-width: 1100px) { .edit-grid { grid-template-columns: 1fr; } }
@media (max-width: 900px) {
  .head-row { flex-direction: column; align-items: stretch; gap: 10px; }
  .head-row h1 { font-size: 24px; }
  .head-actions { flex-wrap: wrap; gap: 8px; }
  .card { padding: 16px 14px; }
  .sku-row { grid-template-columns: 1fr; }
  .sku-head { display: none; }
}
</style>
