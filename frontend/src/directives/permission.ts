import type { Directive, DirectiveBinding } from 'vue'
import { useUserStore } from '../stores/user'

type PermissionValue = string | string[]

function allowed(value: PermissionValue | undefined): boolean {
  if (!value) return true
  const userStore = useUserStore()
  // 权限目录尚未初始化时不做裁剪，避免无法创建第一条权限
  if (userStore.permissions.length === 0) return true
  if (userStore.hasPermission(value)) return true
  // admin 的权限列表即后端已定义的全部标识；缺失说明该标识尚未配置，放行以便完成初始化
  return userStore.isAdmin
}

/**
 * 按钮级权限指令：无权限时直接移除元素。
 * 用法：v-permission="'system:user:add'" 或 v-permission="['a', 'b']"
 */
export const permission: Directive<HTMLElement, PermissionValue> = {
  mounted(el: HTMLElement, binding: DirectiveBinding<PermissionValue>) {
    if (!allowed(binding.value)) {
      el.parentNode?.removeChild(el)
    }
  },
}
