<script setup lang="ts">
import { computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { Box } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const title = computed(() => (route.meta.title as string) || '功能模块')
const task = computed(() => (route.meta.task as string) || '')
</script>

<template>
  <div class="page">
    <div class="page-head">
      <h1>{{ title }}</h1>
      <p>该模块属于商家端后续任务，接口已就绪，页面待实现。</p>
    </div>
    <div class="card">
      <div class="empty-state">
        <div class="icon"><el-icon><Box /></el-icon></div>
        <h3>{{ title }}尚未开放</h3>
        <p>
          计划在 <b>{{ task }}</b> 中实现。
          <template v-if="task === 'T-1204-02'">将包含商品列表、SPU/SKU 编辑、图片上传、提交审核与上下架。</template>
          <template v-else-if="task === 'T-1204-03'">将包含订单列表/详情、发货与佣金记录。</template>
          <template v-else>该模块优先级为 P2，后续再开放。</template>
        </p>
        <el-button style="margin-top: 18px" @click="router.push('/')">返回概览</el-button>
      </div>
    </div>
  </div>
</template>
