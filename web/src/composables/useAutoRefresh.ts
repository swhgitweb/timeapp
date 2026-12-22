import { onMounted, onUnmounted } from 'vue'

interface AutoRefreshOptions {
  /** 轮询间隔，默认 30 秒 */
  intervalMs?: number
  /** 是否在窗口重新获得焦点时立即刷新，默认 true */
  refreshOnFocus?: boolean
}

/**
 * 多端同步的轻量实现：
 * 定时轮询 + 页面重新可见/获得焦点时立即刷新。
 * 上次刷新未结束时跳过本次，避免请求堆叠。
 */
export function useAutoRefresh(refresh: () => void | Promise<void>, options: AutoRefreshOptions = {}) {
  const { intervalMs = 30000, refreshOnFocus = true } = options

  let timer: number | undefined
  let running = false

  async function run() {
    if (running) return
    if (document.visibilityState !== 'visible') return
    running = true
    try {
      await refresh()
    } catch {
      // 自动刷新失败不打断用户操作，下一次轮询会重试
    } finally {
      running = false
    }
  }

  function onVisible() {
    if (document.visibilityState === 'visible') void run()
  }

  onMounted(() => {
    timer = window.setInterval(() => void run(), intervalMs)
    document.addEventListener('visibilitychange', onVisible)
    if (refreshOnFocus) window.addEventListener('focus', onVisible)
  })

  onUnmounted(() => {
    if (timer) window.clearInterval(timer)
    document.removeEventListener('visibilitychange', onVisible)
    window.removeEventListener('focus', onVisible)
  })

  return { refreshNow: run }
}
