import axios, {
  type AxiosError,
  type AxiosInstance,
  type AxiosRequestConfig,
  type AxiosResponse,
} from 'axios'
import { clearToken, getToken, TOKEN_KEY } from '../utils/auth-token'

/** 后端统一响应结构 */
export interface ApiResult<T = unknown> {
  code: number
  message: string
  data: T
}

/** 保留 HTTP 状态码与业务码，便于调用方区分 401 / 403 / 网络错误 */
export class ApiError extends Error {
  readonly status?: number
  readonly code?: number

  constructor(message: string, options: { status?: number; code?: number } = {}) {
    super(message)
    this.name = 'ApiError'
    this.status = options.status
    this.code = options.code
  }
}

const SUCCESS_CODE = 200

let unauthorizedHandler: (() => void) | null = null

/** 注册登录失效处理（由应用入口注入，避免 http 层直接依赖 Pinia / Router） */
export function setUnauthorizedHandler(handler: (() => void) | null) {
  unauthorizedHandler = handler
}

const instance: AxiosInstance = axios.create({
  baseURL: '/api',
  timeout: 10000,
})

instance.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.set(TOKEN_KEY, token)
  }
  return config
})

instance.interceptors.response.use(
  (response: AxiosResponse<ApiResult<unknown>>) => {
    if (response.data.code !== SUCCESS_CODE) {
      return Promise.reject(
        new ApiError(response.data.message || '请求失败', {
          status: response.status,
          code: response.data.code,
        }),
      )
    }
    return response
  },
  (error: AxiosError<ApiResult<unknown>>) => {
    const status = error.response?.status
    const body = error.response?.data
    const message = body?.message ?? error.message

    if (status === 401) {
      clearToken()
      unauthorizedHandler?.()
    }

    return Promise.reject(new ApiError(message, { status, code: body?.code }))
  },
)

async function request<T>(config: AxiosRequestConfig): Promise<T> {
  const response = await instance.request<ApiResult<T>>(config)
  return response.data.data
}

/** 项目统一的请求入口，返回值已剥离 Result 外壳 */
export const http = {
  get<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return request<T>({ ...config, url, method: 'GET' })
  },
  post<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return request<T>({ ...config, url, method: 'POST', data })
  },
  put<T>(url: string, data?: unknown, config?: AxiosRequestConfig): Promise<T> {
    return request<T>({ ...config, url, method: 'PUT', data })
  },
  delete<T>(url: string, config?: AxiosRequestConfig): Promise<T> {
    return request<T>({ ...config, url, method: 'DELETE' })
  },
}

export default instance
