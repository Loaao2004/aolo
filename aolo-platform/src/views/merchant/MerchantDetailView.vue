<script setup lang="ts">
import { useRouter } from 'vue-router'
import { ArrowLeft } from '@element-plus/icons-vue'
import PagePlaceholder from '@/components/PagePlaceholder.vue'

const router = useRouter()
</script>

<template>
  <PagePlaceholder title="商家详情" description="入驻材料、营业执照、审核操作（通过 / 驳回）">
    <template #actions>
      <el-button :icon="ArrowLeft" @click="router.back()">返回</el-button>
    </template>
  </PagePlaceholder>
</template>
