/** 统一请求封装：Token 注入、信封解包、401 跳登录。 */

export interface Envelope<T> {
  code: number
  message?: string
  data?: T
}

export class ApiError extends Error {
  code: number
  constructor(message: string, code = -1) {
    super(message)
    this.code = code
  }
}

const TOKEN_KEY = 'auth_token'
const SERVER_KEY = 'server_base_url'

export function getToken(): string {
  return (uni.getStorageSync(TOKEN_KEY) as string) || ''
}

export function setToken(token: string): void {
  uni.setStorageSync(TOKEN_KEY, token)
}

export function clearToken(): void {
  uni.removeStorageSync(TOKEN_KEY)
}

/** 自定义服务地址；为空则使用构建期地址或同源 /api（H5 走 Vite 代理） */
export function getServerBase(): string {
  const saved = (uni.getStorageSync(SERVER_KEY) as string) || ''
  return saved ? saved.replace(/\/+$/, '') : (import.meta.env.VITE_API_BASE || '')
}

export function setServerBase(raw: string): string {
  let v = (raw || '').trim()
  if (!v) {
    uni.removeStorageSync(SERVER_KEY)
    return ''
  }
  if (!/^https?:\/\//i.test(v)) v = `http://${v}`
  v = v.replace(/\/+$/, '')
  uni.setStorageSync(SERVER_KEY, v)
  return v
}

type Method = 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'

export interface RequestOptions {
  url: string
  method?: Method
  data?: Record<string, unknown> | unknown
  /** 查询参数，undefined / null / 空串会被忽略 */
  params?: Record<string, string | number | boolean | undefined | null>
  /** 超时毫秒数，默认 10 秒 */
  timeout?: number
}

/** 发请求并解包 {code,message,data}；code!==0 抛 ApiError */
export function request<T>(options: RequestOptions): Promise<T> {
  const base = getServerBase()
  const query = options.params
    ? Object.entries(options.params)
        .filter(([, value]) => value !== undefined && value !== null && value !== '')
        .map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(String(value))}`)
        .join('&')
    : ''
  const url = `${base}/api${options.url}${query ? `?${query}` : ''}`
  const token = getToken()
  const header: Record<string, string> = { 'Content-Type': 'application/json' }
  if (token) header['X-Token'] = token

  return new Promise<T>((resolve, reject) => {
    uni.request({
      url,
      method: options.method || 'GET',
      data: options.data as never,
      header,
      timeout: options.timeout ?? 10000,
      success: (res) => {
        const body = res.data as Envelope<T>
        if (body && typeof body === 'object' && 'code' in body) {
          if (body.code === 0) {
            resolve(body.data as T)
            return
          }
          if (body.code === 40100) {
            clearToken()
            uni.reLaunch({ url: '/pages/login/index' })
          }
          reject(new ApiError(body.message || '请求失败', body.code))
          return
        }
        if (res.statusCode >= 400) {
          reject(new ApiError(`服务异常（${res.statusCode}）`, -1))
          return
        }
        resolve(body as unknown as T)
      },
      fail: () => {
        reject(new ApiError('无法连接服务器，请检查服务地址与网络', -1))
      },
    })
  })
}