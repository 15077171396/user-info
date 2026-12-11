<script setup lang="ts">
import { WarningFilled } from '@element-plus/icons-vue'

const router = useRouter()
</script>

<template>
  <div class="flex min-h-screen flex-col items-center justify-center bg-[#f0f2f5] text-center">
    <el-icon :size="72" class="text-[#e6a23c]"><WarningFilled /></el-icon>
    <h1 class="mt-5 text-3xl font-semibold text-[#1f2d3d]">404</h1>
    <p class="mt-2 text-sm text-[#909399]">页面不存在或已被移除</p>
    <div class="mt-6 flex gap-3">
      <el-button @click="router.back()">返回上一页</el-button>
      <el-button type="primary" @click="router.replace('/')">回到首页</el-button>
    </div>
  </div>
</template>
