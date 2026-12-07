<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { applyAfterSale, AFTER_SALE_REASONS, type AfterSaleType } from '@/api/after-sales'
import type { OrderItem } from '@/api/types'
import { formatMoney } from '@/utils/format'

const props = defineProps<{
  modelValue: boolean
  subOrderNo: string
  storeName: string
  items: OrderItem[]
}>()

const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  applied: [afterSaleNo: string]
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
})

const form = reactive({
  type: 'REFUND_ONLY' as AfterSaleType,
  reason: AFTER_SALE_REASONS[0],
  description: '',
  imagesText: '',
})
const picked = ref<Record<number, { checked: boolean; quantity: number }>>({})
const submitting = ref(false)

function reset() {
  form.type = 'REFUND_ONLY'
  form.reason = AFTER_SALE_REASONS[0]
  form.description = ''
  form.imagesText = ''
  picked.value = {}
  for (const item of props.items) picked.value[item.id] = { checked: false, quantity: 1 }
}

watch(
  () => props.modelValue,
  (open) => { if (open) reset() },
  { immediate: true },
)

const selectedItems = computed(() =>
  props.items
    .filter((item) => picked.value[item.id]?.checked)
    .map((item) => ({ item, quantity: Math.min(picked.value[item.id]?.quantity || 1, item.quantity) })),
)

const estimate = computed(() =>
  selectedItems.value.reduce((sum, it) => sum + Number(it.item.price) * it.quantity, 0),
)

function toggle(item: OrderItem) {
  if (!picked.value[item.id]) picked.value[item.id] = { checked: false, quantity: 1 }
  picked.value[item.id].checked = !picked.value[item.id].checked
}

async function submit() {
  if (!selectedItems.value.length) {
    ElMessage.warning('请选择要退款的商品')
    return
  }
  const bad = selectedItems.value.find((it) => it.quantity < 1)
  if (bad) {
    ElMessage.warning('退款数量至少为 1')
    return
  }
  submitting.value = true
  try {
    const res = await applyAfterSale({
      subOrderNo: props.subOrderNo,
      type: form.type,
      reason: form.reason,
      description: form.description.trim() || undefined,
      images: form.imagesText
        .split(/[\n,，]/)
        .map((s) => s.trim())
        .filter(Boolean)
        .slice(0, 6),
      items: selectedItems.value.map((it) => ({ orderItemId: it.item.id, quantity: it.quantity })),
    })
    ElMessage.success('售后申请已提交')
    visible.value = false
    emit('applied', res.afterSaleNo)
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" title="申请售后" width="620px" :close-on-click-modal="false">
    <div class="store">
      <span>{{ storeName }}</span>
      <span class="meta">子订单 {{ subOrderNo }}</span>
    </div>

    <el-form label-position="top">
      <el-form-item label="售后类型">
        <el-radio-group v-model="form.type">
          <el-radio-button value="REFUND_ONLY">仅退款</el-radio-button>
          <el-radio-button value="RETURN_REFUND">退货退款</el-radio-button>
        </el-radio-group>
      </el-form-item>

      <el-form-item label="退款原因">
        <el-select v-model="form.reason" style="width: 100%">
          <el-option v-for="r in AFTER_SALE_REASONS" :key="r" :label="r" :value="r" />
        </el-select>
      </el-form-item>

      <el-form-item label="选择商品与数量">
        <div class="items">
          <div v-for="item in items" :key="item.id" class="item" :class="{ on: picked[item.id]?.checked }">
            <el-checkbox :model-value="picked[item.id]?.checked" @change="toggle(item)" />
            <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
            <div class="item-main">
              <div class="name">{{ item.productName }}</div>
              <div class="meta">{{ item.skuSpec }} · {{ formatMoney(item.price) }}</div>
            </div>
            <el-input-number
              :model-value="picked[item.id]?.quantity ?? 1"
              @update:model-value="(v: number | undefined) => { if (picked[item.id]) picked[item.id].quantity = Number(v || 1) }"
              :min="1"
              :max="item.quantity"
              size="small"
              :disabled="!picked[item.id]?.checked"
            />
            <span class="meta">/ {{ item.quantity }}</span>
          </div>
        </div>
      </el-form-item>

      <el-form-item label="补充说明">
        <el-input v-model="form.description" type="textarea" :rows="3" maxlength="1000" show-word-limit placeholder="选填，说明具体情况" />
      </el-form-item>

      <el-form-item label="凭证图片链接">
        <el-input v-model="form.imagesText" type="textarea" :rows="2" placeholder="选填，每行一个图片 URL，最多 6 张" />
      </el-form-item>
    </el-form>

    <div class="summary">
      <span class="meta">预计退款</span>
      <b>{{ formatMoney(estimate) }}</b>
      <span class="meta">实际金额以商家审核为准</span>
    </div>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">提交申请</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.store { display: flex; justify-content: space-between; padding: 10px 12px; background: #faf9f7; border-radius: 8px; margin-bottom: 14px; font-size: 13px; }
.items { width: 100%; display: flex; flex-direction: column; gap: 10px; }
.item { display: flex; align-items: center; gap: 10px; border: 1px solid var(--border); border-radius: 10px; padding: 10px 12px; transition: border-color .15s, background .15s; }
.item.on { border-color: var(--accent); background: #fffaf7; }
.item img { width: 46px; height: 46px; border-radius: 7px; object-fit: cover; background: #f4f2ee; }
.item-main { flex: 1; min-width: 0; }
.name { font-size: 13px; font-weight: 600; }
.summary { display: flex; align-items: baseline; gap: 10px; justify-content: flex-end; padding-top: 6px; }
.summary b { font-size: 22px; color: var(--accent-dark); margin-right: auto; }
</style>
