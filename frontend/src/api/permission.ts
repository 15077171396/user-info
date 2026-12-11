import { http } from './http'

/** 权限类型：1-目录 2-菜单 3-按钮 */
export type PermissionType = 1 | 2 | 3
export type VisibleFlag = 0 | 1
export type StatusFlag = 1 | 2

/** 权限节点，permissionId / parentId 为雪花 ID 字符串 */
export interface PermissionVO {
  permissionId: string
  parentId: string
  permissionName: string
  type: PermissionType
  perms: string | null
  path: string | null
  component: string | null
  icon: string | null
  sort: number
  visible: VisibleFlag
  status: StatusFlag
  createTime: string | null
  updateTime: string | null
  children?: PermissionVO[] | null
}

/** 新增/编辑权限请求，parentId 传 '0' 表示根节点 */
export interface PermissionRequest {
  parentId?: string
  permissionName: string
  type: PermissionType
  perms?: string
  path?: string
  component?: string
  icon?: string
  sort?: number
  visible?: VisibleFlag
  status?: StatusFlag
}

/** 全部权限树（含按钮），用于角色分配与权限维护 */
export function fetchPermissionTree(): Promise<PermissionVO[]> {
  return http.get<PermissionVO[]>('/permissions/tree')
}

/** 权限详情 */
export function fetchPermissionDetail(permissionId: string): Promise<PermissionVO> {
  return http.get<PermissionVO>(`/permissions/${permissionId}`)
}

/** 新增权限 */
export function createPermission(payload: PermissionRequest): Promise<PermissionVO> {
  return http.post<PermissionVO>('/permissions', payload)
}

/** 编辑权限 */
export function updatePermission(
  permissionId: string,
  payload: PermissionRequest,
): Promise<PermissionVO> {
  return http.put<PermissionVO>(`/permissions/${permissionId}`, payload)
}

/** 删除权限，有子节点时后端会拒绝 */
export function deletePermission(permissionId: string): Promise<void> {
  return http.delete<void>(`/permissions/${permissionId}`)
}
