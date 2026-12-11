import type { Component } from 'vue'
import type { RouteRecordRaw } from 'vue-router'
import type { PermissionVO } from '../api/auth'

/** 后端 component 字符串（如 system/UserView）映射到 views 下的实际组件 */
const viewModules = import.meta.glob<Component>('../views/**/*.vue')

function resolveView(component?: string | null) {
  if (!component) return null
  const normalized = component.replace(/^\/+/, '').replace(/\.vue$/, '')
  return (
    viewModules[`../views/${normalized}.vue`] ??
    viewModules[`../views/${normalized}/index.vue`] ??
    null
  )
}

/**
 * 把菜单树展开成路由：只有 type=2 的菜单生成页面路由，
 * 目录只参与面包屑，按钮不进入路由。
 */
export function buildMenuRoutes(menus: PermissionVO[]): RouteRecordRaw[] {
  const routes: RouteRecordRaw[] = []
  const seenPaths = new Set<string>()

  const walk = (nodes: PermissionVO[], trail: string[]) => {
    for (const node of nodes) {
      const breadcrumb = [...trail, node.permissionName]

      if (node.type === 2 && node.path && node.path !== '/' && !seenPaths.has(node.path)) {
        const view = resolveView(node.component)
        if (view) {
          seenPaths.add(node.path)
          routes.push({
            path: node.path,
            name: `menu-${node.permissionId}`,
            component: view,
            meta: {
              title: node.permissionName,
              breadcrumb,
              icon: node.icon ?? undefined,
              permission: node.perms ?? undefined,
            },
          })
        } else {
          console.warn(`菜单「${node.permissionName}」的组件未找到：${node.component ?? '空'}`)
        }
      }

      if (node.children?.length) {
        walk(node.children, breadcrumb)
      }
    }
  }

  walk(menus, [])
  return routes
}
