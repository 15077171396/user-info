import { http } from './http'
import type { RoleBriefVO } from './role'
import type { PageResult } from './types'

export type { PageResult } from './types'

export type UserStatus = 1 | 2 | 3
/** 兼容字段 role 的取值，真实角色看 roles */
export type UserRole = 'admin' | 'user'
export type Gender = 0 | 1 | 2

/** 后端 UserVO：userId 为雪花 ID，序列化为字符串 */
export interface UserVO {
  userId: string
  nickname: string
  avatar: string | null
  bio: string | null
  gender: Gender
  birthday: string | null
  tags: string[] | null
  /** 兼容字段：有 admin 角色返回 admin，否则 user */
  role: UserRole
  /** 用户角色列表，真实数据来源 */
  roles: RoleBriefVO[]
  status: UserStatus
  email: string
  createdAt: string | null
  updatedAt: string | null
  lastLoginAt: string | null
  lockedUntil: string | null
}

export interface UserPageQuery {
  pageNum?: number
  pageSize?: number
  nickname?: string
  status?: UserStatus
  userId?: string
  startTime?: string
  endTime?: string
}

export interface UserCreateRequest {
  nickname: string
  email: string
  status?: UserStatus
  /** 不传则由后端分配默认普通用户角色 */
  roleIds?: string[]
}

export interface UserUpdateRequest {
  nickname: string
  avatar?: string
  bio?: string
  gender?: Gender
  birthday?: string
  tags?: string[]
  /** null 表示不修改，[] 表示清空角色 */
  roleIds?: string[] | null
  status: UserStatus
}

/** 分页查询用户列表 */
export function fetchUserPage(params: UserPageQuery): Promise<PageResult<UserVO>> {
  return http.get<PageResult<UserVO>>('/users', { params })
}

/** 查看用户详情 */
export function fetchUserDetail(userId: string): Promise<UserVO> {
  return http.get<UserVO>(`/users/${userId}`)
}

/** 新增用户，后端默认密码 abc123456 */
export function createUser(payload: UserCreateRequest): Promise<UserVO> {
  return http.post<UserVO>('/users', payload)
}

/** 编辑用户：昵称、头像、资料、角色、状态 */
export function updateUser(userId: string, payload: UserUpdateRequest): Promise<UserVO> {
  return http.put<UserVO>(`/users/${userId}`, payload)
}

/** 批量删除用户（逻辑删除） */
export function deleteUsers(userIds: string[]): Promise<void> {
  return http.delete<void>('/users', { data: userIds })
}
