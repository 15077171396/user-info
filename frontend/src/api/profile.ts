import { http } from './http'

export interface ChangePasswordRequest {
  oldPassword: string
  newPassword: string
  confirmPassword: string
}

export interface ChangeEmailRequest {
  email: string
  code: string
}

export type Gender = 0 | 1 | 2

export interface UpdateProfileInfoRequest {
  bio?: string
  gender?: Gender
  birthday?: string
  tags?: string[]
}

/** 编辑个人资料：简介、性别、生日、标签；角色不可自行修改 */
export function updateProfileInfo(payload: UpdateProfileInfoRequest): Promise<void> {
  return http.put<void>('/profile/info', payload)
}

/** 上传头像，返回可访问的相对地址 */
export function uploadAvatar(file: File): Promise<string> {
  const formData = new FormData()
  formData.append('file', file)
  return http.post<string>('/profile/avatar', formData)
}

/** 编辑昵称 */
export function updateNickname(nickname: string): Promise<void> {
  return http.put<void>('/profile/nickname', { nickname })
}

/** 修改密码，成功后所有端下线 */
export function changePassword(payload: ChangePasswordRequest): Promise<void> {
  return http.put<void>('/profile/password', payload)
}

/** 向新邮箱发送更换邮箱验证码 */
export function sendChangeEmailCode(email: string): Promise<void> {
  return http.post<void>('/profile/email/code', { email })
}

/** 校验验证码并更换登录邮箱 */
export function changeEmail(payload: ChangeEmailRequest): Promise<void> {
  return http.put<void>('/profile/email', payload)
}
