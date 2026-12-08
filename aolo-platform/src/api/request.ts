import axios, { type AxiosRequestConfig } from 'axios'
import { ElMessage } from 'element-plus'
import { clearToken, getToken } from '@/utils/token'
import { reportError } from '@/utils/errorReporter'

const service = axios.create({
  baseURL: '/api',
  timeout: 15000,
})

service.interceptors.request.use((config) => {
  const token = getToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

service.interceptors.response.use(
  (response) => {
    const body = response.data
    // 后端统一 { code, msg, data }；非该结构时原样返回（如文件流）
    if (body && typeof body.code === 'number') {
      if (body.code === 200) {
        return body.data
      }
      if (body.code === 401) {
        clearToken()
        if (window.location.pathname !== '/login') {
          window.location.assign('/login')
        }
      }
      ElMessage.error(body.msg || '请求失败')
      const bizError = new Error(body.msg || `业务错误 ${body.code}`)
      if (body.code !== 401 && body.code >= 500) {
        reportError(bizError, {
          kind: 'request',
          status: body.code,
          url: `${(response.config.method || 'get').toUpperCase()} ${response.config.baseURL || ''}${response.config.url}`,
        })
      }
      return Promise.reject(bizError)
    }
    return body
  },
  (error) => {
    const status = error?.response?.status
    const msg = error?.response?.data?.msg || error?.message || '网络异常，请稍后重试'
    if (status === 401) {
      clearToken()
      if (window.location.pathname !== '/login') {
        window.location.assign('/login')
      }
    }
    ElMessage.error(msg)
    if (status !== 401) {
      reportError(error, {
        kind: 'request',
        status,
        url: `${(error?.config?.method || 'get').toUpperCase()} ${error?.config?.baseURL || ''}${error?.config?.url || ''}`,
      })
    }
    return Promise.reject(error)
  },
)

export function request<T>(config: AxiosRequestConfig): Promise<T> {
  return service.request<unknown, T>(config)
}

export default service
