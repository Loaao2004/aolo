<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import { createReview, type PendingReview } from '@/api/reviews'
import { formatMoney } from '@/utils/format'

const props = defineProps<{ modelValue: boolean; item: PendingReview | null }>()
const emit = defineEmits<{
  'update:modelValue': [value: boolean]
  submitted: []
}>()

const visible = computed({
  get: () => props.modelValue,
  set: (v) => emit('update:modelValue', v),
})

const form = reactive({
  rating: 5,
  content: '',
  imagesText: '',
  anonymous: false,
})
const submitting = ref(false)

watch(
  () => props.modelValue,
  (open) => {
    if (open) {
      form.rating = 5
      form.content = ''
      form.imagesText = ''
      form.anonymous = false
    }
  },
)

async function submit() {
  if (!props.item) return
  if (!form.rating) {
    ElMessage.warning('请选择评分')
    return
  }
  submitting.value = true
  try {
    await createReview({
      orderItemId: props.item.orderItemId,
      rating: form.rating,
      content: form.content.trim(),
      images: form.imagesText
        .split(/[\n,，]/)
        .map((s) => s.trim())
        .filter(Boolean)
        .slice(0, 6),
      anonymous: form.anonymous,
    })
    ElMessage.success('评价已发布')
    visible.value = false
    emit('submitted')
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <el-dialog v-model="visible" title="评价商品" width="520px" :close-on-click-modal="false">
    <div v-if="item" class="goods">
      <img :src="item.productImage || '/logo.svg'" :alt="item.productName" />
      <div class="goods-main">
        <div class="name">{{ item.productName }}</div>
        <div class="meta">{{ item.skuSpec }} · {{ formatMoney(item.price) }} × {{ item.quantity }}</div>
      </div>
    </div>

    <el-form label-position="top">
      <el-form-item label="评分">
        <el-rate v-model="form.rating" :max="5" show-score score-template="{value} 分" />
      </el-form-item>
      <el-form-item label="评价内容">
        <el-input
          v-model="form.content"
          type="textarea"
          :rows="3"
          maxlength="500"
          show-word-limit
          placeholder="说说商品的使用感受，帮助其他买家"
        />
      </el-form-item>
      <el-form-item label="晒图链接">
        <el-input v-model="form.imagesText" type="textarea" :rows="2" placeholder="选填，每行一个图片 URL，最多 6 张" />
      </el-form-item>
      <el-form-item>
        <el-checkbox v-model="form.anonymous">匿名评价</el-checkbox>
      </el-form-item>
    </el-form>

    <template #footer>
      <el-button @click="visible = false">取消</el-button>
      <el-button type="primary" :loading="submitting" @click="submit">发布评价</el-button>
    </template>
  </el-dialog>
</template>

<style scoped>
.goods { display: flex; gap: 10px; align-items: center; background: #faf9f7; border-radius: 10px; padding: 10px 12px; margin-bottom: 14px; }
.goods img { width: 48px; height: 48px; border-radius: 8px; object-fit: cover; background: #f1efea; }
.goods-main { min-width: 0; }
.name { font-size: 13.5px; font-weight: 600; }
.meta { margin-top: 3px; font-size: 12px; color: var(--meta); }
</style>
