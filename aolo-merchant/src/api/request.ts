import axios from 'axios'
import { ElMessage } from 'element-plus'
import { reportError } from '@/utils/errorReporter'

export interface ApiError extends Error {
  code?: number
  status?: number
}

const service = axios.create({ baseURL: '/api', timeout: 15000 })

service.interceptors.request.use((config) => {
  const token = localStorage.getItem('aolo-merchant-token')
  if (token) config.headers.Authorization = `Bearer ${token}`
  return config
})

service.interceptors.response.use(
  (res) => {
    const body = res.data
    if (body && typeof body === 'object' && 'code' in body) {
      if (body.code === 200) return body.data
      const err = new Error(body.msg || '请求失败') as ApiError
      err.code = body.code
      if (body.code === 401) {
        localStorage.removeItem('aolo-merchant-token')
        if (location.pathname !== '/login') location.href = '/login'
      }
      ElMessage.error(err.message)
      if (body.code !== 401 && Number(body.code) >= 500) {
        reportError(err, {
          kind: 'request',
          status: body.code,
          url: `${(res.config.method || 'get').toUpperCase()} ${res.config.baseURL || ''}${res.config.url}`,
        })
      }
      return Promise.reject(err)
    }
    return body
  },
  (error) => {
    const status = error.response?.status
    const msg = error.response?.data?.msg || (status === 403 ? '没有权限或账号不可用' : '网络异常，请稍后重试')
    const err = new Error(msg) as ApiError
    err.status = status
    if (status === 401) {
      localStorage.removeItem('aolo-merchant-token')
      if (location.pathname !== '/login') location.href = '/login'
    }
    ElMessage.error(msg)
    if (status !== 401) {
      reportError(err, {
        kind: 'request',
        status,
        url: `${(error?.config?.method || 'get').toUpperCase()} ${error?.config?.baseURL || ''}${error?.config?.url || ''}`,
      })
    }
    return Promise.reject(err)
  },
)

export function request<T>(config: Parameters<typeof service.request>[0]): Promise<T> {
  return service.request(config) as unknown as Promise<T>
}
