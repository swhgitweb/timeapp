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
        <text class="section-title">任务</text>
        <text class="add" @tap="addTask">+ 新增</text>
      </view>
      <text v-if="!tasks.length" class="muted">暂无任务</text>
      <view v-for="task in tasks" :key="task.id" class="item">
        <text :class="['item-name', task.completed ? 'done' : '']">{{ task.title }}</text>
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
        <text class="item-name">{{ habit.name }}</text>
        <text class="del" @tap="removeHabit(habit)">删除</text>
      </view>
    </view>

    <view class="card">
      <view class="section-head">
        <text class="section-title">清单</text>
        <text class="add" @tap="addList">+ 新增</text>
      </view>
      <text v-if="!lists.length" class="muted">暂无清单</text>
      <view v-for="list in lists" :key="list.id" class="item">
        <text class="item-name">{{ list.name }}</text>
        <text class="del" @tap="removeList(list)">删除</text>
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
} from '../../api/basic'
import { health } from '../../api/auth'
import { getServerBase, setServerBase } from '../../api/http'
import type { FocusHabit, FocusTask, TaskList } from '../../api/types'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()

const serverUrl = ref(getServerBase())
const testing = ref(false)
const testOk = ref(false)
const testMessage = ref('')

const tasks = ref<FocusTask[]>([])
const habits = ref<FocusHabit[]>([])
const lists = ref<TaskList[]>([])

const initial = computed(() => {
  const name = auth.user?.displayName || auth.user?.username || '番'
  return name.slice(0, 1).toUpperCase()
})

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

async function addTask() {
  const title = await promptInput('新增任务', '任务名称')
  if (!title) return
  try {
    await createTask(title)
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '新增失败', icon: 'none' })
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
    await createHabit(name)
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

async function addList() {
  const name = await promptInput('新增清单', '清单名称')
  if (!name) return
  try {
    await createList(name)
    await loadAll()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '新增失败', icon: 'none' })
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

.add {
  font-size: 12.5px;
  color: #4772fa;
}

.item {
  display: flex;
  justify-content: space-between;
  align-items: center;
  padding: 10px 0;
  border-bottom: 1px solid #f4f6f8;
}

.item:last-child {
  border-bottom: none;
}

.item-name {
  font-size: 13.5px;
  color: #202124;
}

.item-name.done {
  color: #9aa0a6;
  text-decoration: line-through;
}

.del {
  font-size: 11.5px;
  color: #e05c5c;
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