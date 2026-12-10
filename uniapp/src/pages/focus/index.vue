<template>
  <view class="page">
    <view class="topbar">
      <view class="head-left">
        <text class="head-date">{{ todayLabel }}</text>
        <text class="head-total">今日已专注 {{ fmtDuration(timer.todaySec) }}</text>
      </view>
      <text class="head-btn" @tap="openManual">+ 补记</text>
    </view>

    <view class="mode-row">
      <view :class="['mode', timer.mode === 'countdown' ? 'active' : '']" @tap="timer.chooseMode('countdown')">
        <text>番茄计时</text>
      </view>
      <view :class="['mode', timer.mode === 'countup' ? 'active' : '']" @tap="timer.chooseMode('countup')">
        <text>正计时</text>
      </view>
    </view>

    <view v-if="timer.mode === 'countdown' && timer.phase === 'idle'" class="duration-row">
      <view
        v-for="minutes in DURATIONS"
        :key="minutes"
        :class="['duration-chip', customMinutes === minutes ? 'active' : '']"
        @tap="pickDuration(minutes)"
      >
        <text>{{ minutes }} 分钟</text>
      </view>
      <view class="custom-duration">
        <text class="custom-label">自定义</text>
        <input class="custom-input" type="number" :value="customMinutes" @input="onCustomInput" />
        <text class="custom-label">分钟</text>
      </view>
    </view>

    <view class="ring" :style="{ background: ringStyle }">
      <view class="ring-inner">
        <text class="ring-state">{{ statusText }}</text>
        <text class="clock">{{ clockText }}</text>
        <text class="ring-target">{{ targetLabel }}</text>
      </view>
    </view>

    <picker :range="assocOptions" :value="assocIndex" @change="onAssocChange">
      <view class="assoc">
        <text class="assoc-label">关联</text>
        <text class="assoc-value">{{ assocText }}</text>
        <text class="assoc-arrow">›</text>
      </view>
    </picker>

    <view v-if="!timer.taskId && !timer.habitId" class="note-box">
      <input
        v-model="timer.taskTitle"
        class="note-input"
        placeholder="不关联时，填写这次专注在做什么"
        maxlength="100"
        :disabled="timer.phase !== 'idle'"
      />
    </view>

    <view v-if="timer.phase === 'idle'" class="note-box">
      <input v-model="timer.note" class="note-input" placeholder="专注笔记（可选，结束后写入记录）" maxlength="2000" />
    </view>

    <view class="actions">
      <button v-if="timer.phase === 'idle'" class="main-btn" @tap="timer.start">开始专注</button>
      <template v-else>
        <button v-if="timer.phase === 'running'" class="main-btn ghost" @tap="timer.pause">暂停</button>
        <button v-else class="main-btn" @tap="timer.resume">继续专注</button>
        <button class="main-btn danger" :disabled="timer.saving" @tap="onEndClick">
          {{ timer.saving ? '保存中…' : '结束并记录' }}
        </button>
      </template>
    </view>

    <text v-if="timer.running" class="discard" @tap="timer.discard">放弃本次</text>

    <view class="preset-row">
      <text class="preset-label">常用专注</text>
      <view
        v-for="preset in presets"
        :key="preset.id"
        :class="['preset', isPresetActive(preset) ? 'active' : '']"
        @tap="applyPreset(preset)"
      >
        <text>{{ preset.name }}<template v-if="preset.mode === 'countdown'"> · {{ Math.round((preset.plannedSec ?? 0) / 60) }}′</template></text>
      </view>
      <view class="preset ghost" @tap="quickSavePreset"><text>+ 保存当前</text></view>
      <text class="preset-manage" @tap="openPresetManager">管理</text>
    </view>

    <view class="overview">
      <view class="overview-item">
        <text class="overview-value">{{ todaySummary.pomodoroCount }}</text>
        <text class="overview-label">今日番茄</text>
      </view>
      <view class="overview-item">
        <text class="overview-value">{{ fmtDuration(todaySummary.totalSec) }}</text>
        <text class="overview-label">今日专注时长</text>
      </view>
      <view class="overview-item">
        <text class="overview-value">{{ totalSummary.pomodoroCount }}</text>
        <text class="overview-label">总番茄</text>
      </view>
      <view class="overview-item">
        <text class="overview-value">{{ fmtDuration(totalSummary.totalSec) }}</text>
        <text class="overview-label">总专注时长</text>
      </view>
    </view>

    <view class="card records">
      <view class="records-head">
        <text class="records-title">专注记录 <text class="subtle">最近 20 条</text></text>
        <text class="records-more" @tap="goRecords">全部</text>
      </view>
      <view v-if="!recentGroups.length" class="empty">暂无记录，开始一次专注试试</view>
      <view v-for="group in recentGroups" :key="group.date" class="record-group">
        <text class="group-label">{{ group.label }}</text>
        <view v-for="item in group.items" :key="item.id" class="record-item" @tap="openRecord(item)">
          <view class="record-main">
            <view class="record-line">
              <text class="record-time">{{ fmtTime(item.startedAt) }} - {{ fmtTime(item.endedAt) }}</text>
              <text class="record-duration">{{ fmtDuration(item.durationSec) }}</text>
            </view>
            <text class="record-title">{{ item.taskTitle || '未关联' }}</text>
            <text v-if="item.note" class="record-note">{{ item.note }}</text>
          </view>
          <text class="record-edit">改</text>
        </view>
      </view>
    </view>

    <!-- 常用专注管理 -->
    <view v-if="managerOpen" class="mask" @tap="managerOpen = false">
      <view class="sheet" @tap.stop>
        <view class="sheet-head">
          <text class="sheet-title">常用专注</text>
          <text class="close" @tap="managerOpen = false">✕</text>
        </view>
        <text v-if="timer.phase !== 'idle'" class="manager-hint">计时进行中，结束或暂停后可切换常用配置。</text>
        <view class="manager-save">
          <input v-model="presetName" class="input" maxlength="50" placeholder="输入名称，例如：深度写作" />
          <view class="save-btn" @tap="saveNamedPreset"><text>{{ savingPreset ? '保存中…' : '保存' }}</text></view>
        </view>
        <text v-if="presetError" class="preset-error">{{ presetError }}</text>
        <view v-if="!presets.length" class="empty">暂无常用专注</view>
        <view v-for="preset in presets" :key="preset.id" class="saved-preset">
          <view class="saved-main" @tap="applyPreset(preset, true)">
            <text class="saved-name">{{ preset.name }}</text>
            <text class="saved-meta">{{ presetMeta(preset) }}</text>
          </view>
          <text class="saved-del" @tap="removePreset(preset)">删除</text>
        </view>
      </view>
    </view>

    <!-- 结算弹窗 -->
    <view v-if="showSettle && timer.lastSaved" class="mask">
      <view class="settle-card">
        <text class="settle-title">{{ timer.lastSaved.status === 'completed' ? '专注完成' : '专注中断' }}</text>
        <text class="settle-digits">{{ fmtDuration(timer.lastSaved.durationSec) }}</text>
        <text class="settle-task">{{ timer.lastSaved.taskTitle || '未关联' }}</text>
        <view class="settle-actions">
          <view class="settle-btn ghost" @tap="onAgain"><text>再来一次</text></view>
          <view class="settle-btn primary" @tap="onGoRecords"><text>查看记录</text></view>
        </view>
      </view>
    </view>

    <SessionEditor
      :open="editorOpen"
      :session="editingSession"
      @close="closeEditor"
      @saved="onRecordSaved"
    />
  </view>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import SessionEditor from '../../components/SessionEditor.vue'
import { createPreset, deletePreset, getSummary, listPresets, listSessions } from '../../api/session'
import type { FocusPreset, SessionVo, SummaryVo } from '../../api/types'
import { useTimerStore } from '../../stores/timer'
import { dateStr, dayLabel, fmtClock, fmtDuration, fmtTime } from '../../utils/time'

const DURATIONS = [15, 25, 45, 60]

const timer = useTimerStore()

const presets = ref<FocusPreset[]>([])
const presetName = ref('')
const savingPreset = ref(false)
const presetError = ref('')
const managerOpen = ref(false)

const todaySummary = ref<SummaryVo>({ totalSec: 0, pomodoroCount: 0, abortedCount: 0, activeDays: 0 })
const totalSummary = ref<SummaryVo>({ totalSec: 0, pomodoroCount: 0, abortedCount: 0, activeDays: 0 })
const recentSessions = ref<SessionVo[]>([])

const editorOpen = ref(false)
const editingSession = ref<SessionVo | null>(null)
const showSettle = ref(false)

const todayLabel = computed(() => dateStr())

const clockText = computed(() => fmtClock(timer.displayMs))

const statusText = computed(() => {
  if (timer.phase === 'paused') return '已暂停'
  if (timer.phase === 'running') return timer.mode === 'countdown' ? '专注中' : '正计时中'
  return '准备开始'
})

const targetLabel = computed(() => {
  if (timer.mode === 'countdown') return `目标 ${Math.round(timer.presetSec / 60)} 分钟`
  return timer.phase === 'running' ? '正在记录专注时长' : '自由计时，结束时记录'
})

const ringProgress = computed(() => {
  if (timer.mode === 'countup') return (timer.elapsedMs % 3600000) / 3600000
  return timer.progress
})

const ringStyle = computed(() => {
  const deg = Math.round(ringProgress.value * 360)
  return `conic-gradient(#4772FA ${deg}deg, #EBEDF0 0deg)`
})

const customMinutes = computed(() => Math.round(timer.presetSec / 60))

function onCustomInput(e: { detail: { value: string } }) {
  if (timer.phase !== 'idle') return
  const value = Math.max(1, Math.min(180, Math.round(Number(e.detail.value) || 25)))
  timer.setPreset(value * 60)
}

function pickDuration(minutes: number) {
  if (timer.phase !== 'idle') return
  timer.setPreset(minutes * 60)
}

/** 关联选项：不关联 + 未完成任务 + 未归档习惯 */
const assocOptions = computed(() => [
  '不关联',
  ...timer.tasks.map((t) => `任务 · ${t.title}`),
  ...timer.habits.map((h) => `习惯 · ${h.name}`),
])

const assocIndex = computed(() => {
  if (timer.taskId != null) {
    const index = timer.tasks.findIndex((t) => t.id === timer.taskId)
    return index >= 0 ? index + 1 : 0
  }
  if (timer.habitId != null) {
    const index = timer.habits.findIndex((h) => h.id === timer.habitId)
    return index >= 0 ? index + 1 + timer.tasks.length : 0
  }
  return 0
})

const assocText = computed(() => {
  if (timer.taskId != null || timer.habitId != null) return timer.taskTitle
  return '未关联任务或习惯'
})

function onAssocChange(e: { detail: { value: number | string } }) {
  if (timer.phase !== 'idle') return
  const index = Number(e.detail.value)
  if (index === 0) {
    timer.associateTask(null)
    return
  }
  if (index <= timer.tasks.length) {
    timer.associateTask(timer.tasks[index - 1])
    return
  }
  timer.associateHabit(timer.habits[index - 1 - timer.tasks.length])
}

async function loadPresets() {
  try {
    presets.value = (await listPresets()).sort((a, b) => a.sortOrder - b.sortOrder)
  } catch (e) {
    presets.value = []
  }
}

async function loadOverview() {
  const today = dateStr()
  try {
    const [todayRow, totalRow, recent] = await Promise.all([
      getSummary(today, today),
      getSummary(),
      listSessions({ limit: 20 }),
    ])
    todaySummary.value = todayRow
    totalSummary.value = totalRow
    recentSessions.value = recent
  } catch (e) {
    // 概览失败不阻塞计时
  }
}

const recentGroups = computed(() => {
  const groups: { date: string; label: string; items: SessionVo[] }[] = []
  const map = new Map<string, { date: string; label: string; items: SessionVo[] }>()
  for (const item of recentSessions.value) {
    const key = item.sessionDate || item.startedAt.slice(0, 10)
    let group = map.get(key)
    if (!group) {
      group = { date: key, label: dayLabel(key), items: [] }
      map.set(key, group)
      groups.push(group)
    }
    group.items.push(item)
  }
  return groups
})

function presetTitle(preset: FocusPreset): string {
  if (preset.taskId != null) return timer.tasks.find((t) => t.id === preset.taskId)?.title ?? ''
  if (preset.habitId != null) return timer.habits.find((h) => h.id === preset.habitId)?.name ?? ''
  return ''
}

function presetMeta(preset: FocusPreset): string {
  const mode = preset.mode === 'countup' ? '正计时' : `倒计时 ${Math.round((preset.plannedSec ?? 0) / 60)} 分钟`
  return `${mode} · ${presetTitle(preset) || '不关联'}`
}

function isPresetActive(preset: FocusPreset): boolean {
  if (timer.mode !== preset.mode) return false
  if (preset.mode === 'countdown') return timer.presetSec === (preset.plannedSec ?? 1500)
  return true
}

function applyPreset(preset: FocusPreset, closeManager = false) {
  if (timer.phase !== 'idle') {
    uni.showToast({ title: '计时进行中，无法切换', icon: 'none' })
    return
  }
  timer.applyPreset({
    mode: preset.mode,
    plannedSec: preset.plannedSec,
    taskId: preset.taskId,
    habitId: preset.habitId,
    taskTitle: presetTitle(preset),
    note: preset.noteTemplate || '',
  })
  presetError.value = ''
  if (closeManager) managerOpen.value = false
}

async function createPresetFromTimer(name: string) {
  savingPreset.value = true
  presetError.value = ''
  try {
    const saved = await createPreset({
      name: name.slice(0, 50),
      mode: timer.mode,
      plannedSec: timer.mode === 'countdown' ? timer.presetSec : null,
      taskId: timer.taskId,
      habitId: timer.habitId,
      noteTemplate: timer.note.trim().slice(0, 2000),
      sortOrder: Math.max(0, ...presets.value.map((p) => p.sortOrder)) + 1,
    })
    presets.value = [...presets.value, saved].sort((a, b) => a.sortOrder - b.sortOrder)
    presetName.value = ''
  } catch (e) {
    presetError.value = e instanceof Error ? e.message : '保存常用专注失败'
  } finally {
    savingPreset.value = false
  }
}

function quickSavePreset() {
  const name = timer.mode === 'countdown' ? `${Math.round(timer.presetSec / 60)} 分钟专注` : '正计时专注'
  if (presets.value.some((preset) => preset.name === name)) {
    uni.showToast({ title: '该常用专注已存在', icon: 'none' })
    return
  }
  void createPresetFromTimer(name)
}

function saveNamedPreset() {
  const name = presetName.value.trim()
  if (!name) {
    presetError.value = '请输入常用专注名称'
    return
  }
  void createPresetFromTimer(name)
}

function removePreset(preset: FocusPreset) {
  uni.showModal({
    title: '删除常用专注',
    content: `确定删除「${preset.name}」？`,
    success: async (res) => {
      if (!res.confirm) return
      try {
        await deletePreset(preset.id)
        presets.value = presets.value.filter((p) => p.id !== preset.id)
        uni.showToast({ title: '已删除', icon: 'none' })
      } catch (e) {
        uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
      }
    },
  })
}

function openPresetManager() {
  presetError.value = ''
  managerOpen.value = true
}

/** 结束按钮：倒计时未归零 → 确认后记中断 */
function onEndClick() {
  if (timer.saving) return
  if (timer.mode === 'countdown' && timer.remainingMs > 0) {
    uni.showModal({
      title: '结束这次专注？',
      content: '还未完成，结束会记为中断，时长仍会保存。',
      confirmText: '结束',
      cancelText: '继续专注',
      success: (res) => {
        if (res.confirm) timer.finish()
      },
    })
  } else {
    timer.finish()
  }
}

function openManual() {
  editingSession.value = null
  editorOpen.value = true
}

function openRecord(item: SessionVo) {
  editingSession.value = item
  editorOpen.value = true
}

function closeEditor() {
  editorOpen.value = false
  editingSession.value = null
}

function onRecordSaved() {
  closeEditor()
  void loadOverview()
  timer.loadToday()
}

function goRecords() {
  uni.switchTab({ url: '/pages/records/index' })
}

function onAgain() {
  showSettle.value = false
  timer.start()
}

function onGoRecords() {
  showSettle.value = false
  goRecords()
}

watch(
  () => timer.lastSaved,
  (value) => {
    if (value) {
      showSettle.value = true
      void loadOverview()
    }
  },
)

onShow(() => {
  timer.loadOptions()
  timer.loadToday()
  loadPresets()
  loadOverview()
})
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 16px 18px 28px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.topbar {
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.head-left {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.head-date {
  font-size: 12px;
  color: #9aa0a6;
}

.head-total {
  font-size: 12.5px;
  color: #5f6368;
}

.head-btn {
  padding: 6px 12px;
  border-radius: 16px;
  background: #eef2ff;
  color: #4772fa;
  font-size: 12px;
  font-weight: 600;
}

.mode-row {
  margin-top: 14px;
  display: flex;
  gap: 8px;
  background: #ffffff;
  padding: 4px;
  border-radius: 10px;
}

.mode {
  padding: 7px 20px;
  border-radius: 8px;
  font-size: 13px;
  color: #5f6368;
}

.mode.active {
  background: #eef2ff;
  color: #4772fa;
  font-weight: 600;
}

.duration-row {
  margin-top: 12px;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  justify-content: center;
  gap: 8px;
}

.duration-chip {
  padding: 6px 12px;
  border-radius: 16px;
  border: 1px solid #ebedf0;
  font-size: 12px;
  color: #5f6368;
  background: #ffffff;
}

.duration-chip.active {
  border-color: #4772fa;
  color: #4772fa;
  background: #eef2ff;
  font-weight: 600;
}

.custom-duration {
  display: flex;
  align-items: center;
  gap: 4px;
}

.custom-label {
  font-size: 11.5px;
  color: #9aa0a6;
}

.custom-input {
  width: 48px;
  height: 28px;
  padding: 0 6px;
  border: 1px solid #ebedf0;
  border-radius: 6px;
  font-size: 12px;
  text-align: center;
  background: #ffffff;
}

.ring {
  margin-top: 22px;
  width: 232px;
  height: 232px;
  border-radius: 50%;
  padding: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.ring-inner {
  width: 100%;
  height: 100%;
  border-radius: 50%;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 4px;
}

.ring-state {
  font-size: 12px;
  color: #9aa0a6;
}

.clock {
  font-size: 44px;
  font-weight: 600;
  letter-spacing: 1px;
  color: #202124;
}

.ring-target {
  font-size: 11px;
  color: #9aa0a6;
}

.assoc {
  margin-top: 20px;
  width: 100%;
  display: flex;
  align-items: center;
  gap: 10px;
  background: #ffffff;
  border-radius: 12px;
  padding: 13px 16px;
}

.assoc-label {
  font-size: 12.5px;
  color: #9aa0a6;
}

.assoc-value {
  flex: 1;
  font-size: 13.5px;
  color: #202124;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.assoc-arrow {
  color: #9aa0a6;
  font-size: 18px;
}

.note-box {
  margin-top: 10px;
  width: 100%;
  background: #ffffff;
  border-radius: 12px;
  padding: 4px 16px;
}

.note-input {
  height: 42px;
  font-size: 13.5px;
}

.actions {
  margin-top: 18px;
  width: 100%;
  display: flex;
  gap: 12px;
}

.main-btn {
  flex: 1;
  height: 46px;
  line-height: 46px;
  border-radius: 12px;
  background: #4772fa;
  color: #ffffff;
  font-size: 15px;
  font-weight: 600;
}

.main-btn.ghost {
  background: #eef2ff;
  color: #4772fa;
}

.main-btn.danger {
  background: #e05c5c;
}

.discard {
  margin-top: 14px;
  font-size: 12px;
  color: #9aa0a6;
}

.preset-row {
  margin-top: 18px;
  width: 100%;
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
}

.preset-label {
  font-size: 11.5px;
  color: #9aa0a6;
}

.preset {
  padding: 5px 10px;
  border-radius: 14px;
  background: #f7f8fa;
  color: #5f6368;
  font-size: 11.5px;
  max-width: 180px;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.preset.active {
  background: #eef2ff;
  color: #4772fa;
  font-weight: 600;
}

.preset.ghost {
  border: 1px dashed #d8dce3;
  background: #ffffff;
}

.preset-manage {
  font-size: 11.5px;
  color: #4772fa;
  padding: 4px;
}

.overview {
  margin-top: 16px;
  width: 100%;
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.overview-item {
  flex: 1 1 40%;
  background: #ffffff;
  border-radius: 12px;
  padding: 13px 14px;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.overview-value {
  font-size: 19px;
  font-weight: 600;
  color: #202124;
}

.overview-label {
  font-size: 11px;
  color: #9aa0a6;
}

.card {
  width: 100%;
  background: #ffffff;
  border-radius: 14px;
  padding: 16px;
}

.records {
  margin-top: 14px;
}

.records-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 6px;
}

.records-title {
  font-size: 14px;
  font-weight: 600;
  color: #202124;
}

.subtle {
  font-size: 11px;
  font-weight: 400;
  color: #9aa0a6;
}

.records-more {
  font-size: 12px;
  color: #4772fa;
}

.empty {
  padding: 26px 0;
  text-align: center;
  font-size: 12.5px;
  color: #9aa0a6;
}

.record-group {
  margin-top: 10px;
}

.group-label {
  display: block;
  margin-bottom: 2px;
  font-size: 11px;
  color: #9aa0a6;
}

.record-item {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 9px 0;
  border-bottom: 1px solid #f4f6f8;
}

.record-item:last-child {
  border-bottom: none;
}

.record-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.record-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
}

.record-time {
  font-size: 11.5px;
  color: #9aa0a6;
}

.record-duration {
  font-size: 11.5px;
  font-weight: 600;
  color: #5f6368;
}

.record-title {
  font-size: 13px;
  color: #202124;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-note {
  font-size: 11px;
  color: #9aa0a6;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-edit {
  font-size: 11.5px;
  color: #4772fa;
}

.mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  background: rgba(0, 0, 0, 0.35);
  display: flex;
  align-items: flex-end;
  justify-content: center;
  z-index: 99;
}

.sheet {
  width: 100%;
  max-height: 82vh;
  background: #ffffff;
  border-radius: 16px 16px 0 0;
  padding: 18px 18px 26px;
  overflow-y: auto;
}

.sheet-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.sheet-title {
  font-size: 16px;
  font-weight: 600;
  color: #202124;
}

.close {
  font-size: 16px;
  color: #9aa0a6;
  padding: 4px 6px;
}

.manager-hint {
  display: block;
  margin-bottom: 12px;
  font-size: 12px;
  color: #9aa0a6;
}

.manager-save {
  display: flex;
  gap: 8px;
  margin-bottom: 8px;
}

.input {
  flex: 1;
  height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13.5px;
}

.save-btn {
  padding: 0 16px;
  height: 42px;
  border-radius: 10px;
  background: #4772fa;
  color: #ffffff;
  font-size: 13.5px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.preset-error {
  display: block;
  margin-bottom: 8px;
  font-size: 12px;
  color: #e05c5c;
}

.saved-preset {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 10px 0;
  border-bottom: 1px solid #f4f6f8;
}

.saved-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.saved-name {
  font-size: 13.5px;
  color: #202124;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.saved-meta {
  font-size: 11px;
  color: #9aa0a6;
}

.saved-del {
  font-size: 11.5px;
  color: #e05c5c;
}

.settle-card {
  width: 260px;
  margin: auto;
  background: #ffffff;
  border-radius: 16px;
  padding: 22px 20px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 8px;
}

.settle-title {
  font-size: 16px;
  font-weight: 600;
  color: #202124;
}

.settle-digits {
  font-size: 30px;
  font-weight: 600;
  color: #4772fa;
}

.settle-task {
  font-size: 12.5px;
  color: #9aa0a6;
}

.settle-actions {
  margin-top: 10px;
  width: 100%;
  display: flex;
  gap: 10px;
}

.settle-btn {
  flex: 1;
  height: 42px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 13.5px;
}

.settle-btn.ghost {
  background: #f7f8fa;
  color: #5f6368;
}

.settle-btn.primary {
  background: #4772fa;
  color: #ffffff;
  font-weight: 600;
}
</style>