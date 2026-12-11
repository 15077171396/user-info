<script setup lang="ts">
import { Lock } from '@element-plus/icons-vue'

const router = useRouter()
</script>

<template>
  <div class="flex min-h-[420px] flex-col items-center justify-center py-16 text-center">
    <el-icon :size="64" class="text-[#f56c6c]"><Lock /></el-icon>
    <h2 class="mt-5 text-2xl font-semibold text-[#1f2d3d]">没有访问权限</h2>
    <p class="mt-2 text-[13px] text-[#909399]">
      当前账号无权访问该页面，请联系管理员分配角色或权限。
    </p>
    <el-button type="primary" class="mt-6" @click="router.replace('/')">返回首页</el-button>
  </div>
</template>
