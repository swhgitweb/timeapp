import { defineStore } from 'pinia'
import { computed, ref } from 'vue'
import { listHabits, listTasks } from '../api/basic'
import { createSession, getSummary } from '../api/session'
import type { FocusHabit, FocusTask, SessionCreateReq } from '../api/types'
import { dateStr } from '../utils/time'

type Phase = 'idle' | 'running' | 'paused'
type Mode = 'countdown' | 'countup'

const STORAGE_KEY = 'timer_state'

function uuid(): string {
  const c = (globalThis as unknown as { crypto?: { randomUUID?: () => string } }).crypto
  if (c && typeof c.randomUUID === 'function') return c.randomUUID()
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (ch) => {
    const r = (Math.random() * 16) | 0
    const v = ch === 'x' ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
}

/**
 * 计时内核：与 Kotlin 版一致，只用时间戳差值计算已专注时长，
 * 切后台/息屏不会累计误差；状态变更即时落本地存储，进程被杀后可恢复。
 */
export const useTimerStore = defineStore('timer', () => {
  const phase = ref<Phase>('idle')
  const mode = ref<Mode>('countdown')
  const presetSec = ref(1500)

  const taskId = ref<number | null>(null)
  const habitId = ref<number | null>(null)
  const taskTitle = ref('')
  const note = ref('')

  const nowMs = ref(Date.now())
  const startedAtMs = ref(0)
  const pausedAtMs = ref<number | null>(null)
  const pausedTotalMs = ref(0)
  const clientId = ref('')

  const saving = ref(false)
  const todaySec = ref(0)
  const tasks = ref<FocusTask[]>([])
  const habits = ref<FocusHabit[]>([])
  const lastSaved = ref<{ durationSec: number; status: string; taskTitle: string } | null>(null)

  let ticker: ReturnType<typeof setInterval> | null = null

  const running = computed(() => phase.value !== 'idle')

  /** 已专注毫秒：当前时刻 − 开始 − 累计暂停 */
  const elapsedMs = computed(() => {
    if (phase.value === 'idle') return 0
    const end = pausedAtMs.value ?? nowMs.value
    return Math.max(0, end - startedAtMs.value - pausedTotalMs.value)
  })

  const remainingMs = computed(() =>
    mode.value === 'countdown' ? Math.max(0, presetSec.value * 1000 - elapsedMs.value) : 0,
  )

  const displayMs = computed(() => {
    if (phase.value === 'idle') return mode.value === 'countdown' ? presetSec.value * 1000 : 0
    return mode.value === 'countdown' ? remainingMs.value : elapsedMs.value
  })

  const progress = computed(() => {
    const total = presetSec.value * 1000
    if (total <= 0) return 0
    const value = mode.value === 'countdown' ? displayMs.value / total : elapsedMs.value / total
    return Math.min(1, Math.max(0, value))
  })

  function startTicker() {
    if (ticker) return
    ticker = setInterval(() => {
      if (phase.value !== 'running') return
      nowMs.value = Date.now()
      if (mode.value === 'countdown' && remainingMs.value <= 0) autoFinish()
    }, 250)
  }

  function stopTicker() {
    if (ticker) {
      clearInterval(ticker)
      ticker = null
    }
  }

  function chooseMode(next: Mode) {
    if (phase.value !== 'idle') return
    mode.value = next
    persist()
  }

  function setPreset(sec: number) {
    if (phase.value !== 'idle') return
    presetSec.value = Math.min(10800, Math.max(60, Math.round(sec)))
    persist()
  }

  function associateTask(task: FocusTask | null) {
    if (phase.value !== 'idle') return
    taskId.value = task ? task.id : null
    habitId.value = null
    taskTitle.value = task ? task.title : ''
    persist()
  }

  function associateHabit(habit: FocusHabit | null) {
    if (phase.value !== 'idle') return
    habitId.value = habit ? habit.id : null
    taskId.value = null
    taskTitle.value = habit ? habit.name : ''
    persist()
  }

  /** 应用常用专注：模式、时长、关联与笔记模板一次性带入 */
  function applyPreset(preset: {
    mode: Mode
    plannedSec: number | null
    taskId: number | null
    habitId: number | null
    taskTitle: string
    note: string
  }) {
    if (phase.value !== 'idle') return
    mode.value = preset.mode
    presetSec.value = Math.min(10800, Math.max(60, preset.plannedSec ?? 1500))
    taskId.value = preset.taskId
    habitId.value = preset.habitId
    taskTitle.value = preset.taskTitle
    note.value = preset.note
    persist()
  }

  function start() {
    if (phase.value !== 'idle' || saving.value) return
    lastSaved.value = null
    clientId.value = uuid()
    startedAtMs.value = Date.now()
    pausedAtMs.value = null
    pausedTotalMs.value = 0
    nowMs.value = startedAtMs.value
    phase.value = 'running'
    persist()
    startTicker()
  }

  function pause() {
    if (phase.value !== 'running') return
    pausedAtMs.value = Date.now()
    nowMs.value = pausedAtMs.value
    phase.value = 'paused'
    persist()
    stopTicker()
  }

  function resume() {
    if (phase.value !== 'paused') return
    pausedTotalMs.value += Date.now() - (pausedAtMs.value ?? Date.now())
    pausedAtMs.value = null
    nowMs.value = Date.now()
    phase.value = 'running'
    persist()
    startTicker()
  }

  /** 手动结束：倒计时未走完算中断，正计时算完成 */
  function finish() {
    if (phase.value === 'idle') return
    const endMs = pausedAtMs.value ?? Date.now()
    const elapsed = endMs - startedAtMs.value - pausedTotalMs.value
    const durationSec = Math.floor(elapsed / 1000)
    if (durationSec < 1) {
      resetTimer()
      clearPersist()
      return
    }
    const status = mode.value === 'countdown' && elapsed < presetSec.value * 1000 ? 'aborted' : 'completed'
    void submit(endMs, durationSec, status)
  }

  function autoFinish() {
    if (phase.value === 'idle' || saving.value) return
    const pausedSec = Math.floor(pausedTotalMs.value / 1000)
    const endedMs = startedAtMs.value + presetSec.value * 1000 + pausedSec * 1000
    void submit(endedMs, presetSec.value, 'completed')
  }

  function discard() {
    resetTimer()
    clearPersist()
    uni.showToast({ title: '本次未记录', icon: 'none' })
  }

  async function submit(endMs: number, durationSec: number, status: 'completed' | 'aborted') {
    if (saving.value) return
    const payload: SessionCreateReq = {
      clientId: clientId.value || uuid(),
      taskId: taskId.value,
      habitId: habitId.value,
      taskTitle: taskTitle.value.trim().slice(0, 100),
      note: note.value.trim().slice(0, 2000),
      mode: mode.value,
      plannedSec: mode.value === 'countdown' ? presetSec.value : null,
      startedAt: new Date(startedAtMs.value).toISOString(),
      endedAt: new Date(endMs).toISOString(),
      durationSec: Math.max(1, Math.round(durationSec)),
      pausedSec: Math.floor(pausedTotalMs.value / 1000),
      status,
      source: 'timer',
    }
    saving.value = true
    try {
      await createSession(payload)
      lastSaved.value = { durationSec: payload.durationSec, status, taskTitle: payload.taskTitle }
      const minutes = Math.max(1, Math.round(payload.durationSec / 60))
      uni.showToast({
        title: status === 'completed' ? `已记录 ${minutes} 分钟` : `已记录中断 ${minutes} 分钟`,
        icon: 'none',
      })
      resetTimer()
      clearPersist()
      await loadToday()
    } catch (e) {
      const msg = e instanceof Error ? e.message : '保存失败'
      uni.showToast({ title: msg, icon: 'none' })
      phase.value = 'idle'
      pausedAtMs.value = null
      stopTicker()
      clearPersist()
    } finally {
      saving.value = false
    }
  }

  function resetTimer() {
    phase.value = 'idle'
    startedAtMs.value = 0
    pausedAtMs.value = null
    pausedTotalMs.value = 0
    clientId.value = ''
    nowMs.value = Date.now()
    stopTicker()
  }

  async function loadOptions() {
    try {
      const list = await listTasks()
      tasks.value = list.filter((t) => !t.completed)
    } catch (e) {
      tasks.value = []
    }
    try {
      const list = await listHabits()
      habits.value = list.filter((h) => !h.archived)
    } catch (e) {
      habits.value = []
    }
  }

  async function loadToday() {
    const today = dateStr()
    try {
      const summary = await getSummary(today, today)
      todaySec.value = summary.totalSec
    } catch (e) {
      // 拉取失败时保留旧值
    }
  }

  // ---------- 本地持久化 ----------

  function persist() {
    if (phase.value === 'idle') return
    uni.setStorageSync(STORAGE_KEY, {
      phase: phase.value,
      mode: mode.value,
      presetSec: presetSec.value,
      startedAt: startedAtMs.value,
      pausedAt: pausedAtMs.value,
      pausedTotal: pausedTotalMs.value,
      taskId: taskId.value,
      habitId: habitId.value,
      taskTitle: taskTitle.value,
      note: note.value,
      clientId: clientId.value,
    })
  }

  function clearPersist() {
    uni.removeStorageSync(STORAGE_KEY)
  }

  function restore() {
    const raw = uni.getStorageSync(STORAGE_KEY)
    if (!raw || typeof raw !== 'object') return
    const s = raw as Record<string, unknown>
    const savedPhase = s.phase
    phase.value = savedPhase === 'running' || savedPhase === 'paused' ? savedPhase : 'idle'
    if (phase.value === 'idle') return
    mode.value = s.mode === 'countup' ? 'countup' : 'countdown'
    presetSec.value = Number(s.presetSec) || 1500
    startedAtMs.value = Number(s.startedAt) || 0
    pausedTotalMs.value = Number(s.pausedTotal) || 0
    pausedAtMs.value = s.pausedAt ? Number(s.pausedAt) : null
    taskId.value = (s.taskId as number | null) ?? null
    habitId.value = (s.habitId as number | null) ?? null
    taskTitle.value = String(s.taskTitle || '')
    note.value = String(s.note || '')
    clientId.value = String(s.clientId || '')
    nowMs.value = Date.now()

    // 暂停期间离开：把这段空白补进累计暂停，保持读数
    if (pausedAtMs.value) {
      pausedTotalMs.value += Math.max(0, nowMs.value - pausedAtMs.value)
      pausedAtMs.value = nowMs.value
    }
    // 倒计时已到期：按完成补记
    if (mode.value === 'countdown' && nowMs.value - startedAtMs.value - pausedTotalMs.value >= presetSec.value * 1000) {
      autoFinish()
      return
    }
    if (phase.value === 'running') startTicker()
  }

  return {
    phase,
    mode,
    presetSec,
    taskId,
    habitId,
    taskTitle,
    note,
    saving,
    todaySec,
    tasks,
    habits,
    lastSaved,
    running,
    elapsedMs,
    remainingMs,
    displayMs,
    progress,
    chooseMode,
    setPreset,
    associateTask,
    associateHabit,
    applyPreset,
    start,
    pause,
    resume,
    finish,
    discard,
    loadOptions,
    loadToday,
    restore,
  }
})