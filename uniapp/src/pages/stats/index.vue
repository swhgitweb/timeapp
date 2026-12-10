<template>
  <view class="page">
    <view v-if="loading" class="empty">加载中…</view>

    <template v-else>
      <!-- 概览 -->
      <view class="card overview-card">
        <text class="card-title">概览</text>
        <view class="overview-grid">
          <view class="overview-item">
            <text class="overview-value">{{ overview.todayPomodoro }}</text>
            <text class="overview-label">今日番茄</text>
            <text :class="['overview-hint', hints.count.direction]">{{ hints.count.text }}</text>
          </view>
          <view class="overview-item">
            <text class="overview-value">{{ overview.totalPomodoro }}</text>
            <text class="overview-label">总番茄</text>
            <text class="overview-hint">累计完成的专注次数</text>
          </view>
          <view class="overview-item">
            <text class="overview-value">{{ fmtMin(overview.todayMinutes) }}</text>
            <text class="overview-label">今日专注时长</text>
            <text :class="['overview-hint', hints.minutes.direction]">{{ hints.minutes.text }}</text>
          </view>
          <view class="overview-item">
            <text class="overview-value">{{ fmtMin(overview.totalMinutes) }}</text>
            <text class="overview-label">总专注时长</text>
            <text class="overview-hint">所有专注记录合计</text>
          </view>
        </view>
      </view>

      <!-- 专注详情 -->
      <view class="card">
        <view class="card-head">
          <text class="card-title">专注详情</text>
          <picker :range="groupLabels" :value="groupMode === 'list' ? 0 : 1" @change="onGroupModeChange">
            <view class="mini-select">{{ groupMode === 'list' ? '按清单' : '按任务' }}</view>
          </picker>
        </view>
        <view class="period-row">
          <view
            v-for="item in periods"
            :key="item.key"
            :class="['period-chip', detailPeriod === item.key ? 'active' : '']"
            @tap="setDetailPeriod(item.key)"
          >
            <text>{{ item.label }}</text>
          </view>
          <view class="period-nav">
            <text class="nav-btn" @tap="shiftDetail(-1)">‹</text>
            <text class="nav-label">{{ detailLabel }}</text>
            <text :class="['nav-btn', detailCurrent ? 'disabled' : '']" @tap="shiftDetail(1)">›</text>
          </view>
        </view>

        <view class="detail-content">
          <view class="donut" :style="donutStyle">
            <view class="donut-hole">
              <text class="donut-value">{{ fmtMin(detailTotal) }}</text>
              <text class="donut-label">专注时长</text>
            </view>
          </view>
          <view v-if="detailItems.length" class="distribution">
            <view v-for="item in detailItems" :key="item.key" class="dist-row">
              <view class="dist-head">
                <view class="dist-name">
                  <view class="dot" :style="{ background: item.color }"></view>
                  <text class="dist-text">{{ item.name }}</text>
                </view>
                <text class="dist-value">{{ fmtMin(item.minutes) }} · {{ item.percent }}%</text>
              </view>
              <view class="dist-track">
                <view class="dist-fill" :style="{ width: item.percent + '%', background: item.color }"></view>
              </view>
            </view>
          </view>
          <text v-else class="empty">{{ detailLoading ? '加载中…' : '当前周期没有专注记录' }}</text>
        </view>
      </view>

      <!-- 最近记录 -->
      <view class="card">
        <view class="card-head">
          <text class="card-title">专注记录</text>
          <text class="subtle">最近 {{ recentRecords.length }} 条</text>
        </view>
        <view v-if="!recordGroups.length" class="empty">暂无专注记录</view>
        <view v-for="group in recordGroups" :key="group.key" class="record-group">
          <text class="group-label">{{ group.label }}</text>
          <view v-for="item in group.items" :key="item.record.id" class="record-item">
            <view class="record-rail">
              <view class="record-dot" :style="{ background: item.color }"></view>
            </view>
            <view class="record-main">
              <view class="record-line">
                <text class="record-time">{{ item.range }}</text>
                <text class="record-duration">{{ fmtMin(item.record.durationSec / 60) }}</text>
              </view>
              <text class="record-title">{{ item.record.taskTitle || '未关联任务' }}</text>
              <text v-if="item.record.note" class="record-note">{{ item.record.note }}</text>
            </view>
          </view>
        </view>
      </view>

      <!-- 专注趋势 -->
      <view class="card">
        <view class="card-head">
          <text class="card-title">专注趋势</text>
          <view class="period-nav">
            <text class="nav-btn" @tap="shiftTrend(-1)">‹</text>
            <text class="nav-label">{{ trendLabel }}</text>
            <text :class="['nav-btn', trendCurrent ? 'disabled' : '']" @tap="shiftTrend(1)">›</text>
          </view>
        </view>
        <view class="period-row">
          <view
            v-for="item in trendPeriods"
            :key="item.key"
            :class="['period-chip', trendPeriod === item.key ? 'active' : '']"
            @tap="setTrendPeriod(item.key)"
          >
            <text>{{ item.label }}</text>
          </view>
          <text class="trend-average">每日平均：<text class="trend-average-value">{{ fmtMin(trend.average) }}</text></text>
        </view>
        <view v-if="!trend.bars.length" class="empty">暂无数据</view>
        <view v-else class="trend-bars">
          <view v-for="bar in trend.bars" :key="bar.key" class="trend-col">
            <view class="trend-area">
              <view class="trend-bar" :style="{ height: bar.height }"></view>
            </view>
            <text class="trend-label">{{ bar.label }}</text>
          </view>
        </view>
      </view>

      <!-- 专注时间线 -->
      <view class="card">
        <view class="card-head">
          <text class="card-title">专注时间线</text>
          <view class="period-nav">
            <text class="nav-btn" @tap="shiftTimeline(-1)">‹</text>
            <text class="nav-label">{{ timelineLabel }}</text>
            <text :class="['nav-btn', timelineCurrent ? 'disabled' : '']" @tap="shiftTimeline(1)">›</text>
          </view>
        </view>
        <view class="timeline">
          <view class="tl-hours">
            <text v-for="hour in [0, 6, 12, 18, 24]" :key="hour" class="tl-hour" :style="{ top: (hour / 24) * 100 + '%' }">
              {{ pad2(hour) }}:00
            </text>
          </view>
          <view class="tl-grid">
            <view v-for="day in timelineDays" :key="day.key" class="tl-col">
              <view
                v-for="event in day.events"
                :key="event.id"
                class="tl-event"
                :style="{ top: event.top + '%', height: event.height + '%', background: event.color }"
              ></view>
            </view>
          </view>
        </view>
        <view class="tl-labels">
          <text v-for="day in timelineDays" :key="day.key" class="tl-label">{{ day.label }} {{ day.date }}</text>
        </view>
      </view>

      <!-- 最佳专注时间 -->
      <view class="card">
        <view class="card-head">
          <text class="card-title">最佳专注时间</text>
          <view class="period-nav">
            <text class="nav-btn" @tap="shiftBest(-1)">‹</text>
            <text class="nav-label">{{ bestLabel }}</text>
            <text :class="['nav-btn', bestCurrent ? 'disabled' : '']" @tap="shiftBest(1)">›</text>
          </view>
        </view>
        <view class="best-bars">
          <view v-for="bar in bestBars" :key="bar.hour" class="best-col">
            <view class="best-area">
              <view v-if="bar.minutes" class="best-bar" :style="{ height: bar.height }"></view>
            </view>
            <text class="best-label">{{ bar.label }}</text>
          </view>
        </view>
      </view>

      <!-- 年度热力图 -->
      <view class="card">
        <view class="card-head">
          <text class="card-title">年度热力图</text>
          <view class="period-nav">
            <text class="nav-btn" @tap="shiftHeat(-1)">‹</text>
            <text class="nav-label">{{ heatYear }}</text>
            <text :class="['nav-btn', heatYear >= currentYear ? 'disabled' : '']" @tap="shiftHeat(1)">›</text>
          </view>
        </view>
        <scroll-view scroll-x class="heat-scroll">
          <view class="heat-grid">
            <view
              v-for="cell in heatCells"
              :key="cell.key"
              :class="['heat-cell', 'level-' + cell.level, { empty: cell.empty, today: cell.today }]"
            ></view>
          </view>
        </scroll-view>
        <view class="heat-legend">
          <view class="legend-item"><view class="heat-cell level-0"></view><text>0m</text></view>
          <view class="legend-item"><view class="heat-cell level-1"></view><text>0-1h</text></view>
          <view class="legend-item"><view class="heat-cell level-2"></view><text>1-3h</text></view>
          <view class="legend-item"><view class="heat-cell level-3"></view><text>3-5h</text></view>
          <view class="legend-item"><view class="heat-cell level-4"></view><text>&gt;5h</text></view>
        </view>
      </view>
    </template>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { listLists, listTasks } from '../../api/basic'
import { getDaily, getSummary, listSessions } from '../../api/session'
import type { DailyVo, FocusTask, SessionVo, SummaryVo, TaskList } from '../../api/types'
import {
  addDays,
  dateStr,
  dayLabel,
  fmtMin,
  fmtTime,
  isCurrentPeriod,
  lastDayOfPeriod,
  pad2,
  parseDate,
  periodLabel,
  periodStart,
  type Period,
} from '../../utils/time'

const FALLBACK_COLOR = '#a5adba'
const WEEK_LABELS = ['日', '一', '二', '三', '四', '五', '六']

const loading = ref(true)
const lists = ref<TaskList[]>([])
const tasks = ref<FocusTask[]>([])

const currentYear = new Date().getFullYear()

const listMap = computed(() => new Map(lists.value.map((list) => [list.id, list])))
const taskMap = computed(() => new Map(tasks.value.map((task) => [task.id, task])))

function listOf(record: SessionVo): TaskList | undefined {
  const task = record.taskId != null ? taskMap.value.get(record.taskId) : undefined
  return task?.listId != null ? listMap.value.get(task.listId) : undefined
}

function sessionColor(record: SessionVo): string {
  return listOf(record)?.color || FALLBACK_COLOR
}

// ---------- 概览 ----------

const overview = ref({
  todayPomodoro: 0,
  totalPomodoro: 0,
  todayMinutes: 0,
  totalMinutes: 0,
  countDelta: 0,
  minuteDelta: 0,
})

function comparison(delta: number, unit = ''): { text: string; direction: 'up' | 'down' | 'flat' } {
  if (!delta) return { text: '与前一天持平', direction: 'flat' }
  const amount = unit === '个' ? Math.abs(delta) : fmtMin(Math.abs(delta))
  return {
    text: `比前一天${delta > 0 ? '多' : '少'}${amount}${unit}`,
    direction: delta > 0 ? 'up' : 'down',
  }
}

const hints = computed(() => ({
  count: comparison(overview.value.countDelta, '个'),
  minutes: comparison(overview.value.minuteDelta),
}))

async function loadOverview() {
  const todayKey = dateStr()
  const yesterdayKey = dateStr(addDays(new Date(), -1))
  const [all, todaySummary, yesterdaySummary]: SummaryVo[] = await Promise.all([
    getSummary(),
    getSummary(todayKey, todayKey),
    getSummary(yesterdayKey, yesterdayKey),
  ])
  overview.value = {
    todayPomodoro: todaySummary.pomodoroCount,
    totalPomodoro: all.pomodoroCount,
    todayMinutes: Math.round(todaySummary.totalSec / 60),
    totalMinutes: Math.round(all.totalSec / 60),
    countDelta: todaySummary.pomodoroCount - yesterdaySummary.pomodoroCount,
    minuteDelta: Math.round((todaySummary.totalSec - yesterdaySummary.totalSec) / 60),
  }
}

async function loadMeta() {
  const [listRows, taskRows] = await Promise.all([listLists(), listTasks()])
  lists.value = listRows
  tasks.value = taskRows
}

// ---------- 专注详情 ----------

const groupLabels = ['按清单', '按任务']
const periods: { key: Period; label: string }[] = [
  { key: 'day', label: '日' },
  { key: 'week', label: '周' },
  { key: 'month', label: '月' },
]

const groupMode = ref<'list' | 'task'>('list')
const detailPeriod = ref<Period>('week')
const detailAnchor = ref(new Date())
const detailRecords = ref<SessionVo[]>([])
const detailLoading = ref(false)

const detailCurrent = computed(() => isCurrentPeriod(detailAnchor.value, detailPeriod.value))
const detailLabel = computed(() => periodLabel(detailAnchor.value, detailPeriod.value))

async function loadDetail() {
  const from = dateStr(periodStart(detailAnchor.value, detailPeriod.value))
  const to = dateStr(lastDayOfPeriod(detailAnchor.value, detailPeriod.value))
  detailLoading.value = true
  try {
    detailRecords.value = await listSessions({ from, to, limit: 500 })
  } catch (e) {
    detailRecords.value = []
  } finally {
    detailLoading.value = false
  }
}

interface DistItem {
  key: string
  name: string
  color: string
  sec: number
  minutes: number
  count: number
  percent: number
}

const detailItems = computed<DistItem[]>(() => {
  const groups = new Map<string, { key: string; name: string; color: string; sec: number; count: number }>()
  for (const record of detailRecords.value) {
    const list = listOf(record)
    const byList = groupMode.value === 'list'
    const key = byList ? (list ? `list-${list.id}` : 'unlinked') : `task-${record.taskTitle || '未关联任务'}`
    const name = byList ? (list?.name || '未关联任务') : (record.taskTitle || '未关联任务')
    const color = byList ? (list?.color || FALLBACK_COLOR) : sessionColor(record)
    const item = groups.get(key) ?? { key, name, color, sec: 0, count: 0 }
    item.sec += Math.max(0, record.durationSec)
    item.count += 1
    groups.set(key, item)
  }
  const totalSec = [...groups.values()].reduce((sum, item) => sum + item.sec, 0)
  return [...groups.values()]
    .sort((a, b) => b.sec - a.sec)
    .map((item) => ({
      ...item,
      minutes: Math.round(item.sec / 60),
      percent: totalSec ? Math.round((item.sec / totalSec) * 100) : 0,
    }))
})

const detailTotal = computed(() => detailItems.value.reduce((sum, item) => sum + item.minutes, 0))

const donutStyle = computed(() => {
  const total = detailItems.value.reduce((sum, item) => sum + item.sec, 0)
  if (!total) return { background: '#edf0f5' }
  let cursor = 0
  const stops = detailItems.value.map((item) => {
    const start = cursor
    cursor += (item.sec / total) * 100
    return `${item.color} ${start}% ${cursor}%`
  })
  return { background: `conic-gradient(${stops.join(',')})` }
})

function onGroupModeChange(e: { detail: { value: number | string } }) {
  groupMode.value = Number(e.detail.value) === 1 ? 'task' : 'list'
}

function setDetailPeriod(period: Period) {
  if (detailPeriod.value === period) return
  detailPeriod.value = period
  loadDetail()
}

function shiftDetail(step: number) {
  if (step > 0 && detailCurrent.value) return
  if (detailPeriod.value === 'month') {
    const d = detailAnchor.value
    detailAnchor.value = new Date(d.getFullYear(), d.getMonth() + step, 1)
  } else {
    detailAnchor.value = addDays(detailAnchor.value, step * (detailPeriod.value === 'week' ? 7 : 1))
  }
  loadDetail()
}

// ---------- 最近记录 ----------

const recentRecords = ref<SessionVo[]>([])

async function loadRecent() {
  try {
    recentRecords.value = await listSessions({ limit: 16 })
  } catch (e) {
    recentRecords.value = []
  }
}

const recordGroups = computed(() => {
  const groups: { key: string; label: string; items: { record: SessionVo; range: string; color: string }[] }[] = []
  for (const record of recentRecords.value) {
    const key = record.sessionDate || record.startedAt.slice(0, 10)
    let group = groups[groups.length - 1]
    if (!group || group.key !== key) {
      group = { key, label: dayLabel(key), items: [] }
      groups.push(group)
    }
    const started = new Date(record.startedAt)
    const ended = new Date(started.getTime() + record.durationSec * 1000)
    group.items.push({
      record,
      range: `${fmtTime(started.toISOString())} - ${fmtTime(ended.toISOString())}`,
      color: sessionColor(record),
    })
  }
  return groups
})

// ---------- 专注趋势 ----------

const trendPeriods: { key: 'week' | 'month'; label: string }[] = [
  { key: 'week', label: '周' },
  { key: 'month', label: '月' },
]

const trendPeriod = ref<'week' | 'month'>('week')
const trendAnchor = ref(new Date())
const trendDaily = ref<DailyVo[]>([])

const trendCurrent = computed(() => isCurrentPeriod(trendAnchor.value, trendPeriod.value))
const trendLabel = computed(() => periodLabel(trendAnchor.value, trendPeriod.value))

async function loadTrend() {
  const from = dateStr(periodStart(trendAnchor.value, trendPeriod.value))
  const to = dateStr(lastDayOfPeriod(trendAnchor.value, trendPeriod.value))
  try {
    trendDaily.value = await getDaily(from, to)
  } catch (e) {
    trendDaily.value = []
  }
}

const trend = computed(() => {
  const days = trendDaily.value.map((day) => ({
    key: day.date,
    minutes: Math.round(day.totalSec / 60),
  }))
  const max = Math.max(60, ...days.map((day) => day.minutes))
  const bars = days.map((day, index) => {
    const d = parseDate(day.key)
    let label = ''
    if (trendPeriod.value === 'week') {
      label = WEEK_LABELS[d.getDay()]
    } else if (index === 0 || d.getDate() % 5 === 0 || index === days.length - 1) {
      label = `${d.getDate()}日`
    }
    return {
      ...day,
      height: `${day.minutes <= 0 ? 0 : Math.max(4, Math.round((day.minutes / max) * 100))}%`,
      label,
    }
  })
  const total = days.reduce((sum, day) => sum + day.minutes, 0)
  return { bars, average: days.length ? Math.round(total / days.length) : 0 }
})

function setTrendPeriod(period: 'week' | 'month') {
  if (trendPeriod.value === period) return
  trendPeriod.value = period
  loadTrend()
}

function shiftTrend(step: number) {
  if (step > 0 && trendCurrent.value) return
  if (trendPeriod.value === 'month') {
    const d = trendAnchor.value
    trendAnchor.value = new Date(d.getFullYear(), d.getMonth() + step, 1)
  } else {
    trendAnchor.value = addDays(trendAnchor.value, step * 7)
  }
  loadTrend()
}

// ---------- 专注时间线 ----------

const timelineAnchor = ref(new Date())
const timelineRecords = ref<SessionVo[]>([])

const timelineCurrent = computed(() => isCurrentPeriod(timelineAnchor.value, 'week'))
const timelineLabel = computed(() => periodLabel(timelineAnchor.value, 'week'))

async function loadTimeline() {
  const start = periodStart(timelineAnchor.value, 'week')
  const from = dateStr(start)
  const to = dateStr(lastDayOfPeriod(timelineAnchor.value, 'week'))
  try {
    timelineRecords.value = await listSessions({ from, to, limit: 500 })
  } catch (e) {
    timelineRecords.value = []
  }
}

const timelineDays = computed(() => {
  const start = periodStart(timelineAnchor.value, 'week')
  return Array.from({ length: 7 }, (_, index) => {
    const date = addDays(start, index)
    const key = dateStr(date)
    const events = timelineRecords.value
      .filter((record) => (record.sessionDate || record.startedAt.slice(0, 10)) === key)
      .map((record) => {
        const started = new Date(record.startedAt)
        const startMinutes = started.getHours() * 60 + started.getMinutes()
        const minutes = Math.min(Math.round(record.durationSec / 60), 1440 - startMinutes)
        return {
          id: record.id,
          top: (startMinutes / 1440) * 100,
          height: Math.max(1.4, (minutes / 1440) * 100),
          color: sessionColor(record),
        }
      })
    return { key, label: WEEK_LABELS[date.getDay()], date: date.getDate(), events }
  })
})

function shiftTimeline(step: number) {
  if (step > 0 && timelineCurrent.value) return
  timelineAnchor.value = addDays(timelineAnchor.value, step * 7)
  loadTimeline()
}

// ---------- 最佳专注时间 ----------

const bestAnchor = ref(new Date())
const bestRecords = ref<SessionVo[]>([])

const bestCurrent = computed(() => isCurrentPeriod(bestAnchor.value, 'month'))
const bestLabel = computed(() => periodLabel(bestAnchor.value, 'month'))

async function loadBest() {
  const from = dateStr(periodStart(bestAnchor.value, 'month'))
  const to = dateStr(lastDayOfPeriod(bestAnchor.value, 'month'))
  try {
    bestRecords.value = await listSessions({ from, to, limit: 500 })
  } catch (e) {
    bestRecords.value = []
  }
}

const bestBars = computed(() => {
  const totals = Array.from({ length: 24 }, () => 0)
  for (const record of bestRecords.value) {
    const hour = new Date(record.startedAt).getHours()
    totals[hour] += Math.round(record.durationSec / 60)
  }
  const max = Math.max(60, ...totals)
  return totals.map((minutes, hour) => ({
    hour,
    minutes,
    height: `${Math.max(2, Math.round((minutes / max) * 100))}%`,
    label: hour % 3 === 0 ? `${pad2(hour)}` : '',
  }))
})

function shiftBest(step: number) {
  if (step > 0 && bestCurrent.value) return
  const d = bestAnchor.value
  bestAnchor.value = new Date(d.getFullYear(), d.getMonth() + step, 1)
  loadBest()
}

// ---------- 年度热力图 ----------

const heatYear = ref(currentYear)
const heatDaily = ref<DailyVo[]>([])

async function loadHeat() {
  try {
    heatDaily.value = await getDaily(`${heatYear.value}-01-01`, `${heatYear.value}-12-31`)
  } catch (e) {
    heatDaily.value = []
  }
}

const heatTotals = computed(() => {
  const totals = new Map<string, number>()
  for (const day of heatDaily.value) totals.set(day.date, Math.round(day.totalSec / 60))
  return totals
})

const heatCells = computed(() => {
  const year = heatYear.value
  const first = new Date(year, 0, 1)
  const gridStart = addDays(first, -((first.getDay() + 6) % 7))
  const todayKey = dateStr()
  const cells: { key: string; empty: boolean; level: number; today: boolean }[] = []
  for (let week = 0; week < 53; week++) {
    for (let weekday = 0; weekday < 7; weekday++) {
      const date = addDays(gridStart, week * 7 + weekday)
      if (date.getFullYear() !== year) {
        cells.push({ key: `empty-${week}-${weekday}`, empty: true, level: 0, today: false })
        continue
      }
      const key = dateStr(date)
      const minutes = heatTotals.value.get(key) || 0
      const level = minutes === 0 ? 0 : minutes <= 60 ? 1 : minutes <= 180 ? 2 : minutes <= 300 ? 3 : 4
      cells.push({ key, empty: false, level, today: key === todayKey })
    }
  }
  return cells
})

function shiftHeat(step: number) {
  if (step > 0 && heatYear.value >= currentYear) return
  heatYear.value += step
  loadHeat()
}

// ---------- 加载 ----------

async function loadAll() {
  loading.value = true
  const results = await Promise.allSettled([
    loadOverview(),
    loadMeta(),
    loadDetail(),
    loadRecent(),
    loadTrend(),
    loadTimeline(),
    loadBest(),
    loadHeat(),
  ])
  const failed = results.find((r) => r.status === 'rejected')
  if (failed && failed.status === 'rejected') {
    uni.showToast({ title: '部分统计加载失败', icon: 'none' })
  }
  loading.value = false
}

onShow(() => {
  loadAll()
})
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 14px 14px 28px;
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.card {
  background: #ffffff;
  border-radius: 14px;
  padding: 16px;
}

.card-title {
  font-size: 14px;
  font-weight: 600;
  color: #202124;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 12px;
}

.subtle {
  font-size: 11.5px;
  color: #9aa0a6;
}

.empty {
  padding: 26px 0;
  text-align: center;
  font-size: 12.5px;
  color: #9aa0a6;
}

/* 概览 */
.overview-card .card-title {
  display: block;
  margin-bottom: 14px;
}

.overview-grid {
  display: flex;
  flex-wrap: wrap;
  row-gap: 16px;
}

.overview-item {
  flex: 1 1 50%;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 5px;
  padding-right: 10px;
}

.overview-value {
  font-size: 22px;
  font-weight: 650;
  color: #202124;
}

.overview-label {
  font-size: 11.5px;
  color: #5f6368;
}

.overview-hint {
  font-size: 10px;
  color: #9aa0a6;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.overview-hint.up {
  color: #188977;
}

.overview-hint.down {
  color: #e05c5c;
}

/* 周期控制 */
.period-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 7px;
  margin-bottom: 12px;
}

.period-chip {
  padding: 4px 11px;
  border-radius: 12px;
  background: #f4f6f9;
  color: #5f6368;
  font-size: 11.5px;
}

.period-chip.active {
  background: #eef2ff;
  color: #4772fa;
  font-weight: 600;
}

.period-nav {
  margin-left: auto;
  display: flex;
  align-items: center;
  background: #ffffff;
  border: 1px solid #ebedf0;
  border-radius: 8px;
  height: 26px;
}

.nav-btn {
  width: 24px;
  text-align: center;
  font-size: 15px;
  line-height: 1;
  color: #5f6368;
}

.nav-btn.disabled {
  color: #d5d9df;
}

.nav-label {
  min-width: 62px;
  padding: 0 2px;
  font-size: 11px;
  color: #5f6368;
  text-align: center;
  white-space: nowrap;
}

.mini-select {
  padding: 4px 10px;
  border: 1px solid #ebedf0;
  border-radius: 8px;
  font-size: 11.5px;
  color: #5f6368;
  background: #ffffff;
}

/* 详情 */
.detail-content {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
}

.donut {
  width: 150px;
  height: 150px;
  border-radius: 50%;
  display: flex;
  align-items: center;
  justify-content: center;
}

.donut-hole {
  width: 102px;
  height: 102px;
  border-radius: 50%;
  background: #ffffff;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 3px;
}

.donut-value {
  font-size: 18px;
  font-weight: 650;
  color: #202124;
}

.donut-label {
  font-size: 10px;
  color: #9aa0a6;
}

.distribution {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.dist-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 6px;
}

.dist-name {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
}

.dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  flex: 0 0 8px;
}

.dist-text {
  font-size: 12px;
  color: #5f6368;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dist-value {
  font-size: 10.5px;
  color: #9aa0a6;
  flex: 0 0 auto;
}

.dist-track {
  height: 6px;
  border-radius: 3px;
  background: #f7f8fa;
  overflow: hidden;
}

.dist-fill {
  height: 100%;
  border-radius: 3px;
}

/* 记录 */
.record-group {
  margin-bottom: 10px;
}

.group-label {
  display: block;
  margin-bottom: 2px;
  font-size: 11px;
  color: #9aa0a6;
}

.record-item {
  display: flex;
  gap: 8px;
  padding: 7px 0;
}

.record-rail {
  width: 10px;
  flex: 0 0 10px;
  display: flex;
  justify-content: center;
  padding-top: 5px;
}

.record-dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  border: 2px solid #ffffff;
  box-shadow: 0 0 0 1px #ebedf0;
}

.record-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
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
  font-size: 12.5px;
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

/* 趋势 */
.trend-average {
  font-size: 11px;
  color: #9aa0a6;
}

.trend-average-value {
  color: #4772fa;
  font-weight: 600;
}

.trend-bars {
  display: flex;
  align-items: flex-end;
  gap: 2px;
  height: 150px;
  padding-top: 4px;
}

.trend-col {
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.trend-area {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.trend-bar {
  width: 70%;
  max-width: 14px;
  background: #4772fa;
  border-radius: 3px 3px 0 0;
}

.trend-label {
  margin-top: 4px;
  height: 12px;
  font-size: 9px;
  color: #9aa0a6;
  white-space: nowrap;
}

/* 时间线 */
.timeline {
  display: flex;
  height: 210px;
  margin-top: 4px;
}

.tl-hours {
  position: relative;
  width: 38px;
  flex: 0 0 38px;
  height: 100%;
}

.tl-hour {
  position: absolute;
  right: 6px;
  font-size: 8.5px;
  color: #9aa0a6;
  transform: translateY(-50%);
  line-height: 1;
}

.tl-grid {
  flex: 1;
  display: flex;
  border-left: 1px solid #ebedf0;
  border-bottom: 1px solid #ebedf0;
}

.tl-col {
  position: relative;
  flex: 1;
  min-width: 0;
  border-right: 1px solid #ebedf0;
}

.tl-event {
  position: absolute;
  left: 18%;
  width: 64%;
  min-height: 3px;
  border-radius: 2px;
  opacity: 0.88;
}

.tl-labels {
  display: flex;
  margin: 6px 0 0 38px;
}

.tl-label {
  flex: 1;
  font-size: 9px;
  color: #9aa0a6;
  text-align: center;
  white-space: nowrap;
}

/* 最佳时段 */
.best-bars {
  display: flex;
  align-items: flex-end;
  gap: 2px;
  height: 140px;
}

.best-col {
  flex: 1;
  min-width: 0;
  height: 100%;
  display: flex;
  flex-direction: column;
  align-items: center;
}

.best-area {
  flex: 1;
  width: 100%;
  display: flex;
  align-items: flex-end;
  justify-content: center;
}

.best-bar {
  width: 72%;
  background: #4772fa;
  border-radius: 2px 2px 0 0;
}

.best-label {
  margin-top: 4px;
  height: 12px;
  font-size: 8px;
  color: #9aa0a6;
}

/* 热力图 */
.heat-scroll {
  width: 100%;
  padding: 6px 0 2px;
}

.heat-grid {
  display: grid;
  grid-template-rows: repeat(7, 10px);
  grid-auto-flow: column;
  grid-auto-columns: 10px;
  gap: 3px;
  width: 686px;
}

.heat-cell {
  width: 10px;
  height: 10px;
  border-radius: 2px;
  background: #edf0f5;
}

.heat-cell.empty {
  visibility: hidden;
}

.heat-cell.today {
  outline: 1px solid #4772fa;
  outline-offset: 1px;
}

.heat-cell.level-1 {
  background: #dbe5ff;
}

.heat-cell.level-2 {
  background: #a9beff;
}

.heat-cell.level-3 {
  background: #6f92fc;
}

.heat-cell.level-4 {
  background: #4772fa;
}

.heat-legend {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 14px;
}

.legend-item {
  display: flex;
  align-items: center;
  gap: 5px;
  font-size: 10px;
  color: #9aa0a6;
}
</style>