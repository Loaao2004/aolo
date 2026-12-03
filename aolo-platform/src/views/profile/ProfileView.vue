<script setup lang="ts">
import { computed } from 'vue'
import { useAuthStore } from '@/stores/auth'
import PagePlaceholder from '@/components/PagePlaceholder.vue'

const auth = useAuthStore()
const user = computed(() => auth.user)
</script>

<template>
  <PagePlaceholder title="个人中心" description="账号信息与登录密码修改">
    <el-descriptions v-if="user" :column="2" border>
      <el-descriptions-item label="账号">{{ user.username }}</el-descriptions-item>
      <el-descriptions-item label="角色">{{ user.roleKey }}</el-descriptions-item>
      <el-descriptions-item label="状态">{{ user.status }}</el-descriptions-item>
      <el-descriptions-item label="创建时间">{{ user.createTime }}</el-descriptions-item>
    </el-descriptions>
  </PagePlaceholder>
</template>
