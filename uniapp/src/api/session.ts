import { request } from './http'
import type {
  DailyVo,
  FocusPreset,
  FocusPresetPayload,
  SessionCreateReq,
  SessionUpdateReq,
  SessionVo,
  SummaryVo,
  TaskStatVo,
} from './types'

/** 创建专注记录（clientId 幂等，重复提交返回已有记录） */
export function createSession(payload: SessionCreateReq): Promise<SessionVo> {
  return request<SessionVo>({ url: '/sessions', method: 'POST', data: payload as unknown as Record<string, unknown> })
}

export function listSessions(params: { from?: string; to?: string; limit?: number } = {}): Promise<SessionVo[]> {
  return request<SessionVo[]>({ url: '/sessions', data: params as Record<string, unknown> })
}

export function updateSession(id: number, payload: SessionUpdateReq): Promise<SessionVo> {
  return request<SessionVo>({
    url: `/sessions/${id}`,
    method: 'PATCH',
    data: payload as unknown as Record<string, unknown>,
  })
}

export function deleteSession(id: number): Promise<void> {
  return request<void>({ url: `/sessions/${id}`, method: 'DELETE' })
}

export function getSession(id: number): Promise<SessionVo> {
  return request<SessionVo>({ url: `/sessions/${id}` })
}

/** 批量删除记录，返回实际删除条数 */
export function batchDeleteSessions(ids: number[]): Promise<number> {
  return request<number>({
    url: '/sessions/batch-delete',
    method: 'POST',
    data: { ids } as unknown as Record<string, unknown>,
  })
}

/** 清空记录；不传 from/to 时清空全部，返回实际删除条数 */
export function clearSessions(params: { from?: string; to?: string } = {}): Promise<number> {
  return request<number>({
    url: '/sessions/clear',
    method: 'POST',
    data: params as unknown as Record<string, unknown>,
  })
}

export function getSummary(from?: string, to?: string): Promise<SummaryVo> {
  return request<SummaryVo>({ url: '/stats/summary', data: { from, to } })
}

export function getDaily(from: string, to: string): Promise<DailyVo[]> {
  return request<DailyVo[]>({ url: '/stats/daily', data: { from, to } })
}

export function getByTask(from: string, to: string, limit = 20): Promise<TaskStatVo[]> {
  return request<TaskStatVo[]>({ url: '/stats/by-task', data: { from, to, limit } })
}

// ---------- 常用专注 ----------

export function listPresets(): Promise<FocusPreset[]> {
  return request<FocusPreset[]>({ url: '/presets' })
}

export function createPreset(payload: FocusPresetPayload): Promise<FocusPreset> {
  return request<FocusPreset>({ url: '/presets', method: 'POST', data: payload as unknown as Record<string, unknown> })
}

export function updatePreset(id: number, payload: FocusPresetPayload): Promise<FocusPreset> {
  return request<FocusPreset>({
    url: `/presets/${id}`,
    method: 'PUT',
    data: payload as unknown as Record<string, unknown>,
  })
}

export function deletePreset(id: number): Promise<void> {
  return request<void>({ url: `/presets/${id}`, method: 'DELETE' })
}