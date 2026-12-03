<script setup lang="ts">
defineProps<{
  title: string
  description?: string
}>()
</script>

<template>
  <div class="page">
    <div class="page-header">
      <div>
        <h2>{{ title }}</h2>
        <p v-if="description">{{ description }}</p>
      </div>
      <slot name="actions" />
    </div>

    <div class="page-card">
      <slot>
        <el-empty description="页面骨架已就绪，等待草图确认后生成" :image-size="96" />
      </slot>
    </div>
  </div>
</template>
