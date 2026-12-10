import { request } from './http'
import type { FocusHabit, FocusTask, TaskList } from './types'

// ---------- 清单 ----------

export function listLists(): Promise<TaskList[]> {
  return request<TaskList[]>({ url: '/lists' })
}

export function createList(name: string, color = '#4772FA'): Promise<TaskList> {
  return request<TaskList>({ url: '/lists', method: 'POST', data: { name, color } })
}

export function updateList(
  id: number,
  payload: { name: string; color: string; sortOrder: number; archived: boolean },
): Promise<TaskList> {
  return request<TaskList>({ url: `/lists/${id}`, method: 'PUT', data: payload })
}

export function deleteList(id: number): Promise<void> {
  return request<void>({ url: `/lists/${id}`, method: 'DELETE' })
}

// ---------- 任务 ----------

export function listTasks(): Promise<FocusTask[]> {
  return request<FocusTask[]>({ url: '/tasks' })
}

export function createTask(title: string, listId: number | null = null): Promise<FocusTask> {
  return request<FocusTask>({ url: '/tasks', method: 'POST', data: { title, listId } })
}

export function updateTask(
  id: number,
  payload: { title: string; listId: number | null; completed: boolean; version: number },
): Promise<FocusTask> {
  return request<FocusTask>({ url: `/tasks/${id}`, method: 'PUT', data: payload })
}

export function deleteTask(id: number): Promise<void> {
  return request<void>({ url: `/tasks/${id}`, method: 'DELETE' })
}

// ---------- 习惯 ----------

export function listHabits(): Promise<FocusHabit[]> {
  return request<FocusHabit[]>({ url: '/habits' })
}

export function createHabit(name: string, color = '#22A06B'): Promise<FocusHabit> {
  return request<FocusHabit>({ url: '/habits', method: 'POST', data: { name, color } })
}

export function deleteHabit(id: number): Promise<void> {
  return request<void>({ url: `/habits/${id}`, method: 'DELETE' })
}