/** 与后端 VO/DTO 对齐的类型定义 */

export interface UserVo {
  id: number
  username: string
  displayName: string
  timezone: string
}

export interface AuthStatusVo {
  initialized: boolean
  authenticated: boolean
  user: UserVo | null
}

export type SessionStatus = 'completed' | 'aborted'
export type SessionMode = 'countup' | 'countdown'

export interface SessionVo {
  id: number
  clientId: string
  taskId: number | null
  habitId: number | null
  taskTitle: string
  note: string
  mode: SessionMode
  plannedSec: number | null
  startedAt: string
  endedAt: string
  durationSec: number
  pausedSec: number
  status: SessionStatus
  source: string
  sessionDate: string
  version: number
}

export interface SessionCreateReq {
  clientId: string
  taskId: number | null
  habitId: number | null
  taskTitle: string
  note: string
  mode: SessionMode
  plannedSec: number | null
  startedAt: string
  endedAt: string
  durationSec: number
  pausedSec: number
  status: SessionStatus
  source: 'timer' | 'manual'
}

export interface SessionUpdateReq {
  taskId: number | null
  habitId: number | null
  taskTitle: string
  note: string
  startedAt: string
  endedAt: string
  durationSec: number
  pausedSec: number
  version: number
}

export interface FocusTask {
  id: number
  title: string
  listId: number | null
  note: string
  completed: boolean
  version: number
}

export interface FocusHabit {
  id: number
  name: string
  color: string
  archived: boolean
}

export interface TaskList {
  id: number
  name: string
  color: string
  sortOrder: number
  archived: boolean
}

export interface FocusPreset {
  id: number
  name: string
  mode: SessionMode
  plannedSec: number | null
  taskId: number | null
  habitId: number | null
  noteTemplate: string
  sortOrder: number
}

export type FocusPresetPayload = Omit<FocusPreset, 'id'>

export interface SummaryVo {
  totalSec: number
  pomodoroCount: number
  abortedCount: number
  activeDays: number
}

export interface DailyVo {
  date: string
  totalSec: number
  pomodoroCount: number
}

export interface TaskStatVo {
  taskTitle: string
  totalSec: number
  pomodoroCount: number
  sessionCount: number
}