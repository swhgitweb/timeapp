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
          <view class="mini-select" @tap="pickGroupMode">{{ groupMode === 'list' ? '按清单' : '按任务' }} ▾</view>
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
          <view v-if="detailPeriod !== 'custom'" class="period-nav">
            <text class="nav-btn" @tap="shiftDetail(-1)">‹</text>
            <text class="nav-label">{{ detailLabel }}</text>
            <text :class="['nav-btn', detailCurrent ? 'disabled' : '']" @tap="shiftDetail(1)">›</text>
          </view>
        </view>
        <view v-if="detailPeriod === 'custom'" class="custom-range">
          <picker mode="date" :value="customFrom" :end="customTo" @change="onCustomFromChange">
            <view class="custom-date">{{ customFrom }}</view>
          </picker>
          <text class="custom-sep">至</text>
          <picker mode="date" :value="customTo" :start="customFrom" @change="onCustomToChange">
            <view class="custom-date">{{ customTo }}</view>
          </picker>
          <text class="custom-hint">最多 366 天</text>
        </view>

        <view class="detail-content">
          <view class="donut-wrap">
            <view class="donut">
              <svg class="donut-svg" viewBox="0 0 200 200" aria-hidden="true">
                <circle
                  v-if="!donutSegments.length"
                  cx="100"
                  cy="100"
                  :r="(DONUT_OUTER + DONUT_INNER) / 2"
                  fill="none"
                  stroke="#edf0f5"
                  :stroke-width="DONUT_OUTER - DONUT_INNER"
                />
                <path
                  v-for="segment in donutSegments"
                  :key="segment.key"
                  :class="['donut-seg', activeDistKey === segment.key ? 'active' : '']"
                  :d="segment.d"
                  :fill="segment.color"
                  :stroke="segment.color"
                  :stroke-width="DONUT_STROKE"
                  stroke-linejoin="round"
                  @tap="toggleDist(segment.key)"
                />
              </svg>
              <view class="donut-hole">
                <text class="donut-value">{{ activeItem ? fmtMin(activeItem.minutes) : fmtMin(detailTotal) }}</text>
                <text class="donut-label">{{ activeItem ? `${fmtPercent(activeItem.percent)}%` : '专注时长' }}</text>
                <text v-if="activeItem" class="donut-name">{{ activeItem.name }}</text>
              </view>
            </view>
            <text class="donut-caption">{{ detailItems.length }} 个分类 · {{ detailRecords.length }} 次专注</text>
          </view>
          <view v-if="displayItems.length" class="distribution">
            <view
              v-for="item in displayItems"
              :key="item.key"
              :class="['dist-row', activeDistKey === item.key ? 'active' : '']"
              @tap="toggleDist(item.key)"
            >
              <view class="dist-head">
                <view class="dist-name">
                  <text class="dist-text">{{ item.name }}</text>
                </view>
                <text class="dist-value">{{ fmtMin(item.minutes) }} · {{ fmtPercent(item.percent) }}%</text>
              </view>
              <view class="dist-track">
                <view class="dist-fill" :style="{ width: item.barPercent + '%', background: item.color }"></view>
              </view>
            </view>
            <text class="dist-hint">点击扇区或图例可查看该分类记录</text>
          </view>
          <text v-else class="empty">{{ detailLoading ? '加载中…' : '当前周期没有专注记录' }}</text>
          <view v-if="activeDistKey" class="cat-records">
            <view class="cat-head">
              <text class="cat-title">{{ activeItem?.name || '所选分类' }} · {{ activeRecords.length }} 条</text>
              <text class="cat-hint">点击记录可编辑</text>
            </view>
            <view v-for="item in activeRecords" :key="item.id" class="cat-row" @tap="openRecord(item)">
              <view class="cat-main">
                <text class="cat-time">{{ fmtDateTime(item.startedAt) }} · {{ fmtMin(item.durationSec / 60) }}</text>
                <text class="cat-name">{{ item.taskTitle || '未关联任务' }}</text>
              </view>
              <text class="cat-edit">编辑</text>
            </view>
            <text v-if="!activeRecords.length" class="empty">该分类暂无记录</text>
          </view>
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
            <text v-for="hour in [0, 4, 8, 12, 16, 20]" :key="hour" class="tl-hour" :style="{ top: (hour / 24) * 100 + '%' }">
              {{ pad2(hour) }}:00
            </text>
          </view>
          <view class="tl-grid">
            <view
              v-for="hour in [0, 4, 8, 12, 16, 20]"
              :key="'line-' + hour"
              class="tl-line"
              :style="{ top: (hour / 24) * 100 + '%' }"
            ></view>
            <view
              v-for="day in timelineDays"
              :key="day.key"
              class="tl-col"
            >
              <view
                v-for="event in day.events"
                :key="event.id"
                class="tl-event"
                :style="{ top: event.top + '%', height: event.height + '%', background: event.color }"
                @tap.stop="timelineDetail = event"
              ></view>
            </view>
            <view v-if="!timelineRecords.length && !timelineLoading" class="tl-empty">
              <text>{{ timelineCurrent ? '本周暂无专注记录' : '这一周暂无专注记录' }}</text>
            </view>
          </view>
        </view>
        <view class="tl-labels">
          <view
            v-for="day in timelineDays"
            :key="day.key"
            class="tl-label-wrap"
          >
            <text class="tl-label">周{{ day.label }}</text>
          </view>
        </view>
      </view>

      <view v-if="timelineDetail" class="tl-detail-mask" @tap="timelineDetail = null">
        <view class="tl-detail-card" @tap.stop>
          <view class="tl-detail-head">
            <view class="dot" :style="{ background: timelineDetail.color }"></view>
            <text class="tl-detail-title">{{ timelineDetail.title }}</text>
            <text class="tl-detail-close" @tap="timelineDetail = null">✕</text>
          </view>
          <view class="tl-detail-row"><text class="tl-detail-key">时间</text><text>{{ timelineDetail.timeText }}</text></view>
          <view class="tl-detail-row"><text class="tl-detail-key">时长</text><text>{{ fmtMin(timelineDetail.minutes) }}</text></view>
          <view class="tl-detail-row">
            <text class="tl-detail-key">状态</text>
            <text :class="timelineDetail.status === 'aborted' ? 'tl-aborted' : ''">
              {{ timelineDetail.status === 'aborted' ? '已中断' : '已完成' }}
            </text>
          </view>
          <text v-if="timelineDetail.note" class="tl-detail-note">{{ timelineDetail.note }}</text>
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
        <view class="best-chart">
          <view class="best-bars">
            <view
              v-for="bar in bestBars"
              :key="bar.hour"
              class="best-col"
              @tap="toggleBestHour(bar.hour)"
              @mouseenter="hoverBestHour = bar.minutes ? bar.hour : null"
              @mouseleave="hoverBestHour = null"
            >
              <view class="best-area">
                <view
                  v-if="bar.minutes"
                  :class="['best-bar', bestTipHour === bar.hour ? 'active' : '']"
                  :style="{ height: bar.height }"
                ></view>
              </view>
              <text :class="['best-label', bestTipHour === bar.hour ? 'active' : '']">{{ bar.label }}</text>
            </view>
          </view>
          <view v-if="bestTip" class="chart-tip" :style="bestTipStyle">
            <text class="chart-tip-main">{{ pad2(bestTip.hour) }}:00 · {{ fmtMin(bestTip.minutes) }}</text>
            <text class="chart-tip-sub">占本月 {{ fmtPercent(bestTip.percent) }}%</text>
          </view>
        </view>
        <text class="chart-hint">悬浮或点击柱子可查看该时段专注时长</text>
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
        <view class="heat-chart">
          <scroll-view scroll-x class="heat-scroll">
            <view class="heat-grid">
              <view
                v-for="cell in heatCells"
                :key="cell.key"
                :class="[
                  'heat-cell',
                  'level-' + cell.level,
                  { empty: cell.empty, today: cell.today, active: heatTip && heatTip.key === cell.key },
                ]"
                @tap="onHeatCellTap(cell)"
                @mouseenter="hoverHeatKey = cell.empty ? null : cell.key"
                @mouseleave="hoverHeatKey = null"
              ></view>
            </view>
          </scroll-view>
          <view v-if="heatTip" class="chart-tip heat-tip">
            <text class="chart-tip-main">{{ shortDate(heatTip.key) }} · {{ fmtMin(heatTip.minutes) }}</text>
          </view>
        </view>
        <text class="chart-hint">悬浮或点击格子可查看当天专注时长</text>
        <view class="heat-legend">
          <view class="legend-item"><view class="heat-cell level-0"></view><text>0m</text></view>
          <view class="legend-item"><view class="heat-cell level-1"></view><text>0-1h</text></view>
          <view class="legend-item"><view class="heat-cell level-2"></view><text>1-3h</text></view>
          <view class="legend-item"><view class="heat-cell level-3"></view><text>3-5h</text></view>
          <view class="legend-item"><view class="heat-cell level-4"></view><text>&gt;5h</text></view>
        </view>
      </view>
    </template>

    <SessionEditor
      :open="editorOpen"
      :session="editingSession"
      @close="closeEditor"
      @saved="onSessionSaved"
    />
  </view>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import SessionEditor from '../../components/SessionEditor.vue'
import { listLists, listTasks } from '../../api/basic'
import { getDaily, getSummary, listSessions } from '../../api/session'
import type { DailyVo, FocusTask, SessionVo, SummaryVo, TaskList } from '../../api/types'
import {
  addDays,
  dateStr,
  dayLabel,
  fmtDateTime,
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
const CHART_PALETTE = ['#4A8DF7', '#2BC7A0', '#F6C945', '#F26D7D', '#9B8AFB', '#4FC3F7']
const TIMELINE_COMPLETED = '#4A7DF7'
const TIMELINE_ABORTED = '#7FA6FF'
const DONUT_OUTER = 92
const DONUT_INNER = 74
const DONUT_STROKE = 5
const DONUT_GAP_DEG = 4.8
const DONUT_MIN_SWEEP = 1.2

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

function fmtPercent(value: number): string {
  if (!Number.isFinite(value) || value <= 0) return '0'
  return value.toFixed(2).replace(/\.?0+$/, '')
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
type DetailPeriod = Period | 'custom'
const periods: { key: DetailPeriod; label: string }[] = [
  { key: 'day', label: '日' },
  { key: 'week', label: '周' },
  { key: 'month', label: '月' },
  { key: 'custom', label: '自定义' },
]

const groupMode = ref<'list' | 'task'>('list')
const detailPeriod = ref<DetailPeriod>('week')
const detailAnchor = ref(new Date())
const detailRecords = ref<SessionVo[]>([])
const detailLoading = ref(false)
const customFrom = ref(dateStr(addDays(new Date(), -6)))
const customTo = ref(dateStr())

const detailCurrent = computed(
  () => detailPeriod.value !== 'custom' && isCurrentPeriod(detailAnchor.value, detailPeriod.value),
)
const detailLabel = computed(() => {
  if (detailPeriod.value === 'custom') {
    return `${shortDate(customFrom.value)} - ${shortDate(customTo.value)}`
  }
  return periodLabel(detailAnchor.value, detailPeriod.value)
})

function shortDate(key: string): string {
  const date = parseDate(key)
  if (Number.isNaN(date.getTime())) return key
  return `${date.getMonth() + 1}/${date.getDate()}`
}

async function loadDetail() {
  const period = detailPeriod.value
  let from: string
  let to: string
  if (period === 'custom') {
    const start = customFrom.value <= customTo.value ? customFrom.value : customTo.value
    const end = customFrom.value <= customTo.value ? customTo.value : customFrom.value
    from = start
    to = end
  } else {
    from = dateStr(periodStart(detailAnchor.value, period))
    to = dateStr(lastDayOfPeriod(detailAnchor.value, period))
  }
  detailLoading.value = true
  try {
    detailRecords.value = await listSessions({ from, to, limit: 500 })
  } catch (e) {
    detailRecords.value = []
  } finally {
    detailLoading.value = false
  }
}

interface DistBase {
  key: string
  name: string
  color: string
  sec: number
  count: number
}

interface DistItem extends DistBase {
  minutes: number
  percent: number
  barPercent: number
}

function distKeyOf(record: SessionVo): string {
  const list = listOf(record)
  return groupMode.value === 'list'
    ? (list ? `list-${list.id}` : 'unlinked')
    : `task-${record.taskTitle || '未关联任务'}`
}

const detailItems = computed<DistItem[]>(() => {
  const groups = new Map<string, { key: string; name: string; color: string; sec: number; count: number }>()
  for (const record of detailRecords.value) {
    const list = listOf(record)
    const byList = groupMode.value === 'list'
    const key = distKeyOf(record)
    const name = byList ? (list?.name || '未关联任务') : (record.taskTitle || '未关联任务')
    const item = groups.get(key) ?? { key, name, color: FALLBACK_COLOR, sec: 0, count: 0 }
    item.sec += Math.max(0, record.durationSec)
    item.count += 1
    groups.set(key, item)
  }
  const sorted = [...groups.values()].sort((a, b) => b.sec - a.sec)
  return decorateItems(
    sorted.map((item, index) => ({
      ...item,
      color: CHART_PALETTE[index % CHART_PALETTE.length],
    })),
  )
})

const detailTotal = computed(() =>
  Math.round(detailItems.value.reduce((sum, item) => sum + item.sec, 0) / 60),
)

const MAX_SLICES = 5
const OTHER_COLOR = '#c4c8ce'
const activeDistKey = ref('')

/** 统一计算分钟、占总时长百分比和相对最大项的条形宽度 */
function decorateItems(items: DistBase[]): DistItem[] {
  const total = items.reduce((sum, item) => sum + item.sec, 0)
  const max = Math.max(0, ...items.map((item) => item.sec))
  return items.map((item) => ({
    ...item,
    minutes: Math.round(item.sec / 60),
    percent: total ? (item.sec / total) * 100 : 0,
    barPercent: max ? (item.sec / max) * 100 : 0,
  }))
}

/** 饼图最多展示 5 个分类，其余合并为「其他」，避免扇区与图例过碎 */
const displayItems = computed<DistItem[]>(() => {
  const items = detailItems.value
  if (items.length <= MAX_SLICES + 1) return items
  const head = items.slice(0, MAX_SLICES)
  const rest = items.slice(MAX_SLICES)
  const sec = rest.reduce((sum, item) => sum + item.sec, 0)
  return decorateItems([
    ...head,
    {
      key: 'other',
      name: `其他 ${rest.length} 项`,
      color: OTHER_COLOR,
      sec,
      count: rest.reduce((sum, item) => sum + item.count, 0),
    },
  ])
})

const activeItem = computed(() => displayItems.value.find((item) => item.key === activeDistKey.value) || null)

const activeRecords = computed(() => {
  if (!activeDistKey.value) return []
  if (activeDistKey.value === 'other') {
    const headKeys = new Set(
      displayItems.value.filter((item) => item.key !== 'other').map((item) => item.key),
    )
    return detailRecords.value.filter((record) => !headKeys.has(distKeyOf(record)))
  }
  return detailRecords.value.filter((record) => distKeyOf(record) === activeDistKey.value)
})

const editorOpen = ref(false)
const editingSession = ref<SessionVo | null>(null)

function openRecord(record: SessionVo) {
  editingSession.value = record
  editorOpen.value = true
}

function closeEditor() {
  editorOpen.value = false
  editingSession.value = null
}

async function onSessionSaved() {
  closeEditor()
  await loadAll()
}

watch(detailItems, () => {
  activeDistKey.value = ''
})

function toggleDist(key: string) {
  activeDistKey.value = activeDistKey.value === key ? '' : key
}

function fadeColor(hex: string): string {
  if (!/^#[0-9a-fA-F]{6}$/.test(hex)) return '#e3e6ea'
  const r = Number.parseInt(hex.slice(1, 3), 16)
  const g = Number.parseInt(hex.slice(3, 5), 16)
  const b = Number.parseInt(hex.slice(5, 7), 16)
  const mix = (value: number) => Math.round(value + (255 - value) * 0.78)
  const toHex = (value: number) => value.toString(16).padStart(2, '0')
  return `#${toHex(mix(r))}${toHex(mix(g))}${toHex(mix(b))}`
}

function polarPoint(radius: number, angle: number): { x: number; y: number } {
  const rad = (angle * Math.PI) / 180
  return { x: 100 + radius * Math.cos(rad), y: 100 + radius * Math.sin(rad) }
}

function describeArc(startAngle: number, sweep: number): string {
  const outerRadius = DONUT_OUTER - DONUT_STROKE / 2
  const innerRadius = DONUT_INNER + DONUT_STROKE / 2
  const endAngle = startAngle + sweep
  const largeArc = sweep > 180 ? 1 : 0
  const outerStart = polarPoint(outerRadius, startAngle)
  const outerEnd = polarPoint(outerRadius, endAngle)
  const innerEnd = polarPoint(innerRadius, endAngle)
  const innerStart = polarPoint(innerRadius, startAngle)
  return [
    `M ${outerStart.x.toFixed(2)} ${outerStart.y.toFixed(2)}`,
    `A ${outerRadius} ${outerRadius} 0 ${largeArc} 1 ${outerEnd.x.toFixed(2)} ${outerEnd.y.toFixed(2)}`,
    `L ${innerEnd.x.toFixed(2)} ${innerEnd.y.toFixed(2)}`,
    `A ${innerRadius} ${innerRadius} 0 ${largeArc} 0 ${innerStart.x.toFixed(2)} ${innerStart.y.toFixed(2)}`,
    'Z',
  ].join(' ')
}

const donutSegments = computed(() => {
  const items = displayItems.value
  const total = items.reduce((sum, item) => sum + item.sec, 0)
  if (!total) return []
  let cursor = 0
  return items.map((item) => {
    const rawSweep = (item.sec / total) * 360
    const sweep = Math.max(DONUT_MIN_SWEEP, rawSweep - DONUT_GAP_DEG)
    const startAngle = -90 + cursor + Math.max(0, rawSweep - sweep) / 2
    cursor += rawSweep
    const color = activeDistKey.value && activeDistKey.value !== item.key
      ? fadeColor(item.color)
      : item.color
    return { key: item.key, color, d: describeArc(startAngle, sweep) }
  })
})

function pickGroupMode() {
  uni.showActionSheet({
    itemList: groupLabels,
    success: (res) => {
      groupMode.value = res.tapIndex === 1 ? 'task' : 'list'
    },
  })
}

function setDetailPeriod(period: DetailPeriod) {
  if (detailPeriod.value === period) return
  detailPeriod.value = period
  loadDetail()
}

function onCustomFromChange(e: { detail: { value: string } }) {
  customFrom.value = e.detail.value
  loadDetail()
}

function onCustomToChange(e: { detail: { value: string } }) {
  customTo.value = e.detail.value
  loadDetail()
}

function shiftDetail(step: number) {
  const period = detailPeriod.value
  if (period === 'custom') return
  if (step > 0 && detailCurrent.value) return
  if (period === 'month') {
    const d = detailAnchor.value
    detailAnchor.value = new Date(d.getFullYear(), d.getMonth() + step, 1)
  } else {
    detailAnchor.value = addDays(detailAnchor.value, step * (period === 'week' ? 7 : 1))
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
const timelineLoading = ref(false)
const timelineDetail = ref<TimelineEvent | null>(null)

interface TimelineEvent {
  id: number
  top: number
  height: number
  color: string
  title: string
  timeText: string
  minutes: number
  status: string
  note: string
}

const timelineCurrent = computed(() => isCurrentPeriod(timelineAnchor.value, 'week'))
const timelineLabel = computed(() => periodLabel(timelineAnchor.value, 'week'))

async function loadTimeline() {
  const start = periodStart(timelineAnchor.value, 'week')
  const from = dateStr(start)
  const to = dateStr(lastDayOfPeriod(timelineAnchor.value, 'week'))
  timelineLoading.value = true
  timelineDetail.value = null
  try {
    timelineRecords.value = await listSessions({ from, to, limit: 500 })
  } catch (e) {
    timelineRecords.value = []
  } finally {
    timelineLoading.value = false
  }
}

const timelineDays = computed(() => {
  const start = periodStart(timelineAnchor.value, 'week')
  return Array.from({ length: 7 }, (_, index) => {
    const date = addDays(start, index)
    const key = dateStr(date)
    const records = timelineRecords.value.filter(
      (record) => (record.sessionDate || record.startedAt.slice(0, 10)) === key,
    )
    const events: TimelineEvent[] = records.map((record) => {
      const started = new Date(record.startedAt)
      const ended = new Date(started.getTime() + record.durationSec * 1000)
      const startMinutes = started.getHours() * 60 + started.getMinutes()
      const minutes = Math.max(1, Math.min(Math.round(record.durationSec / 60), 1440 - startMinutes))
      return {
        id: record.id,
        top: (startMinutes / 1440) * 100,
        height: Math.max(2.2, (minutes / 1440) * 100),
        color: record.status === 'aborted' ? TIMELINE_ABORTED : TIMELINE_COMPLETED,
        title: record.taskTitle || '未关联任务',
        timeText: `${fmtTime(record.startedAt)}–${fmtTime(ended.toISOString())}`,
        minutes,
        status: record.status,
        note: record.note || '',
      }
    })
    return {
      key,
      label: WEEK_LABELS[date.getDay()],
      events,
    }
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

/** 点击柱子选中的小时；再次点击取消 */
const bestDetailHour = ref<number | null>(null)
/** 鼠标悬浮的小时（H5） */
const hoverBestHour = ref<number | null>(null)

const bestTipHour = computed(() => hoverBestHour.value ?? bestDetailHour.value)

const bestTip = computed(() => {
  const hour = bestTipHour.value
  if (hour === null) return null
  const minutes = bestBars.value[hour]?.minutes ?? 0
  if (!minutes) return null
  const total = bestBars.value.reduce((sum, item) => sum + item.minutes, 0)
  return { hour, minutes, percent: total ? (minutes / total) * 100 : 0 }
})

/** 气泡跟随柱子水平位置，贴边时改为左/右对齐避免溢出 */
const bestTipStyle = computed(() => {
  const tip = bestTip.value
  if (!tip) return {}
  const percent = ((tip.hour + 0.5) / 24) * 100
  const style: Record<string, string> = {
    bottom: `min(calc(${bestBars.value[tip.hour].height} + 10px), calc(100% - 34px))`,
  }
  if (percent < 12) style.left = '0'
  else if (percent > 88) style.right = '0'
  else {
    style.left = `${percent}%`
    style.transform = 'translateX(-50%)'
  }
  return style
})

function toggleBestHour(hour: number) {
  if (!(bestBars.value[hour]?.minutes ?? 0)) return
  bestDetailHour.value = bestDetailHour.value === hour ? null : hour
}

watch(bestAnchor, () => {
  bestDetailHour.value = null
  hoverBestHour.value = null
})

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

/** 点击热力图格子选中的日期；再次点击取消 */
const heatDetail = ref<{ key: string; minutes: number } | null>(null)
/** 鼠标悬浮的格子日期（H5） */
const hoverHeatKey = ref<string | null>(null)

const heatTip = computed(() => {
  const key = hoverHeatKey.value ?? heatDetail.value?.key ?? null
  if (!key) return null
  return { key, minutes: heatTotals.value.get(key) || 0 }
})

function onHeatCellTap(cell: { key: string; empty: boolean }) {
  if (cell.empty) return
  if (heatDetail.value?.key === cell.key) {
    heatDetail.value = null
    return
  }
  heatDetail.value = { key: cell.key, minutes: heatTotals.value.get(cell.key) || 0 }
}

watch(heatYear, () => {
  heatDetail.value = null
  hoverHeatKey.value = null
})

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

.custom-range {
  display: flex;
  align-items: center;
  gap: 7px;
  margin-bottom: 12px;
}

.custom-date {
  padding: 5px 10px;
  border: 1px solid #ebedf0;
  border-radius: 8px;
  background: #ffffff;
  font-size: 11.5px;
  color: #5f6368;
}

.custom-sep {
  font-size: 11px;
  color: #9aa0a6;
}

.custom-hint {
  margin-left: auto;
  font-size: 9.5px;
  color: #b0b4ba;
}

/* 详情 */
.detail-content {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 16px;
}

.donut-wrap {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 9px;
}

.donut {
  position: relative;
  width: 164px;
  height: 164px;
  display: flex;
  align-items: center;
  justify-content: center;
}

.donut-svg {
  display: block;
  width: 100%;
  height: 100%;
}

.donut-hole {
  position: absolute;
  inset: 0;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  gap: 2px;
  pointer-events: none;
}

.donut-value {
  font-size: 20px;
  font-weight: 650;
  color: #202124;
}

.donut-label {
  font-size: 10.5px;
  color: #9aa0a6;
}

.donut-name {
  max-width: 94px;
  font-size: 9px;
  color: #5f6368;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.donut-caption {
  font-size: 10.5px;
  color: #9aa0a6;
}

.distribution {
  width: 100%;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.dist-row {
  padding: 7px 8px 8px;
  border-radius: 9px;
  transition: background 0.18s;
}

.dist-row.active {
  background: #f6f8ff;
  box-shadow: inset 0 0 0 1px #e3e9ff;
}

.dist-row.active .dist-text {
  color: #202124;
  font-weight: 600;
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
  font-size: 10px;
  color: #9aa0a6;
  flex: 0 0 auto;
}

.dist-track {
  height: 8px;
  border-radius: 999px;
  background: #f3f5f8;
  overflow: hidden;
}

.dist-fill {
  height: 100%;
  border-radius: 999px;
  transition: width 0.25s ease;
}

.dist-hint {
  padding-top: 4px;
  font-size: 9.5px;
  color: #b0b4ba;
  text-align: center;
}

/* 分类原始记录 */
.cat-records {
  width: 100%;
  margin-top: 8px;
  padding-top: 10px;
  border-top: 1px dashed #ebedf0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cat-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 4px;
}

.cat-title {
  font-size: 11.5px;
  font-weight: 600;
  color: #202124;
}

.cat-hint {
  font-size: 9.5px;
  color: #b0b4ba;
}

.cat-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 7px 6px;
  border-radius: 8px;
}

.cat-row:active {
  background: #f6f8ff;
}

.cat-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.cat-time {
  font-size: 10.5px;
  color: #9aa0a6;
}

.cat-name {
  font-size: 12px;
  color: #202124;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.cat-edit {
  flex: 0 0 auto;
  font-size: 11px;
  color: #4772fa;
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
  height: 230px;
  margin-top: 8px;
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
  position: relative;
  flex: 1;
  display: flex;
  border-bottom: 1px dashed #e6e9ef;
}

.tl-line {
  position: absolute;
  left: 0;
  right: 0;
  z-index: 0;
  height: 0;
  border-top: 1px dashed #e6e9ef;
}

.tl-col {
  position: relative;
  flex: 1;
  min-width: 0;
  z-index: 1;
}

.tl-event {
  position: absolute;
  left: 0;
  width: 100%;
  z-index: 2;
  min-height: 4px;
  border-radius: 0;
}

.tl-empty {
  position: absolute;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  z-index: 4;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 11.5px;
  color: #9aa0a6;
  background: rgba(255, 255, 255, 0.72);
}

.tl-labels {
  display: flex;
  margin: 7px 0 0 38px;
}

.tl-label-wrap {
  flex: 1;
  min-width: 0;
  display: flex;
  align-items: center;
  justify-content: center;
}

.tl-label {
  font-size: 8.5px;
  color: #9aa0a6;
  white-space: nowrap;
}

.tl-detail-mask {
  position: fixed;
  left: 0;
  right: 0;
  top: 0;
  bottom: 0;
  z-index: 120;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(0, 0, 0, 0.35);
}

.tl-detail-card {
  width: 100%;
  padding: 18px 18px 26px;
  background: #ffffff;
  border-radius: 16px 16px 0 0;
}

.tl-detail-head {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 12px;
}

.tl-detail-title {
  flex: 1;
  min-width: 0;
  font-size: 15px;
  font-weight: 600;
  color: #202124;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.tl-detail-close {
  padding: 2px 4px;
  font-size: 15px;
  color: #9aa0a6;
}

.tl-detail-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 8px 0;
  border-bottom: 1px solid #f4f6f8;
  font-size: 13px;
  color: #202124;
}

.tl-detail-key {
  color: #9aa0a6;
  font-size: 12px;
}

.tl-aborted {
  color: #e05c5c;
}

.tl-detail-note {
  display: block;
  margin-top: 10px;
  font-size: 12px;
  color: #5f6368;
  line-height: 1.6;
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

.heat-cell.active {
  outline: 2px solid #202124;
  outline-offset: 1px;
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

/* ---------- 图表交互态 ---------- */
.donut-seg {
  transition: opacity 0.15s ease;
}

.best-col {
  cursor: pointer;
}

.best-bar.active {
  background: #202124;
}

.best-label.active {
  color: #202124;
  font-weight: 600;
}

.best-chart,
.heat-chart {
  position: relative;
}

.chart-tip {
  position: absolute;
  z-index: 5;
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: 6px 9px;
  border-radius: 8px;
  background: rgba(32, 33, 36, 0.92);
  box-shadow: 0 6px 16px rgba(32, 33, 36, 0.18);
  white-space: nowrap;
  pointer-events: none;
}

.chart-tip-main {
  font-size: 11px;
  font-weight: 600;
  color: #ffffff;
}

.chart-tip-sub {
  font-size: 10px;
  color: rgba(255, 255, 255, 0.72);
}

.heat-tip {
  top: 2px;
  left: 50%;
  transform: translateX(-50%);
}

.chart-hint {
  display: block;
  margin-top: 8px;
  font-size: 10.5px;
  color: #9aa0a6;
}
</style>