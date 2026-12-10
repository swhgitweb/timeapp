<template>
  <view class="page">
    <view class="card user-card">
      <view class="avatar">{{ initial }}</view>
      <view class="user-main">
        <text class="user-name">{{ auth.user?.displayName || auth.user?.username || '未登录' }}</text>
        <text class="muted">{{ auth.user?.username }} · {{ auth.user?.timezone }}</text>
      </view>
    </view>

    <view class="card">
      <text class="section-title">服务地址</text>
      <input v-model="serverUrl" class="input" placeholder="留空走同源代理；App 填电脑局域网 IP" />
      <view class="row-actions">
        <view class="ghost" @tap="testConnection"><text>{{ testing ? '测试中…' : '保存并测试' }}</text></view>
        <text v-if="testMessage" :class="['msg', testOk ? 'ok' : 'bad']">{{ testMessage }}</text>
      </view>
    </view>

    <view class="card">
      <view class="section-head">
        <text class="section-title">清单</text>
        <view class="head-actions">
          <text v-if="settings && settings.visibleListIds.length" class="link" @tap="showAllLists">全部显示</text>
          <text class="add" @tap="addingList = !addingList">{{ addingList ? '收起' : '+ 新增' }}</text>
        </view>
      </view>

      <view v-if="addingList" class="new-form">
        <input v-model="newListName" class="input" maxlength="30" placeholder="清单名称，例如：工作" />
        <view class="swatch-row">
          <view
            v-for="color in COLORS"
            :key="color"
            :class="['swatch', newListColor === color ? 'active' : '']"
            :style="{ background: color }"
            @tap="newListColor = color"
          ></view>
        </view>
        <view class="form-actions">
          <text class="link" @tap="addingList = false">取消</text>
          <view :class="['mini-btn', addingListLoading ? 'disabled' : '']" @tap="addingListLoading ? null : saveList()">添加</view>
        </view>
      </view>

      <text v-if="!lists.length" class="muted">暂无清单</text>
      <view v-for="list in lists" :key="list.id" class="list-block">
        <view class="item">
          <view class="color-dot" :style="{ background: list.color }" @tap="editingListId = editingListId === list.id ? null : list.id"></view>
          <view class="item-main">
            <text class="item-name">{{ list.name }}</text>
            <text class="item-sub">{{ taskCount(list.id) }} 项未完成</text>
          </view>
          <switch
            :checked="isListVisible(list.id)"
            :disabled="settingsSaving"
            color="#4772fa"
            class="mini-switch"
            @change="toggleVisible(list)"
          />
          <text class="del" @tap="removeList(list)">删除</text>
        </view>
        <view v-if="editingListId === list.id" class="swatch-row indented">
          <view
            v-for="color in COLORS"
            :key="color"
            :class="['swatch', list.color === color ? 'active' : '']"
            :style="{ background: color }"
            @tap="saveListColor(list, color)"
          ></view>
          <text class="hint">点击色块修改清单颜色</text>
        </view>
      </view>
      <text v-if="lists.length" class="hint">清单开关控制是否显示在日历中</text>
    </view>

    <view class="card">
      <view class="section-head">
        <text class="section-title">任务</text>
        <text class="add" @tap="addTask">+ 新增</text>
      </view>
      <text v-if="!tasks.length" class="muted">暂无任务</text>
      <view v-for="task in tasks" :key="task.id" class="item">
        <view :class="['check', task.completed ? 'on' : '']" @tap="toggleTask(task)">{{ task.completed ? '✓' : '' }}</view>
        <view class="item-main">
          <text :class="['item-name', task.completed ? 'done' : '']">{{ task.title }}</text>
          <text v-if="task.listId" class="item-sub">{{ listName(task.listId) }}</text>
        </view>
        <text class="del" @tap="removeTask(task)">删除</text>
      </view>
    </view>

    <view class="card">
      <view class="section-head">
        <text class="section-title">习惯</text>
        <text class="add" @tap="addHabit">+ 新增</text>
      </view>
      <text v-if="!habits.length" class="muted">暂无习惯</text>
      <view v-for="habit in habits" :key="habit.id" class="item">
        <view class="color-dot" :style="{ background: habit.color }"></view>
        <view class="item-main">
          <text :class="['item-name', habit.archived ? 'done' : '']">{{ habit.name }}</text>
          <text v-if="habit.archived" class="item-sub">已归档</text>
        </view>
        <text class="del" @tap="removeHabit(habit)">删除</text>
      </view>
    </view>

    <button class="logout" @tap="onLogout">退出登录</button>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import {
  createHabit,
  createList,
  createTask,
  deleteHabit,
  deleteList,
  deleteTask,
  listHabits,
  listLists,
  listTasks,
  updateList,
  updateTask,
} from '../../api/basic'
import { health } from '../../api/auth'
import { getCalendarSettings, updateCalendarSettings, type CalendarSettings } from '../../api/calendar'
import { getServerBase, setServerBase } from '../../api/http'
import type { FocusHabit, FocusTask, TaskList } from '../../api/types'
import { useAuthStore } from '../../stores/auth'

const COLORS = ['#4772fa', '#34a853', '#f5a623', '#e05c5c', '#8b5cf6', '#14b8a6']

const auth = useAuthStore()

const serverUrl = ref(getServerBase())
const testing = ref(false)
const testOk = ref(false)
const testMessage = ref('')

const tasks = ref<FocusTask[]>([])
const habits = ref<FocusHabit[]>([])
const lists = ref<TaskList[]>([])
const settings = ref<CalendarSettings | null>(null)
const settingsSaving = ref(false)

const addingList = ref(false)
const addingListLoading = ref(false)
const newListName = ref('')
const newListColor = ref(COLORS[0])
const editingListId = ref<number | null>(null)

const initial = computed(() => {
  const name = auth.user?.displayName || auth.user?.username || '番'
  return name.slice(0, 1).toUpperCase()
})

function listName(id: number): string {
  return lists.value.find((list) => list.id === id)?.name || ''
}

function taskCount(listId: number): number {
  return tasks.value.filter((task) => task.listId === listId && !task.completed).length
}

function isListVisible(id: number): boolean {
  const visible = settings.value?.visibleListIds || []
  return visible.length === 0 || visible.includes(id)
}

async function loadAll() {
  try {
    tasks.value = await listTasks()
  } catch (e) {
    tasks.value = []
  }
  try {
    habits.value = await listHabits()
  } catch (e) {
    habits.value = []
  }
  try {
    lists.value = await listLists()
  } catch (e) {
    lists.value = []
  }
  try {
    settings.value = await getCalendarSettings()
  } catch (e) {
    settings.value = null
  }
}

async function testConnection() {
  const saved = setServerBase(serverUrl.value)
  serverUrl.value = saved
  testing.value = true
  testMessage.value = ''
  try {
    const res = await health()
    testOk.value = res.status === 'UP'
    testMessage.value = testOk.value ? '可连接，服务正常' : '连接异常'
    if (testOk.value) loadAll()
  } catch (e) {
    testOk.value = false
    testMessage.value = e instanceof Error ? e.message : '连接失败'
  } finally {
    testing.value = false
  }
}

function promptInput(title: string, placeholder: string): Promise<string | null> {
  return new Promise((resolve) => {
    uni.showModal({
      title,
      editable: true,
      placeholderText: placeholder,
      success: (res) => resolve(res.confirm ? (res.content || '').trim() || null : null),
      fail: () => resolve(null),
    })
  })
}

function chooseIndex(itemList: string[]): Promise<number> {
  return new Promise((resolve) => {
    uni.showActionSheet({
      itemList,
      success: (res) => resolve(res.tapIndex),
      fail: () => resolve(-1),
    })
  })
}

function confirmDelete(content: string): Promise<boolean> {
  return new Promise((resolve) => {
    uni.showModal({
      title: '删除确认',
      content,
      success: (res) => resolve(!!res.confirm),
      fail: () => resolve(false),
    })
  })
}

async function saveList() {
  const name = newListName.value.trim()
  if (!name) {
    uni.showToast({ title: '请输入清单名称', icon: 'none' })
    return
  }
  addingListLoading.value = true
  try {
    await createList(name.slice(0, 30), newListColor.value)
    newListName.value = ''
    newListColor.value = COLORS[lists.value.length % COLORS.length]
    addingList.value = false
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '新增失败', icon: 'none' })
  } finally {
    addingListLoading.value = false
  }
}

async function saveListColor(list: TaskList, color: string) {
  try {
    const saved = await updateList(list.id, {
      name: list.name, color, sortOrder: list.sortOrder, archived: list.archived,
    })
    lists.value = lists.value.map((item) => (item.id === list.id ? saved : item))
    editingListId.value = null
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '修改颜色失败', icon: 'none' })
  }
}

async function toggleVisible(list: TaskList) {
  if (settingsSaving.value) return
  settingsSaving.value = true
  try {
    if (!settings.value) settings.value = await getCalendarSettings()
    const allIds = lists.value.filter((item) => !item.archived).map((item) => item.id)
    const current = settings.value.visibleListIds
    let next: number[]
    if (current.includes(-1)) next = [list.id]
    else if (!current.length) next = allIds.filter((id) => id !== list.id)
    else next = current.includes(list.id) ? current.filter((id) => id !== list.id) : [...current, list.id]
    if (next.length === allIds.length) next = []
    else if (!next.length) next = [-1]
    settings.value = await updateCalendarSettings({ visibleListIds: next })
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存显示设置失败', icon: 'none' })
    await loadAll()
  } finally {
    settingsSaving.value = false
  }
}

async function showAllLists() {
  if (settingsSaving.value) return
  settingsSaving.value = true
  try {
    settings.value = await updateCalendarSettings({ visibleListIds: [] })
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存显示设置失败', icon: 'none' })
  } finally {
    settingsSaving.value = false
  }
}

async function addTask() {
  const title = await promptInput('新增任务', '任务名称')
  if (!title) return
  let listId: number | null = null
  const active = lists.value.filter((list) => !list.archived)
  if (active.length) {
    const index = await chooseIndex([...active.map((list) => list.name), '不加入清单'])
    if (index < 0) return
    listId = index < active.length ? active[index].id : null
  }
  try {
    await createTask(title, listId)
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '新增失败', icon: 'none' })
  }
}

async function toggleTask(task: FocusTask) {
  try {
    await updateTask(task.id, {
      title: task.title, listId: task.listId, completed: !task.completed, version: task.version,
    })
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '更新失败', icon: 'none' })
  }
}

async function removeTask(task: FocusTask) {
  if (!(await confirmDelete(`删除任务「${task.title}」？`))) return
  try {
    await deleteTask(task.id)
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
  }
}

async function addHabit() {
  const name = await promptInput('新增习惯', '习惯名称')
  if (!name) return
  try {
    await createHabit(name, COLORS[habits.value.length % COLORS.length])
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '新增失败', icon: 'none' })
  }
}

async function removeHabit(habit: FocusHabit) {
  if (!(await confirmDelete(`删除习惯「${habit.name}」？`))) return
  try {
    await deleteHabit(habit.id)
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
  }
}

async function removeList(list: TaskList) {
  if (!(await confirmDelete(`删除清单「${list.name}」？清单下任务会保留。`))) return
  try {
    await deleteList(list.id)
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
  }
}

function onLogout() {
  uni.showModal({
    title: '退出登录',
    content: '确定退出当前账号？',
    success: (res) => {
      if (res.confirm) auth.logout()
    },
  })
}

onShow(() => {
  loadAll()
})
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 14px 16px 32px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.card {
  background: #ffffff;
  border-radius: 14px;
  padding: 16px;
}

.user-card {
  display: flex;
  align-items: center;
  gap: 14px;
}

.avatar {
  width: 46px;
  height: 46px;
  border-radius: 50%;
  background: #4772fa;
  color: #ffffff;
  font-size: 18px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

.user-main {
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.user-name {
  font-size: 16px;
  font-weight: 600;
  color: #202124;
}

.muted {
  font-size: 12px;
  color: #9aa0a6;
}

.section-title {
  font-size: 14px;
  font-weight: 600;
  color: #202124;
}

.section-head {
  display: flex;
  justify-content: space-between;
  align-items: center;
  margin-bottom: 8px;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 12px;
}

.add {
  font-size: 12.5px;
  color: #4772fa;
}

.link {
  font-size: 12.5px;
  color: #4772fa;
}

.item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  border-bottom: 1px solid #f4f6f8;
}

.item:last-child {
  border-bottom: none;
}

.item-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.item-name {
  font-size: 13.5px;
  color: #202124;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.item-name.done {
  color: #9aa0a6;
  text-decoration: line-through;
}

.item-sub {
  font-size: 11px;
  color: #9aa0a6;
}

.color-dot {
  flex: 0 0 auto;
  width: 16px;
  height: 16px;
  border-radius: 50%;
}

.check {
  flex: 0 0 auto;
  width: 18px;
  height: 18px;
  border: 1px solid #c4c8ce;
  border-radius: 5px;
  color: #ffffff;
  font-size: 12px;
  line-height: 16px;
  text-align: center;
}

.check.on {
  border-color: #4772fa;
  background: #4772fa;
}

.del {
  flex: 0 0 auto;
  font-size: 11.5px;
  color: #e05c5c;
}

.mini-switch {
  transform: scale(0.7);
}

.input {
  margin-top: 10px;
  height: 40px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13.5px;
}

.row-actions {
  margin-top: 10px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.ghost {
  padding: 7px 14px;
  border: 1px solid #4772fa;
  border-radius: 8px;
  color: #4772fa;
  font-size: 12.5px;
}

.msg {
  font-size: 11.5px;
}

.msg.ok {
  color: #22a06b;
}

.msg.bad {
  color: #e05c5c;
}

.new-form {
  margin-bottom: 8px;
  padding-bottom: 10px;
  border-bottom: 1px solid #f4f6f8;
}

.list-block {
  border-bottom: 1px solid #f4f6f8;
}

.list-block:last-of-type {
  border-bottom: none;
}

.swatch-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: 10px;
}

.swatch-row.indented {
  padding: 0 0 10px 26px;
  margin-top: 0;
}

.swatch {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  border: 2px solid transparent;
}

.swatch.active {
  border-color: #ffffff;
  box-shadow: 0 0 0 2px #4772fa;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  align-items: center;
  gap: 14px;
  margin-top: 10px;
}

.mini-btn {
  padding: 7px 16px;
  border-radius: 8px;
  background: #4772fa;
  color: #ffffff;
  font-size: 12.5px;
}

.mini-btn.disabled {
  opacity: 0.6;
}

.hint {
  display: block;
  margin-top: 8px;
  font-size: 11px;
  color: #9aa0a6;
}

.logout {
  margin-top: 4px;
  height: 46px;
  line-height: 46px;
  border-radius: 12px;
  background: #ffffff;
  color: #e05c5c;
  font-size: 14.5px;
}
</style>