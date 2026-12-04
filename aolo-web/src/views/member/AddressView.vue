<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ElMessage, ElMessageBox } from 'element-plus'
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
  await ElMessageBox.confirm(`删除收货人「${item.receiverName}」的地址？`, '删除地址', { type: 'warning' })
  await removeAddress(item.id)
  ElMessage.success('已删除')
  load()
}

onMounted(load)
</script>

<template>
  <div v-loading="loading" class="container page">
    <div class="head">
      <div>
        <h1 class="page-title">收货地址</h1>
        <p class="page-sub">结算时默认使用默认地址，可随时修改</p>
      </div>
      <el-button type="primary" @click="openCreate">新增地址</el-button>
    </div>

    <div v-if="list.length" class="grid">
      <div v-for="item in list" :key="item.id" class="addr card">
        <div class="addr-top">
          <strong>{{ item.receiverName }}</strong>
          <span class="meta">{{ item.receiverPhone }}</span>
          <span v-if="item.isDefault" class="pill orange">默认</span>
        </div>
        <div class="addr-text">{{ item.province }}{{ item.city }}{{ item.district }} {{ item.detailAddress }}</div>
        <div class="addr-actions">
          <el-button text size="small" @click="openEdit(item)">编辑</el-button>
          <el-button text size="small" :disabled="item.isDefault" @click="setDefault(item)">设为默认</el-button>
          <el-button text size="small" type="danger" @click="remove(item)">删除</el-button>
        </div>
      </div>
    </div>

    <div v-else-if="!loading" class="empty-box">
      <div class="big">⌁</div>
      <div>还没有收货地址</div>
      <el-button type="primary" class="empty-btn" @click="openCreate">添加第一个地址</el-button>
    </div>

    <el-dialog v-model="dialog" :title="editing ? '编辑地址' : '新增地址'" width="520px">
      <el-form label-position="top">
        <div class="row-2">
          <el-form-item label="收货人">
            <el-input v-model="form.receiverName" placeholder="姓名" />
          </el-form-item>
          <el-form-item label="手机号">
            <el-input v-model="form.receiverPhone" placeholder="11 位手机号" />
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
.head { display: flex; justify-content: space-between; align-items: flex-start; }
.grid { display: grid; grid-template-columns: repeat(3, 1fr); gap: 16px; }
.addr { padding: 18px 20px; display: flex; flex-direction: column; gap: 8px; }
.addr-top { display: flex; align-items: center; gap: 8px; }
.addr-text { font-size: 13px; color: var(--muted); line-height: 1.7; min-height: 44px; }
.addr-actions { display: flex; gap: 4px; border-top: 1px dashed var(--border); padding-top: 8px; }
.row-2 { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
.row-3 { display: grid; grid-template-columns: 1fr 1fr 1fr; gap: 12px; }
.empty-btn { margin-top: 16px; }
@media (max-width: 900px) { .grid { grid-template-columns: 1fr; } }
</style>
