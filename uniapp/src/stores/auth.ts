import { defineStore } from 'pinia'
import { ref } from 'vue'
import * as authApi from '../api/auth'
import { ApiError, clearToken, getToken, setToken } from '../api/http'
import type { UserVo } from '../api/types'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(getToken())
  const user = ref<UserVo | null>(null)
  const initialized = ref(true)
  const checked = ref(false)

  /** 启动时校验本地令牌；网络异常时保留登录态，交给后续请求判定 */
  async function check(): Promise<boolean> {
    if (!getToken()) {
      checked.value = true
      return false
    }
    try {
      const status = await authApi.tokenStatus()
      initialized.value = status.initialized
      if (status.authenticated && status.user) {
        user.value = status.user
        token.value = getToken()
        checked.value = true
        return true
      }
      clearToken()
      token.value = ''
      user.value = null
      checked.value = true
      return false
    } catch (e) {
      checked.value = true
      if (e instanceof ApiError && e.code === 40100) {
        clearToken()
        token.value = ''
        user.value = null
        return false
      }
      return !!getToken()
    }
  }

  async function login(username: string, password: string): Promise<void> {
    const res = await authApi.tokenLogin(username, password)
    setToken(res.token)
    token.value = res.token
    user.value = res.user
    initialized.value = true
  }

  async function initializeAndLogin(
    username: string,
    password: string,
    displayName: string,
  ): Promise<void> {
    await authApi.initialize(username, password, displayName || username)
    await login(username, password)
  }

  async function refreshStatus(): Promise<void> {
    const status = await authApi.tokenStatus()
    initialized.value = status.initialized
    if (status.user) user.value = status.user
  }

  async function logout(): Promise<void> {
    try {
      await authApi.tokenLogout()
    } catch (e) {
      // 网络异常也允许本地退出
    }
    clearToken()
    token.value = ''
    user.value = null
    uni.reLaunch({ url: '/pages/login/index' })
  }

  return { token, user, initialized, checked, check, login, initializeAndLogin, refreshStatus, logout }
})