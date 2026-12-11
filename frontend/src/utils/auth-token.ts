/** 与后端 sa-token.token-name 保持一致 */
export const TOKEN_KEY = 'satoken'

export function getToken(): string {
  return localStorage.getItem(TOKEN_KEY) ?? ''
}

export function saveToken(token: string) {
  localStorage.setItem(TOKEN_KEY, token)
}

export function clearToken() {
  localStorage.removeItem(TOKEN_KEY)
}
