<template>
  <view class="page">
    <view class="range-row">
      <view
        v-for="item in ranges"
        :key="item.key"
        :class="['range', range === item.key ? 'active' : '']"
        @tap="switchRange(item.key)"
      >
        <text>{{ item.label }}</text>
      </view>
    </view>

    <view class="summary">
      <view class="sum-card">
        <text class="sum-value">{{ fmtDuration(summary.totalSec) }}</text>
        <text class="sum-label">总专注时长</text>
      </view>
      <view class="sum-card">
        <text class="sum-value">{{ summary.pomodoroCount }}</text>
        <text class="sum-label">完成番茄</text>
      </view>
      <view class="sum-card">
        <text class="sum-value">{{ summary.abortedCount }}</text>
        <text class="sum-label">中断次数</text>
      </view>
      <view class="sum-card">
        <text class="sum-value">{{ summary.activeDays }}</text>
        <text class="sum-label">活跃天数</text>
      </view>
    </view>

    <view class="card chart">
      <view class="chart-head">
        <text class="chart-title">每日专注</text>
        <text class="chart-sub">{{ dailyLabel }}</text>
      </view>
      <view v-if="!daily.length" class="empty">暂无数据</view>
      <view v-else class="bars">
        <view v-for="day in daily" :key="day.date" class="bar-col">
          <view class="bar-area">
            <view class="bar" :style="{ height: barHeight(day.totalSec) }"></view>
          </view>
          <text class="bar-label">{{ day.date.slice(5) }}</text>
        </view>
      </view>
    </view>

    <view class="card task-card">
      <text class="chart-title">任务排行</text>
      <view v-if="!taskStats.length" class="empty">暂无数据</view>
      <view v-for="item in taskStats" :key="item.taskTitle" class="task-row">
        <view class="task-head">
          <text class="task-name">{{ item.taskTitle || '未命名' }}</text>
          <text class="task-dur">{{ fmtDuration(item.totalSec) }}</text>
        </view>
        <view class="task-track">
          <view class="task-fill" :style="{ width: taskWidth(item.totalSec) }"></view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { getByTask, getDaily, getSummary } from '../../api/session'
import type { DailyVo, SummaryVo, TaskStatVo } from '../../api/types'
import { addDays, dateStr, fmtDuration, monthRange, weekRange } from '../../utils/time'

const ranges = [
  { key: 'week', label: '本周' },
  { key: 'month', label: '本月' },
  { key: 'all', label: '近两周' },
] as const

type RangeKey = (typeof ranges)[number]['key']

const range = ref<RangeKey>('week')
const summary = ref<SummaryVo>({ totalSec: 0, pomodoroCount: 0, abortedCount: 0, activeDays: 0 })
const daily = ref<DailyVo[]>([])
const taskStats = ref<TaskStatVo[]>([])

const dailyLabel = computed(() => {
  if (range.value === 'week') return '本周'
  if (range.value === 'month') return '本月'
  return '近两周'
})

function barHeight(sec: number): string {
  const max = Math.max(...daily.value.map((d) => d.totalSec), 1)
  const ratio = sec <= 0 ? 0 : Math.max(0.04, sec / max)
  return `${Math.round(ratio * 100)}%`
}

function taskWidth(sec: number): string {
  const max = Math.max(...taskStats.value.map((t) => t.totalSec), 1)
  return `${Math.round((sec / max) * 100)}%`
}

async function load() {
  try {
    let from: string | undefined
    let to: string | undefined
    if (range.value === 'week') {
      const r = weekRange()
      from = r.from
      to = r.to
    } else if (range.value === 'month') {
      const r = monthRange()
      from = r.from
      to = r.to
    } else {
      from = dateStr(addDays(new Date(), -13))
      to = dateStr()
    }
    summary.value = await getSummary(from, to)
    daily.value = await getDaily(from as string, to as string)
    taskStats.value = await getByTask(from as string, to as string, 10)
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  }
}

function switchRange(key: RangeKey) {
  if (range.value === key) return
  range.value = key
  load()
}

onShow(() => {
  load()
})
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 14px 16px 28px;
}

.range-row {
  display: flex;
  gap: 8px;
  margin-bottom: 14px;
}

.range {
  padding: 6px 14px;
  border-radius: 16px;
  background: #ffffff;
  border: 1px solid #ebedf0;
  font-size: 12.5px;
  color: #5f6368;
}

.range.active {
  border-color: #4772fa;
  background: #eef2ff;
  color: #4772fa;
  font-weight: 600;
}

.summary {
  display: flex;
  gap: 10px;
  margin-bottom: 14px;
}

.sum-card {
  flex: 1;
  background: #ffffff;
  border-radius: 12px;
  padding: 12px 8px;
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 5px;
}

.sum-value {
  font-size: 15px;
  font-weight: 600;
  color: #202124;
}

.sum-label {
  font-size: 10.5px;
  color: #9aa0a6;
}

.card {
  background: #ffffff;
  border-radius: 14px;
  padding: 16px;
  margin-bottom: 14px;
}

.chart-head {
  display: flex;
  justify-content: space-between;
  align-items: baseline;
  margin-bottom: 10px;
}

.chart-title {
  font-size: 14px;
  font-weight: 600;
  color: #202124;
}

.chart-sub {
  font-size: 11.5px;
  color: #9aa0a6;
}

.empty {
  padding: 26px 0;
  text-align: center;
  font-size: 12.5px;
  color: #9aa0a6;
}

.bars {
  display: flex;
  align-items: flex-end;
  gap: 6px;
  height: 150px;
  padding-top: 6px;
}

.bar-col {
  flex: 1;
  display: flex;
  flex-direction: column;
  align-items: center;
  height: 100%;
}

.bar-area {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.bar {
  width: 70%;
  max-width: 18px;
  background: #4772fa;
  border-radius: 4px 4px 0 0;
  min-height: 2px;
}

.bar-label {
  margin-top: 6px;
  font-size: 9.5px;
  color: #9aa0a6;
}

.task-card {
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.task-row {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.task-head {
  display: flex;
  justify-content: space-between;
}

.task-name {
  font-size: 13px;
  color: #202124;
  max-width: 70%;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.task-dur {
  font-size: 12px;
  color: #5f6368;
}

.task-track {
  height: 6px;
  border-radius: 3px;
  background: #f0f2f5;
  overflow: hidden;
}

.task-fill {
  height: 100%;
  background: #4772fa;
  border-radius: 3px;
}
</style>