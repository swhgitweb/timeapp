import { request } from './http'

export interface CalendarSubscription {
  id: number
  url: string
  name: string
  color: string
  enabled: boolean
  lastRefreshedAt: string | null
  lastError: string | null
}

export interface SubscriptionPayload {
  url: string
  name: string
  color: string
  enabled: boolean
}

export interface RefreshResult {
  ok: boolean
  notModified?: boolean
  eventCount?: number | null
  lastError: string | null
}

export interface ExportStatus {
  enabled: boolean
  url: string | null
}

export function listSubscriptions(): Promise<CalendarSubscription[]> {
  return request<CalendarSubscription[]>({ url: '/calendar/subscriptions' })
}

export function createSubscription(data: SubscriptionPayload): Promise<CalendarSubscription> {
  return request<CalendarSubscription>({ url: '/calendar/subscriptions', method: 'POST', data, timeout: 30000 })
}

export function updateSubscription(id: number, data: SubscriptionPayload): Promise<CalendarSubscription> {
  return request<CalendarSubscription>({ url: `/calendar/subscriptions/${id}`, method: 'PUT', data, timeout: 30000 })
}

export function deleteSubscription(id: number): Promise<void> {
  return request<void>({ url: `/calendar/subscriptions/${id}`, method: 'DELETE' })
}

export function refreshSubscription(id: number): Promise<RefreshResult> {
  return request<RefreshResult>({ url: `/calendar/subscriptions/${id}/refresh`, method: 'POST', timeout: 60000 })
}

export function getCalendarExport(): Promise<ExportStatus> {
  return request<ExportStatus>({ url: '/calendar/export' })
}

export function enableCalendarExport(): Promise<ExportStatus> {
  return request<ExportStatus>({ url: '/calendar/export', method: 'POST' })
}

export function revokeCalendarExport(): Promise<void> {
  return request<void>({ url: '/calendar/export', method: 'DELETE' })
}