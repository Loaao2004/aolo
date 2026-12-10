<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
import Icon from '@/components/Icon.vue'
import { createAddress, listAddresses, removeAddress, setDefaultAddress, updateAddress } from '@/api/member'
import type { Address, AddressForm } from '@/api/types'

const list = ref<Address[]>([])
const loading = ref(true)
const dialog = ref(false)
const saving = ref(false)
const editing = ref<number | null>(null)

const emptyForm = (): AddressForm => ({
  receiverName: '',
  receiverPhone: '',
  province: '',
  city: '',
  district: '',
  detailAddress: '',
  isDefault: false,
})
const form = ref<AddressForm>(emptyForm())

async function load() {
  loading.value = true
  try {
    list.value = await listAddresses()
  } finally {
    loading.value = false
  }
}

function openCreate() {
  editing.value = null
  form.value = emptyForm()
  form.value.isDefault = list.value.length === 0
  dialog.value = true
}

function openEdit(item: Address) {
  editing.value = item.id
  form.value = {
    receiverName: item.receiverName,
    receiverPhone: item.receiverPhone,
    province: item.province,
    city: item.city,
    district: item.district,
    detailAddress: item.detailAddress,
    isDefault: item.isDefault,
  }
  dialog.value = true
}

async function save() {
  const f = form.value
  if (!f.receiverName.trim() || !f.receiverPhone.trim()) {
    ElMessage.warning('请填写收货人和手机号')
    return
  }
  if (!/^1\d{10}$/.test(f.receiverPhone.trim())) {
    ElMessage.warning('请输入 11 位手机号')
    return
  }
  if (!f.province.trim() || !f.city.trim() || !f.detailAddress.trim()) {
    ElMessage.warning('请填写省市区和详细地址')
    return
  }
  saving.value = true
  try {
    if (editing.value) await updateAddress(editing.value, f)
    else await createAddress(f)
    ElMessage.success('地址已保存')
    dialog.value = false
    load()
  } finally {
    saving.value = false
  }
}

async function setDefault(item: Address) {
  if (item.isDefault) return
  await setDefaultAddress(item.id)
  ElMessage.success('已设为默认地址')
  load()
}

async function remove(item: Address) {
  try {
    await ElMessageBox.confirm(`删除收货人「${item.receiverName}」的地址？`, '删除地址', {
      confirmButtonText: '删除',
      cancelButtonText: '取消',
      type: 'warning',
    })
  } catch {
    return
  }
  await removeAddress(item.id)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page address-page">
    <nav class="crumbs">
      <router-link to="/">首页</router-link>
      <span class="sep">/</span>
      <router-link to="/profile">个人中心</router-link>
      <span class="sep">/</span>
      <span class="current">收货地址</span>
    </nav>

    <header class="page-head">
      <div>
        <p class="eyebrow">ADDRESSES</p>
        <h1 class="page-title">收货地址</h1>
        <p class="page-sub">结算时默认使用默认地址，随时可以修改或删除。</p>
      </div>
      <el-button type="primary" class="add-btn" @click="openCreate"><Icon name="plus" :size="14" /> 新增地址</el-button>
    </header>

    <div v-if="list.length" class="addr-grid">
      <article v-for="item in list" :key="item.id" class="addr card">
        <div class="addr-top">
          <b class="name">{{ item.receiverName }}</b>
          <span class="phone">{{ item.receiverPhone }}</span>
          <span v-if="item.isDefault" class="tag">默认</span>
        </div>
        <p class="addr-text"><Icon name="map-pin" :size="14" /> {{ item.province }}{{ item.city }}{{ item.district }} {{ item.detailAddress }}</p>
        <div class="addr-actions">
          <el-button v-if="!item.isDefault" text size="small" @click="setDefault(item)">设为默认</el-button>
          <el-button text size="small" @click="openEdit(item)">编辑</el-button>
          <el-button text size="small" class="danger" @click="remove(item)">删除</el-button>
        </div>
      </article>

      <button type="button" class="addr-add" @click="openCreate">
        <span class="plus"><Icon name="plus" :size="18" /></span>
        新增地址
      </button>
    </div>

    <div v-else-if="!loading" class="empty-box card">
      <span class="empty-icon"><Icon name="map-pin" :size="22" /></span>
      <p class="empty-title">还没有收货地址</p>
      <p class="empty-desc">添加第一个地址，下单时就能直接选用。</p>
      <el-button type="primary" @click="openCreate">添加地址</el-button>
    </div>

    <el-dialog v-model="dialog" :title="editing ? '编辑地址' : '新增地址'" width="520px">
      <el-form label-position="top">
        <div class="row-2">
          <el-form-item label="收货人">
            <el-input v-model="form.receiverName" placeholder="姓名" maxlength="20" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.receiverPhone" placeholder="11 位手机号" maxlength="11" />
          </el-form-item>
        </div>
        <div class="row-3">
          <el-form-item label="省">
            <el-input v-model="form.province" placeholder="广东省" />
          </el-form-item>
          <el-form-item label="市">
            <el-input v-model="form.city" placeholder="深圳市" />
          </el-form-item>
          <el-form-item label="区/县">
            <el-input v-model="form.district" placeholder="南山区" />
          </el-form-item>
        </div>
        <el-form-item label="详细地址">
          <el-input v-model="form.detailAddress" type="textarea" :rows="2" placeholder="街道、楼栋、门牌号" />
        </el-form-item>
        <el-checkbox v-model="form.isDefault">设为默认地址</el-checkbox>
      </el-form>
      <template #footer>
        <el-button @click="dialog = false">取消</el-button>
        <el-button type="primary" :loading="saving" @click="save">保存</el-button>
      </template>
    </el-dialog>
  </div>
</template>

<style scoped>
.crumbs { display: flex; align-items: center; gap: 6px; font-size: 12.5px; color: var(--muted); padding: 24px 0 0; }
.crumbs a:hover { color: var(--accent); }
.crumbs .current { color: var(--fg); }
.crumbs .sep { color: var(--border-strong); }
.page-head { display: flex; align-items: flex-end; justify-content: space-between; gap: 18px; padding: 14px 0 22px; flex-wrap: wrap; }
.eyebrow { font: 700 10.5px/1 var(--font-mono, monospace); letter-spacing: 0.22em; color: var(--accent-deep); margin: 0 0 10px; }
.page-title { font-size: clamp(26px, 3.2vw, 36px); font-weight: 800; letter-spacing: -0.02em; margin: 0 0 6px; }
.page-sub { color: var(--muted); font-size: 13px; margin: 0; }
.add-btn { display: inline-flex; align-items: center; gap: 6px; }

.addr-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: 16px; }
.addr { padding: 18px 20px; display: flex; flex-direction: column; gap: 10px; }
.addr-top { display: flex; align-items: center; gap: 10px; flex-wrap: wrap; }
.addr-top .name { font-size: 15px; font-weight: 700; }
.addr-top .phone { color: var(--muted); font-size: 12.5px; }
.tag { background: var(--accent-soft); color: var(--accent-deep); border-radius: 5px; font-size: 11px; padding: 1px 7px; font-weight: 600; }
.addr-text { display: flex; align-items: flex-start; gap: 6px; color: var(--ink-2); font-size: 13px; line-height: 1.65; margin: 0; min-height: 44px; }
.addr-text svg { flex-shrink: 0; margin-top: 3px; color: var(--muted); }
.addr-actions { display: flex; gap: 2px; border-top: 1px dashed var(--border); padding-top: 8px; margin-top: auto; }
.addr-actions .danger { color: #b94a3f; }
.addr-actions :deep(.el-button) { padding: 4px 8px; }

.addr-add { border: 1px dashed var(--border-strong); border-radius: var(--radius-md); background: transparent; min-height: 158px; display: flex; flex-direction: column; align-items: center; justify-content: center; gap: 8px; color: var(--muted); font-size: 13px; cursor: pointer; transition: border-color 0.15s ease, color 0.15s ease; }
.addr-add:hover { border-color: var(--accent); color: var(--accent); }
.addr-add .plus { width: 38px; height: 38px; border-radius: 50%; background: var(--surface); border: 1px solid var(--border); display: grid; place-items: center; }

.empty-box { padding: 56px 24px; text-align: center; display: flex; flex-direction: column; align-items: center; }
.empty-icon { width: 48px; height: 48px; border-radius: 50%; background: var(--accent-soft); color: var(--accent-deep); display: grid; place-items: center; }
.empty-title { font-size: 16px; font-weight: 700; margin: 14px 0 4px; }
.empty-desc { color: var(--muted); font-size: 13px; margin: 0 0 18px; }

.row-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.row-3 { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 12px; }

@media (max-width: 860px) {
  .addr-grid { grid-template-columns: minmax(0, 1fr); }
  .addr-add { min-height: 84px; }
}
@media (max-width: 560px) {
  .row-3 { grid-template-columns: 1fr; }
  .addr { padding: 16px; }
}
</style>
