<template>
  <view class="page">
    <view class="head">
      <text class="head-date">{{ todayLabel }}</text>
      <text class="head-total">今日已专注 {{ fmtDuration(timer.todaySec) }}</text>
    </view>

    <view class="mode-row">
      <view :class="['mode', timer.mode === 'countdown' ? 'active' : '']" @tap="timer.chooseMode('countdown')">
        <text>倒计时</text>
      </view>
      <view :class="['mode', timer.mode === 'countup' ? 'active' : '']" @tap="timer.chooseMode('countup')">
        <text>正计时</text>
      </view>
    </view>

    <view v-if="timer.mode === 'countdown' && timer.phase === 'idle'" class="preset-row">
      <view
        v-for="item in presets"
        :key="item.sec"
        :class="['preset', timer.presetSec === item.sec ? 'active' : '']"
        @tap="timer.setPreset(item.sec)"
      >
        <text>{{ item.label }}</text>
      </view>
    </view>

    <view class="ring" :style="{ background: ringStyle }">
      <view class="ring-inner">
        <text class="clock">{{ clockText }}</text>
        <text class="ring-sub">{{ statusText }}</text>
      </view>
    </view>

    <picker :range="assocOptions" @change="onAssocChange">
      <view class="assoc">
        <text class="assoc-label">关联</text>
        <text class="assoc-value">{{ assocText }}</text>
        <text class="assoc-arrow">›</text>
      </view>
    </picker>

    <view v-if="timer.phase === 'idle'" class="note-box">
      <input v-model="timer.note" class="note-input" placeholder="备注（可选）" maxlength="2000" />
    </view>

    <view class="actions">
      <button v-if="timer.phase === 'idle'" class="main-btn" @tap="timer.start">开始专注</button>
      <template v-else>
        <button v-if="timer.phase === 'running'" class="main-btn ghost" @tap="timer.pause">暂停</button>
        <button v-else class="main-btn" @tap="timer.resume">继续</button>
        <button class="main-btn danger" :disabled="timer.saving" @tap="timer.finish">
          {{ timer.saving ? '保存中…' : '结束' }}
        </button>
      </template>
    </view>

    <text v-if="timer.running" class="discard" @tap="timer.discard">放弃本次</text>
  </view>
</template>

<script setup lang="ts">
import { computed } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { useTimerStore } from '../../stores/timer'
import { dateStr, fmtClock, fmtDuration } from '../../utils/time'

const timer = useTimerStore()

const presets = [
  { label: '25 分钟', sec: 1500 },
  { label: '45 分钟', sec: 2700 },
  { label: '60 分钟', sec: 3600 },
  { label: '90 分钟', sec: 5400 },
]

const todayLabel = computed(() => dateStr())

const clockText = computed(() => fmtClock(timer.displayMs))

const statusText = computed(() => {
  if (timer.phase === 'paused') return '已暂停'
  if (timer.phase === 'running') return timer.mode === 'countdown' ? '专注中' : '计时中'
  return timer.mode === 'countdown' ? '准备开始' : '点击开始计时'
})

const ringStyle = computed(() => {
  const deg = Math.round(timer.progress * 360)
  return `conic-gradient(#4772FA ${deg}deg, #EBEDF0 0deg)`
})

/** 关联选项：不关联 + 未完成任务 + 未归档习惯 */
const assocOptions = computed(() => [
  '不关联',
  ...timer.tasks.map((t) => `任务 · ${t.title}`),
  ...timer.habits.map((h) => `习惯 · ${h.name}`),
])

const assocText = computed(() => {
  if (timer.taskId) return timer.taskTitle
  if (timer.habitId) return timer.taskTitle
  return '未关联任务或习惯'
})

function onAssocChange(e: { detail: { value: number | string } }) {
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

onShow(() => {
  timer.loadOptions()
  timer.loadToday()
})
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 18px 22px 28px;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.head {
  width: 100%;
  display: flex;
  justify-content: space-between;
  align-items: baseline;
}

.head-date {
  font-size: 12px;
  color: #9aa0a6;
}

.head-total {
  font-size: 12.5px;
  color: #5f6368;
}

.mode-row {
  margin-top: 18px;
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

.preset-row {
  margin-top: 14px;
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  justify-content: center;
}

.preset {
  padding: 6px 12px;
  border-radius: 16px;
  border: 1px solid #ebedf0;
  font-size: 12px;
  color: #5f6368;
  background: #ffffff;
}

.preset.active {
  border-color: #4772fa;
  color: #4772fa;
  background: #eef2ff;
}

.ring {
  margin-top: 28px;
  width: 236px;
  height: 236px;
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
}

.clock {
  font-size: 44px;
  font-weight: 600;
  letter-spacing: 1px;
  color: #202124;
}

.ring-sub {
  margin-top: 6px;
  font-size: 12px;
  color: #9aa0a6;
}

.assoc {
  margin-top: 26px;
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
  margin-top: 22px;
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
  margin-top: 16px;
  font-size: 12px;
  color: #9aa0a6;
}
</style>