import type { PermissionVO } from '../api/auth'

export interface SidebarMenu {
  /** el-menu 的 index，目录用 path，缺失时用 permissionId 兜底 */
  key: string
  path: string
  title: string
  icon?: string | null
  children?: SidebarMenu[]
}

/**
 * 后端菜单树转侧边栏结构：只保留目录/菜单，visible=0 隐藏，
 * 目录下没有可见子项时整组不展示。
 */
export function toSidebarMenus(nodes: PermissionVO[]): SidebarMenu[] {
  const items: SidebarMenu[] = []

  for (const node of nodes) {
    if (node.visible === 0) continue

    if (node.type === 2) {
      if (!node.path) continue
      items.push({
        key: node.path,
        path: node.path,
        title: node.permissionName,
        icon: node.icon,
      })
      continue
    }

    if (node.type === 1) {
      const children = node.children?.length ? toSidebarMenus(node.children) : []
      if (!children.length) continue
      items.push({
        key: node.path || `dir-${node.permissionId}`,
        path: node.path ?? '',
        title: node.permissionName,
        icon: node.icon,
        children,
      })
    }
  }

  return items
}
