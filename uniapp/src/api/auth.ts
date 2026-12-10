import { request, ApiError } from './http'
import type { AuthStatusVo, UserVo } from './types'

/** 健康检查（无需登录） */
export function health(): Promise<{ status: string }> {
  return request<{ status: string }>({ url: '/health' })
}

/** 令牌登录态探测：令牌失效返回 authenticated=false，不抛 401 */
export function tokenStatus(): Promise<AuthStatusVo> {
  return request<AuthStatusVo>({ url: '/auth/token/status' })
}

export interface TokenLoginVo {
  token: string
  expiresIn: number
  user: UserVo
}

export function tokenLogin(username: string, password: string): Promise<TokenLoginVo> {
  return request<TokenLoginVo>({
    url: '/auth/token/login',
    method: 'POST',
    data: { username, password },
  })
}

export function initialize(
  username: string,
  password: string,
  displayName: string,
  timezone = 'Asia/Shanghai',
): Promise<UserVo> {
  if (!username || !password) return Promise.reject(new ApiError('请填写用户名和密码', 40000))
  return request<UserVo>({
    url: '/auth/initialize',
    method: 'POST',
    data: { username, password, displayName, timezone },
  })
}

export function tokenLogout(): Promise<void> {
  return request<void>({ url: '/auth/token/logout', method: 'POST' })
}