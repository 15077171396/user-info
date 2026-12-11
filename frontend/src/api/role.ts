import { http } from './http'
import type { PageResult } from './types'

export type RoleStatus = 1 | 2

/** 角色简要信息，用于用户列表的角色标签 */
export interface RoleBriefVO {
  roleId: string
  roleName: string
  roleKey: string
}

/** 角色下拉选项 */
export interface RoleOptionVO {
  roleId: string
  roleName: string
  roleKey: string
}

/** 角色完整信息，roleId 为雪花 ID 字符串 */
export interface RoleVO {
  roleId: string
  roleName: string
  roleKey: string
  sort: number
  status: RoleStatus
  remark: string | null
  createTime: string | null
  updateTime: string | null
}

export interface RolePageQuery {
  pageNum?: number
  pageSize?: number
  roleName?: string
  roleKey?: string
  status?: RoleStatus
}

export interface RoleCreateRequest {
  roleName: string
  roleKey: string
  sort?: number
  status?: RoleStatus
  remark?: string
}

export type RoleUpdateRequest = RoleCreateRequest

/** 分页查询角色 */
export function fetchRolePage(params: RolePageQuery): Promise<PageResult<RoleVO>> {
  return http.get<PageResult<RoleVO>>('/roles', { params })
}

/** 角色下拉选项，仅返回启用状态的角色 */
export function fetchRoleOptions(): Promise<RoleOptionVO[]> {
  return http.get<RoleOptionVO[]>('/roles/options')
}

/** 角色详情 */
export function fetchRoleDetail(roleId: string): Promise<RoleVO> {
  return http.get<RoleVO>(`/roles/${roleId}`)
}

/** 新增角色 */
export function createRole(payload: RoleCreateRequest): Promise<RoleVO> {
  return http.post<RoleVO>('/roles', payload)
}

/** 编辑角色，内置 admin 角色的标识不可修改 */
export function updateRole(roleId: string, payload: RoleUpdateRequest): Promise<RoleVO> {
  return http.put<RoleVO>(`/roles/${roleId}`, payload)
}

/** 批量删除角色，已分配给用户的角色不可删除 */
export function deleteRoles(roleIds: string[]): Promise<void> {
  return http.delete<void>('/roles', { data: roleIds })
}

/** 查询角色已分配的权限 ID 列表 */
export function fetchRolePermissionIds(roleId: string): Promise<string[]> {
  return http.get<string[]>(`/roles/${roleId}/permissions`)
}

/** 分配角色权限，全量覆盖，空数组表示清空 */
export function assignRolePermissions(roleId: string, permissionIds: string[]): Promise<void> {
  return http.put<void>(`/roles/${roleId}/permissions`, { permissionIds })
}
