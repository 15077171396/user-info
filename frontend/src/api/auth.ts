import { http } from './http'
import type { PermissionVO } from './permission'

export type { PermissionVO } from './permission'

export type Gender = 0 | 1 | 2

/**
 * 后端 UserInfo：userId 为雪花 ID，序列化为字符串。
 * role 为兼容字段，真实角色看 roles。
 */
export interface UserInfo {
  userId: string
  nickname: string
  avatar: string | null
  bio: string | null
  gender: Gender
  birthday: string | null
  tags: string[] | null
  role: string
  roles: string[]
  email: string
}

export interface LoginRequest {
  email: string
  password: string
}

export interface LoginResponse {
  tokenName: string
  tokenValue: string
  expiresIn: number
  user: UserInfo
}

export interface RegisterRequest {
  email: string
  password: string
  code: string
}

export interface RegisterResponse {
  userId: string
  nickname: string
  email: string
}

export interface SendCodeRequest {
  email: string
}

/** 邮箱密码登录，成功返回 token 与用户信息 */
export function login(payload: LoginRequest): Promise<LoginResponse> {
  return http.post<LoginResponse>('/auth/login', payload)
}

/** 邮箱注册，成功返回注册用户信息 */
export function register(payload: RegisterRequest): Promise<RegisterResponse> {
  return http.post<RegisterResponse>('/auth/register', payload)
}

/** 发送注册验证码 */
export function sendRegisterCode(payload: SendCodeRequest): Promise<void> {
  return http.post<void>('/auth/register/code', payload)
}

/** 退出登录，使当前 token 失效 */
export function logout(): Promise<void> {
  return http.post<void>('/auth/logout')
}

/** 获取当前登录用户信息 */
export function getCurrentUser(): Promise<UserInfo> {
  return http.get<UserInfo>('/auth/me')
}

/** 当前用户权限标识列表，如 system:user:list */
export function getMyPermissions(): Promise<string[]> {
  return http.get<string[]>('/auth/permissions')
}

/** 当前用户菜单树，仅包含目录和菜单，不含按钮 */
export function getMyMenus(): Promise<PermissionVO[]> {
  return http.get<PermissionVO[]>('/auth/menus')
}
