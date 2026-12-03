<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ArrowLeft } from '@element-plus/icons-vue'
import PagePlaceholder from '@/components/PagePlaceholder.vue'

const router = useRouter()
</script>

<template>
  <PagePlaceholder title="商品详情" description="商品信息、图片墙、SKU 明细与审核操作">
    <template #actions>
      <el-button :icon="ArrowLeft" @click="router.back()">返回</el-button>
    </template>
  </PagePlaceholder>
</template>
