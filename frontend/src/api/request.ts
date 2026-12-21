import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'

export interface ApiResponse<T> {
  code: number
  message: string
  data: T
}

export interface PageResult<T> {
  list: T[]
  total: number
  page: number
  size: number
}

const instance = axios.create({
  baseURL: '/api',
  timeout: 15000,
  // 会话令牌通过 HttpOnly Cookie 传递，前端脚本不接触令牌
  withCredentials: true
})

function readCookie(name: string): string {
  const prefix = `${name}=`
  const parts = document.cookie ? document.cookie.split('; ') : []
  for (const part of parts) {
    if (part.startsWith(prefix)) {
      try {
        return decodeURIComponent(part.substring(prefix.length))
      } catch {
        return part.substring(prefix.length)
      }
    }
  }
  return ''
}

// 写请求自动携带双提交 CSRF 令牌（XSRF-TOKEN Cookie → X-XSRF-TOKEN 请求头）；首次缺失时先获取令牌
instance.interceptors.request.use(async (config) => {
  const method = (config.method || 'get').toLowerCase()
  if (['post', 'put', 'delete', 'patch'].includes(method)) {
    let csrfToken = readCookie('XSRF-TOKEN')
    const url = config.url || ''
    if (!csrfToken && !url.includes('/auth/csrf')) {
      await instance.get('/auth/csrf')
      csrfToken = readCookie('XSRF-TOKEN')
    }
    if (csrfToken) {
      config.headers = config.headers || ({} as never)
      ;(config.headers as unknown as Record<string, string>)['X-XSRF-TOKEN'] = csrfToken
    }
  }
  return config
})

instance.interceptors.response.use(
  (response) => {
    const body = response.data as ApiResponse<unknown>
    if (body && typeof body.code === 'number') {
      if (body.code === 0) {
        return body.data as never
      }
      ElMessage.error(body.message || '请求失败')
      return Promise.reject(new Error(body.message || '请求失败'))
    }
    return response.data
  },
  (error) => {
    const status = error.response?.status
    const message = error.response?.data?.message || error.message || '网络异常，请稍后重试'
    const currentPath = window.location.pathname
    const requestUrl: string = error.config?.url || ''
    if (status === 401) {
      if (requestUrl.includes('/auth/me')) {
        // 未登录时的会话探测失败静默处理，由路由守卫跳转登录页
        return Promise.reject(error)
      }
      if (!currentPath.startsWith('/login')) {
        ElMessage.error('登录已过期，请重新登录')
        window.location.href = '/login'
      } else {
        ElMessage.error(message)
      }
    } else {
      ElMessage.error(message)
    }
    return Promise.reject(error)
  }
)

export function get<T>(url: string, params?: Record<string, unknown>): Promise<T> {
  const config: AxiosRequestConfig = { params }
  return instance.get(url, config) as Promise<T>
}

export function post<T>(url: string, data?: unknown): Promise<T> {
  return instance.post(url, data) as Promise<T>
}

export function put<T>(url: string, data?: unknown): Promise<T> {
  return instance.put(url, data) as Promise<T>
}

export function del<T>(url: string): Promise<T> {
  return instance.delete(url) as Promise<T>
}
