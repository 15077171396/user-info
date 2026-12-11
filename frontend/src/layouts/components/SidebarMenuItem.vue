<script setup lang="ts">
import type { SidebarMenu } from '../../utils/menu'
import { resolveMenuIcon } from '../../utils/menu-icon'

defineProps<{ item: SidebarMenu }>()
</script>

<template>
  <el-sub-menu v-if="item.children?.length" :index="item.key">
    <template #title>
      <el-icon><component :is="resolveMenuIcon(item.icon)" /></el-icon>
      <span>{{ item.title }}</span>
    </template>
    <SidebarMenuItem v-for="child in item.children" :key="child.key" :item="child" />
  </el-sub-menu>
  <el-menu-item v-else :index="item.path">
    <el-icon><component :is="resolveMenuIcon(item.icon)" /></el-icon>
    <template #title>{{ item.title }}</template>
  </el-menu-item>
</template>
