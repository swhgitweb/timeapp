<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import dayjs, { type Dayjs } from 'dayjs'
import type { EChartsOption } from 'echarts'
import EChart from '../components/EChart.vue'
import SessionEditDialog from '../components/SessionEditDialog.vue'
import { getDaily, getSummary, listSessions, type DailyVO, type SessionVO } from '../api/session'
import {
  listCalendarLists,
  listCalendarTasks,
  type CalendarList,
  type CalendarTask,
} from '../api/calendar'
import { todayStr } from '../utils/date'

type Period = 'day' | 'week' | 'month'

const WEEK_LABELS = ['日', '一', '二', '三', '四', '五', '六']
const FALLBACK_COLOR = '#a5adba'
const CHART_PALETTE = ['#4A8DF7', '#2BC7A0', '#F6C945', '#F26D7D', '#9B8AFB', '#4FC3F7']
const TIMELINE_COMPLETED = '#4A7DF7'
const TIMELINE_ABORTED = '#7FA6FF'

const today = dayjs().startOf('day')
const todayKey = todayStr()

function pad(value: number): string {
  return String(value).padStart(2, '0')
}

/** 分钟 → "1h20m" / "45m" */
function fmtMin(minutes: number): string {
  const value = Math.max(0, Math.round(minutes || 0))
  const h = Math.floor(value / 60)
  const m = value % 60
  return h ? `${h}h${m ? `${m}m` : ''}` : `${m}m`
}

/** 百分比：最多两位小数，去掉末尾 0 */
function fmtPercent(value: number): string {
  if (!Number.isFinite(value) || value <= 0) return '0'
  return value.toFixed(2).replace(/\.?0+$/, '')
}

function comparison(delta: number, unit = ''): { text: string; direction: 'up' | 'down' | 'flat' } {
  if (!delta) return { text: '与前一天持平', direction: 'flat' }
  const amount = unit === '个' ? Math.abs(delta) : fmtMin(Math.abs(delta))
  return {
    text: `比前一天${delta > 0 ? '多' : '少'}${amount}${unit}`,
    direction: delta > 0 ? 'up' : 'down',
  }
}

// ---------- 周期计算 ----------
function periodStart(anchor: Dayjs, period: Period): Dayjs {
  if (period === 'week') return anchor.subtract((anchor.day() + 6) % 7, 'day').startOf('day')
  if (period === 'month') return anchor.startOf('month')
  return anchor.startOf('day')
}

function periodEnd(anchor: Dayjs, period: Period): Dayjs {
  if (period === 'week') return periodStart(anchor, 'week').add(7, 'day')
  if (period === 'month') return periodStart(anchor, 'month').add(1, 'month')
  return periodStart(anchor, 'day').add(1, 'day')
}

function isCurrentPeriod(anchor: Dayjs, period: Period): boolean {
  const start = periodStart(anchor, period)
  const end = periodEnd(anchor, period)
  return !today.isBefore(start) && today.isBefore(end)
}

/** 周期内最后一个自然日；当前周期截止到今天，避免把未来日期算进柱状图 */
function lastDay(start: Dayjs, endExclusive: Dayjs): Dayjs {
  const last = endExclusive.subtract(1, 'day').startOf('day')
  if (last.isBefore(start)) return start
  return last.isAfter(today) ? today : last
}

function periodLabel(anchor: Dayjs, period: Period): string {
  if (isCurrentPeriod(anchor, period)) {
    return period === 'day' ? '今天' : period === 'week' ? '本周' : '本月'
  }
  if (period === 'day') return anchor.format('M月D日')
  if (period === 'month') return anchor.format('YYYY年M月')
  const start = periodStart(anchor, 'week')
  const end = start.add(6, 'day')
  return `${start.format('M/D')} - ${end.format('M/D')}`
}

// ---------- 公共状态 ----------
const loading = ref(false)
const loadError = ref('')
const lists = ref<CalendarList[]>([])
const tasks = ref<CalendarTask[]>([])

const listMap = computed(() => new Map(lists.value.map((list) => [list.id, list])))
const taskMap = computed(() => new Map(tasks.value.map((task) => [task.id, task])))

function listOf(session: SessionVO): CalendarList | undefined {
  const task = session.taskId != null ? taskMap.value.get(session.taskId) : undefined
  return task?.listId != null ? listMap.value.get(task.listId) : undefined
}

function sessionColor(session: SessionVO): string {
  return listOf(session)?.color || FALLBACK_COLOR
}

async function run(task: () => Promise<void>) {
  try {
    await task()
  } catch (e) {
    loadError.value = e instanceof Error ? e.message : '加载失败'
  }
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

const hints = computed(() => ({
  count: comparison(overview.value.countDelta, '个'),
  minutes: comparison(overview.value.minuteDelta),
}))

async function loadOverview() {
  const yesterdayKey = today.subtract(1, 'day').format('YYYY-MM-DD')
  const [all, todaySummary, yesterdaySummary] = await Promise.all([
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
  const [listRows, taskRows] = await Promise.all([listCalendarLists(), listCalendarTasks()])
  lists.value = listRows
  tasks.value = taskRows
}

// ---------- 专注详情 ----------
type DetailPeriod = Period | 'custom'

const groupMode = ref<'list' | 'task'>('list')
const detailPeriod = ref<DetailPeriod>('week')
const detailAnchor = ref(dayjs())
const detailRecords = ref<SessionVO[]>([])
const detailLoading = ref(false)

/** 自定义范围：起止日期，最多跨度 366 天 */
const customFrom = ref(dayjs().subtract(6, 'day').format('YYYY-MM-DD'))
const customTo = ref(dayjs().format('YYYY-MM-DD'))

const detailCurrent = computed(() =>
  detailPeriod.value === 'custom'
    ? false
    : isCurrentPeriod(detailAnchor.value, detailPeriod.value),
)

const detailLabel = computed(() => {
  if (detailPeriod.value === 'custom') {
    const [from, to] = customFrom.value <= customTo.value
      ? [customFrom.value, customTo.value]
      : [customTo.value, customFrom.value]
    return `${dayjs(from).format('M/D')} - ${dayjs(to).format('M/D')}`
  }
  return periodLabel(detailAnchor.value, detailPeriod.value)
})

async function loadDetail() {
  detailLoading.value = true
  try {
    if (detailPeriod.value === 'custom') {
      const [from, to] = customFrom.value <= customTo.value
        ? [customFrom.value, customTo.value]
        : [customTo.value, customFrom.value]
      detailRecords.value = await listSessions({ from, to, limit: 500 })
      return
    }
    const start = periodStart(detailAnchor.value, detailPeriod.value)
    const end = periodEnd(detailAnchor.value, detailPeriod.value)
    detailRecords.value = await listSessions({
      from: start.format('YYYY-MM-DD'),
      to: lastDay(start, end).format('YYYY-MM-DD'),
      limit: 500,
    })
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
  barPercent: number
}

const detailItems = computed<DistItem[]>(() => {
  const groups = new Map<string, { key: string; name: string; color: string; sec: number; count: number }>()
  for (const record of detailRecords.value) {
    const list = listOf(record)
    const byList = groupMode.value === 'list'
    const key = byList ? (list ? `list-${list.id}` : 'unlinked') : `task-${record.taskTitle || '未关联任务'}`
    const name = byList ? (list?.name || '未关联任务') : (record.taskTitle || '未关联任务')
    const item = groups.get(key) ?? { key, name, color: FALLBACK_COLOR, sec: 0, count: 0 }
    item.sec += Math.max(0, record.durationSec)
    item.count += 1
    groups.set(key, item)
  }
  const sorted = [...groups.values()].sort((a, b) => b.sec - a.sec)
  const totalSec = sorted.reduce((sum, item) => sum + item.sec, 0)
  const maxSec = sorted.length ? sorted[0].sec : 0
  return sorted.map((item, index) => ({
    ...item,
    color: CHART_PALETTE[index % CHART_PALETTE.length],
    minutes: Math.round(item.sec / 60),
    percent: totalSec ? (item.sec / totalSec) * 100 : 0,
    barPercent: maxSec ? (item.sec / maxSec) * 100 : 0,
  }))
})

const detailTotal = computed(() =>
  Math.round(detailItems.value.reduce((sum, item) => sum + item.sec, 0) / 60),
)

const hoveredDetailKey = ref('')
const activeDetailKey = ref('')

const focusedDetailItem = computed(() => {
  const key = hoveredDetailKey.value || activeDetailKey.value
  return key ? detailItems.value.find((item) => item.key === key) || null : null
})

function onDonutHover(params: { name?: string }) {
  const item = detailItems.value.find((entry) => entry.name === params.name)
  hoveredDetailKey.value = item?.key || ''
}

function onDonutLeave() {
  hoveredDetailKey.value = ''
}

const donutOption = computed<EChartsOption>(() => ({
  animationDuration: 260,
  aria: {
    enabled: true,
    label: { description: `专注详情，共 ${fmtMin(detailTotal.value)}` },
  },
  tooltip: {
    trigger: 'item',
    backgroundColor: '#202124',
    borderWidth: 0,
    textStyle: { color: '#fff', fontSize: 11 },
    formatter: (params: unknown) => {
      const item = params as { name?: string; value?: number; percent?: number }
      const pct = Number(item.percent || 0).toFixed(2).replace(/\.?0+$/, '')
      return `${item.name}<br/>${fmtMin(Number(item.value || 0))} · ${pct}%`
    },
  },
  series: [
    {
      type: 'pie',
      radius: ['82%', '100%'],
      center: ['50%', '50%'],
      startAngle: 90,
      clockwise: true,
      avoidLabelOverlap: false,
      label: { show: false },
      labelLine: { show: false },
      itemStyle: { borderColor: '#fff', borderWidth: 2, borderRadius: 4 },
      emphasis: { scale: false, itemStyle: { opacity: 1 } },
      data: detailItems.value.map((item) => ({
        name: item.name,
        value: item.minutes,
        itemStyle: {
          color: item.color,
          opacity: activeDetailKey.value && activeDetailKey.value !== item.key ? 0.25 : 1,
        },
      })),
    },
  ],
}))

// ---------- 专注记录 ----------
/** 当前高亮分类下的原始记录，用于联动查看与编辑 */
const activeRecords = computed(() => {
  const key = activeDetailKey.value
  if (!key) return []
  return detailRecords.value.filter((record) => {
    const list = listOf(record)
    const byList = groupMode.value === 'list'
    const recordKey = byList
      ? (list ? `list-${list.id}` : 'unlinked')
      : `task-${record.taskTitle || '未关联任务'}`
    return recordKey === key
  })
})

const editorOpen = ref(false)
const editingSession = ref<SessionVO | null>(null)

function openDetailRecord(record: SessionVO) {
  editingSession.value = record
  editorOpen.value = true
}

function closeDetailEditor() {
  editorOpen.value = false
  editingSession.value = null
}

async function onDetailRecordSaved() {
  closeDetailEditor()
  await Promise.all([loadDetail(), loadRecent()])
}

const recentRecords = ref<SessionVO[]>([])

async function loadRecent() {
  recentRecords.value = await listSessions({ limit: 50 })
}

interface RecordItem {
  record: SessionVO
  range: string
  color: string
}

const recordGroups = computed<{ key: string; label: string; items: RecordItem[] }[]>(() => {
  const groups: { key: string; label: string; items: RecordItem[] }[] = []
  for (const record of recentRecords.value) {
    const key = record.sessionDate
    let group = groups[groups.length - 1]
    if (!group || group.key !== key) {
      group = { key, label: dayjs(key).format('M月D日'), items: [] }
      groups.push(group)
    }
    const started = dayjs(record.startedAt)
    const ended = started.add(record.durationSec, 'second')
    group.items.push({
      record,
      range: `${started.format('HH:mm')} - ${ended.format('HH:mm')}`,
      color: sessionColor(record),
    })
  }
  return groups
})

// ---------- 专注趋势 ----------
const trendPeriod = ref<'week' | 'month'>('week')
const trendAnchor = ref(dayjs())
const trendDaily = ref<DailyVO[]>([])

const trendCurrent = computed(() => isCurrentPeriod(trendAnchor.value, trendPeriod.value))
const trendLabel = computed(() => periodLabel(trendAnchor.value, trendPeriod.value))

async function loadTrend() {
  const start = periodStart(trendAnchor.value, trendPeriod.value)
  const end = periodEnd(trendAnchor.value, trendPeriod.value)
  trendDaily.value = await getDaily(start.format('YYYY-MM-DD'), lastDay(start, end).format('YYYY-MM-DD'))
}

const trendStats = computed(() => {
  const days = trendDaily.value.map((day) => ({
    key: day.date,
    minutes: Math.round(day.totalSec / 60),
  }))
  const total = days.reduce((sum, day) => sum + day.minutes, 0)
  return {
    average: days.length ? Math.round(total / days.length) : 0,
    hasData: total > 0,
  }
})

const trendOption = computed<EChartsOption>(() => {
  const days = trendDaily.value.map((day) => ({
    key: day.date,
    minutes: Math.round(day.totalSec / 60),
  }))
  const max = Math.max(60, Math.ceil(Math.max(0, ...days.map((day) => day.minutes)) / 60) * 60)
  return {
    animationDuration: 320,
    aria: {
      enabled: true,
      label: { description: `专注趋势，每日平均 ${fmtMin(trendStats.value.average)}` },
    },
    grid: { left: 46, right: 14, top: 18, bottom: 34 },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'line', lineStyle: { color: '#c7ccd4', type: 'dashed' } },
      backgroundColor: '#202124',
      borderWidth: 0,
      textStyle: { color: '#fff', fontSize: 11 },
      formatter: (params: unknown) => {
        const list = Array.isArray(params) ? params : [params]
        const item = list[0] as { axisValue?: string; value?: number } | undefined
        if (!item) return ''
        const date = dayjs(item.axisValue)
        const label = trendPeriod.value === 'week' ? `周${WEEK_LABELS[date.day()]}` : date.format('M月D日')
        return `${label}<br/>${fmtMin(Number(item.value || 0))}`
      },
    },
    xAxis: {
      type: 'category',
      boundaryGap: false,
      data: days.map((day) => day.key),
      axisLine: { lineStyle: { color: '#ebedf0' } },
      axisTick: { show: false },
      axisLabel: {
        color: '#9aa0a6',
        fontSize: 12,
        interval: 0,
        formatter: (value: string, index: number) => {
          if (trendPeriod.value === 'week') return `周${WEEK_LABELS[dayjs(value).day()]}`
          const date = dayjs(value).date()
          return index === 0 || date % 5 === 0 || index === days.length - 1 ? `${date}日` : ''
        },
      },
    },
    yAxis: {
      type: 'value',
      max,
      splitNumber: 4,
      axisLabel: { color: '#9aa0a6', fontSize: 12, formatter: (value: number) => fmtMin(value) },
      splitLine: { lineStyle: { color: '#edf0f4' } },
    },
    series: [
      {
        type: 'line',
        smooth: true,
        symbol: 'circle',
        symbolSize: 7,
        showSymbol: true,
        data: days.map((day) => day.minutes),
        lineStyle: { color: '#4772FA', width: 2.5 },
        itemStyle: { color: '#fff', borderColor: '#4772FA', borderWidth: 2 },
        areaStyle: {
          color: {
            type: 'linear',
            x: 0,
            y: 0,
            x2: 0,
            y2: 1,
            colorStops: [
              { offset: 0, color: 'rgba(71, 114, 250, 0.30)' },
              { offset: 1, color: 'rgba(71, 114, 250, 0)' },
            ],
          },
        },
        emphasis: { focus: 'series' },
      },
    ],
  }
})

// ---------- 专注时间线 ----------
const timelineAnchor = ref(dayjs())
const timelineRecords = ref<SessionVO[]>([])

const timelineCurrent = computed(() => isCurrentPeriod(timelineAnchor.value, 'week'))
const timelineLabel = computed(() => periodLabel(timelineAnchor.value, 'week'))

async function loadTimeline() {
  const start = periodStart(timelineAnchor.value, 'week')
  timelineRecords.value = await listSessions({
    from: start.format('YYYY-MM-DD'),
    to: lastDay(start, start.add(7, 'day')).format('YYYY-MM-DD'),
    limit: 500,
  })
}

const timelineDays = computed(() => {
  const start = periodStart(timelineAnchor.value, 'week')
  return Array.from({ length: 7 }, (_, index) => {
    const date = start.add(index, 'day')
    return {
      key: date.format('YYYY-MM-DD'),
      label: WEEK_LABELS[date.day()],
    }
  })
})

const timelineEventCount = computed(() => timelineRecords.value.length)

const timelineOption = computed<EChartsOption>(() => {
  const days = timelineDays.value
  const data = timelineRecords.value
    .map((record) => {
      const dayIndex = days.findIndex((day) => day.key === record.sessionDate)
      if (dayIndex < 0) return null
      const started = dayjs(record.startedAt)
      const startMinutes = started.hour() * 60 + started.minute() + started.second() / 60
      const minutes = Math.max(Math.min(record.durationSec / 60, 1440 - startMinutes), 1)
      return {
        name: record.taskTitle || '未关联任务',
        value: [dayIndex, startMinutes / 60, minutes / 60],
        itemStyle: { color: record.status === 'aborted' ? TIMELINE_ABORTED : TIMELINE_COMPLETED },
        record,
      }
    })
    .filter((item): item is NonNullable<typeof item> => item !== null)
  return {
    animationDuration: 260,
    aria: {
      enabled: true,
      label: { description: `专注时间线，${timelineLabel.value}，共 ${data.length} 次专注` },
    },
    grid: { left: 42, right: 10, top: 12, bottom: 30 },
    tooltip: {
      trigger: 'item',
      backgroundColor: '#202124',
      borderWidth: 0,
      textStyle: { color: '#fff', fontSize: 11 },
      formatter: (params: unknown) => {
        const item = params as { data?: { record?: SessionVO } }
        const record = item.data?.record
        if (!record) return ''
        return `${record.taskTitle || '未关联任务'}<br/>${dayjs(record.startedAt).format('HH:mm')} · ${fmtMin(record.durationSec / 60)}`
      },
    },
    xAxis: {
      type: 'category',
      data: days.map((day) => `周${day.label}`),
      axisLine: { lineStyle: { color: '#ebedf0' } },
      axisTick: { show: false },
      splitLine: { show: false },
      axisLabel: { color: '#9aa0a6', fontSize: 12 },
    },
    yAxis: {
      type: 'value',
      min: 0,
      max: 24,
      inverse: true,
      interval: 4,
      axisLabel: { color: '#9aa0a6', fontSize: 10, formatter: (value: number) => `${pad(value)}:00` },
      axisLine: { show: false },
      axisTick: { show: false },
      splitLine: { lineStyle: { color: '#edf0f4', type: 'dashed' } },
    },
    series: [
      {
        type: 'custom',
        tooltip: {
          trigger: 'item',
          backgroundColor: '#202124',
          borderWidth: 0,
          textStyle: { color: '#fff', fontSize: 11 },
          formatter: (params: unknown) => {
            const item = params as { data?: { record?: SessionVO } }
            const record = item.data?.record
            if (!record) return ''
            return `${record.taskTitle || '未关联任务'}<br/>${dayjs(record.startedAt).format('HH:mm')} · ${fmtMin(record.durationSec / 60)}`
          },
        },
        renderItem: (params: any, api: any) => {
          const dayIndex = Number(api.value(0))
          const startHour = Number(api.value(1))
          const duration = Number(api.value(2))
          const start = api.coord([dayIndex, startHour])
          const end = api.coord([dayIndex, startHour + duration])
          const bandWidth = api.size([1, 0])[0]
          const width = Math.max(bandWidth * 0.9, 4)
          const height = Math.max(end[1] - start[1], 4)
          return {
            type: 'rect',
            shape: {
              x: start[0] - width / 2,
              y: start[1],
              width,
              height,
            },
            style: {
              fill: params.data?.itemStyle?.color || TIMELINE_COMPLETED,
            },
          }
        },
        data,
        encode: { x: 0, y: [1, 2], tooltip: [1, 2] },
      },
    ],
  }
})

// ---------- 最佳专注时间 ----------
const bestAnchor = ref(dayjs())
const bestRecords = ref<SessionVO[]>([])

const bestCurrent = computed(() => isCurrentPeriod(bestAnchor.value, 'month'))
const bestLabel = computed(() => periodLabel(bestAnchor.value, 'month'))

async function loadBest() {
  const start = periodStart(bestAnchor.value, 'month')
  const end = periodEnd(bestAnchor.value, 'month')
  bestRecords.value = await listSessions({
    from: start.format('YYYY-MM-DD'),
    to: lastDay(start, end).format('YYYY-MM-DD'),
    limit: 500,
  })
}

const bestTotals = computed(() => {
  const totals = Array.from({ length: 24 }, () => 0)
  for (const record of bestRecords.value) {
    const hour = dayjs(record.startedAt).hour()
    totals[hour] += Math.round(record.durationSec / 60)
  }
  return totals
})

const bestStats = computed(() => ({
  hasData: bestTotals.value.some((value) => value > 0),
}))

const bestOption = computed<EChartsOption>(() => {
  const totals = bestTotals.value
  const max = Math.max(60, Math.ceil(Math.max(0, ...totals) / 60) * 60)
  return {
    animationDuration: 320,
    aria: {
      enabled: true,
      label: { description: `最佳专注时间，${bestLabel.value}` },
    },
    grid: { left: 42, right: 10, top: 16, bottom: 32 },
    tooltip: {
      trigger: 'axis',
      axisPointer: { type: 'shadow' },
      backgroundColor: '#202124',
      borderWidth: 0,
      textStyle: { color: '#fff', fontSize: 11 },
      formatter: (params: unknown) => {
        const list = Array.isArray(params) ? params : [params]
        const item = list[0] as { axisValue?: string; value?: number } | undefined
        if (!item) return ''
        return `${item.axisValue}<br/>${fmtMin(Number(item.value || 0))}`
      },
    },
    xAxis: {
      type: 'category',
      data: Array.from({ length: 24 }, (_, hour) => `${pad(hour)}:00`),
      axisLine: { lineStyle: { color: '#ebedf0' } },
      axisTick: { show: false },
      axisLabel: {
        color: '#9aa0a6',
        fontSize: 12,
        interval: 2,
      },
    },
    yAxis: {
      type: 'value',
      max,
      splitNumber: 4,
      axisLabel: { color: '#9aa0a6', fontSize: 12, formatter: (value: number) => fmtMin(value) },
      splitLine: { lineStyle: { color: '#edf0f4' } },
    },
    series: [
      {
        type: 'bar',
        data: totals,
        barWidth: '56%',
        showBackground: true,
        backgroundStyle: { color: '#f1f3f6', borderRadius: [2, 2, 0, 0] },
        itemStyle: { color: '#4772FA', borderRadius: [2, 2, 0, 0] },
        emphasis: { itemStyle: { color: '#2f5fe0' } },
      },
    ],
  }
})

// ---------- 年度热力图 ----------
const heatYear = ref(dayjs().year())
const heatDaily = ref<DailyVO[]>([])

async function loadHeat() {
  heatDaily.value = await getDaily(`${heatYear.value}-01-01`, `${heatYear.value}-12-31`)
}

const heatTotals = computed(() => {
  const totals = new Map<string, number>()
  for (const day of heatDaily.value) totals.set(day.date, Math.round(day.totalSec / 60))
  return totals
})

const heatTotalMinutes = computed(() =>
  Math.round(heatDaily.value.reduce((sum, day) => sum + day.totalSec, 0) / 60),
)

const heatData = computed(() => {
  const year = heatYear.value
  const first = dayjs(`${year}-01-01`)
  const last = dayjs(`${year}-12-31`)
  const days = last.diff(first, 'day') + 1
  return Array.from({ length: days }, (_, index) => {
    const date = first.add(index, 'day').format('YYYY-MM-DD')
    return [date, heatTotals.value.get(date) || 0]
  })
})

const heatOption = computed<EChartsOption>(() => ({
  animationDuration: 260,
  aria: {
    enabled: true,
    label: { description: `${heatYear.value} 年专注热力图，共 ${fmtMin(heatTotalMinutes.value)}` },
  },
  tooltip: {
    backgroundColor: '#202124',
    borderWidth: 0,
    textStyle: { color: '#fff', fontSize: 11 },
    formatter: (params: unknown) => {
      const item = params as { value?: [string, number] }
      const [date, minutes] = item.value || ['', 0]
      return `${dayjs(date).format('M月D日')} · ${fmtMin(minutes)}`
    },
  },
  visualMap: {
    show: false,
    type: 'piecewise',
    pieces: [
      { min: 301, color: '#4772FA' },
      { min: 181, max: 300, color: '#6f92fc' },
      { min: 61, max: 180, color: '#a9beff' },
      { min: 1, max: 60, color: '#dbe5ff' },
      { value: 0, color: '#edf0f5' },
    ],
    outOfRange: { color: '#edf0f5' },
  },
  calendar: {
    top: 28,
    bottom: 6,
    left: 30,
    right: 6,
    range: `${heatYear.value}`,
    firstDay: 1,
    cellSize: ['auto', 10],
    itemStyle: { color: '#edf0f5' },
    yearLabel: { show: false },
    monthLabel: { color: '#9aa0a6', fontSize: 10, nameMap: 'ZH' },
    dayLabel: { color: '#9aa0a6', fontSize: 10, nameMap: 'ZH' },
    splitLine: { show: false },
  },
  series: [
    {
      type: 'heatmap',
      coordinateSystem: 'calendar',
      data: heatData.value,
      itemStyle: { borderWidth: 2, borderColor: '#fff' },
    },
  ],
}))

// ---------- 周期翻页 ----------
function shiftAnchor(anchor: { value: Dayjs }, period: Period, step: number) {
  if (step > 0 && isCurrentPeriod(anchor.value, period)) return
  const date = anchor.value
  if (period === 'month') {
    anchor.value = date.add(step, 'month').startOf('month')
    return
  }
  anchor.value = period === 'week' ? date.add(step * 7, 'day') : date.add(step, 'day')
}

function shiftDetail(step: number) {
  // 自定义范围不参与周期切换
  if (detailPeriod.value === 'custom') return
  shiftAnchor(detailAnchor, detailPeriod.value, step)
}

function shiftTrend(step: number) {
  shiftAnchor(trendAnchor, trendPeriod.value, step)
}

function shiftTimeline(step: number) {
  shiftAnchor(timelineAnchor, 'week', step)
}

function shiftBest(step: number) {
  shiftAnchor(bestAnchor, 'month', step)
}

// ---------- 加载 ----------
async function loadAll() {
  loading.value = true
  loadError.value = ''
  await Promise.all([
    run(loadOverview),
    run(loadMeta),
    run(loadDetail),
    run(loadRecent),
    run(loadTrend),
    run(loadTimeline),
    run(loadBest),
    run(loadHeat),
  ])
  loading.value = false
}

onMounted(loadAll)

watch([detailPeriod, detailAnchor], () => void run(loadDetail))
watch([customFrom, customTo], () => {
  if (detailPeriod.value === 'custom') void run(loadDetail)
})
watch([trendPeriod, trendAnchor], () => void run(loadTrend))
watch(timelineAnchor, () => void run(loadTimeline))
watch(bestAnchor, () => void run(loadBest))
watch(heatYear, () => void run(loadHeat))
</script>

<template>
  <main class="page stats-page">
    <header class="page-head stats-head">
      <div>
        <h1>统计</h1>
        <p class="head-sub">专注时长、节奏与年度积累</p>
      </div>
    </header>

    <div class="page-body stats-body">
      <div v-if="loadError" class="card error-card">
        <p>{{ loadError }}</p>
        <button class="primary-btn" @click="loadAll">重试</button>
      </div>

      <template v-else>
        <section class="card stats-overview">
          <h4>概览</h4>
          <div class="stats-overview-grid">
            <div class="stats-overview-item">
              <strong>{{ overview.todayPomodoro }}</strong>
              <span>今日番茄</span>
              <small :class="hints.count.direction">{{ hints.count.text }}</small>
            </div>
            <div class="stats-overview-item">
              <strong>{{ overview.totalPomodoro }}</strong>
              <span>总番茄</span>
              <small>累计完成的专注次数</small>
            </div>
            <div class="stats-overview-item">
              <strong>{{ fmtMin(overview.todayMinutes) }}</strong>
              <span>今日专注时长</span>
              <small :class="hints.minutes.direction">{{ hints.minutes.text }}</small>
            </div>
            <div class="stats-overview-item">
              <strong>{{ fmtMin(overview.totalMinutes) }}</strong>
              <span>总专注时长</span>
              <small>所有专注记录合计</small>
            </div>
          </div>
        </section>

        <div class="stats-main-grid">
          <section class="card stats-detail">
            <div class="card-head">
              <h4>专注详情</h4>
              <div class="card-controls">
                <select v-model="groupMode" class="control-select" aria-label="分布方式">
                  <option value="list">按清单</option>
                  <option value="task">按任务</option>
                </select>
                <select v-model="detailPeriod" class="control-select" aria-label="详情周期">
                  <option value="day">日</option>
                  <option value="week">周</option>
                  <option value="month">月</option>
                  <option value="custom">自定义</option>
                </select>
                <div v-if="detailPeriod === 'custom'" class="custom-range">
                  <input v-model="customFrom" class="control-date" type="date" aria-label="开始日期" :max="customTo" />
                  <span class="range-sep">至</span>
                  <input v-model="customTo" class="control-date" type="date" aria-label="结束日期" :min="customFrom" />
                </div>
                <div v-else class="period-nav">
                  <button class="icon-btn" title="上一周期" aria-label="上一周期" @click="shiftDetail(-1)">‹</button>
                  <span>{{ detailLabel }}</span>
                  <button class="icon-btn" title="下一周期" aria-label="下一周期" :disabled="detailCurrent" @click="shiftDetail(1)">›</button>
                </div>
              </div>
            </div>
            <div class="detail-content">
              <div class="donut">
                <EChart
                  v-if="detailItems.length"
                  class="donut-chart"
                  :option="donutOption"
                  height="100%"
                  @chart-mouseover="onDonutHover"
                  @chart-mouseout="onDonutLeave"
                />
                <svg v-else class="donut-svg" viewBox="0 0 200 200" aria-hidden="true">
                  <circle cx="100" cy="100" r="83" fill="none" stroke="#edf0f5" stroke-width="26" />
                </svg>
                <div class="donut-hole">
                  <strong>{{ focusedDetailItem ? fmtMin(focusedDetailItem.minutes) : fmtMin(detailTotal) }}</strong>
                  <span>{{ focusedDetailItem ? `${fmtPercent(focusedDetailItem.percent)}%` : '专注时长' }}</span>
                  <em v-if="focusedDetailItem" class="donut-name">{{ focusedDetailItem.name }}</em>
                </div>
              </div>
              <div v-if="detailItems.length" class="stats-distribution">
                <div
                  v-for="item in detailItems"
                  :key="item.key"
                  :class="['stats-dist-row', activeDetailKey === item.key ? 'active' : '']"
                  @click="activeDetailKey = activeDetailKey === item.key ? '' : item.key"
                  @mouseenter="hoveredDetailKey = item.key"
                  @mouseleave="hoveredDetailKey = ''"
                >
                  <div class="stats-dist-head">
                    <span class="stats-dist-name">{{ item.name }}</span>
                    <span>{{ fmtMin(item.minutes) }} · {{ fmtPercent(item.percent) }}%</span>
                  </div>
                  <div class="dist-track">
                    <div class="dist-fill" :style="{ width: `${item.barPercent}%`, background: item.color }"></div>
                  </div>
                </div>
              </div>
              <p v-else class="empty">{{ detailLoading ? '加载中…' : '当前周期没有专注记录' }}</p>
            </div>

            <!-- 分类联动：所选分类下的原始记录，点击可编辑 -->
            <div v-if="activeDetailKey" class="detail-records">
              <div class="detail-records-head">
                <strong>{{ focusedDetailItem?.name || '所选分类' }} · {{ activeRecords.length }} 条</strong>
                <span class="subtle">点击记录可编辑</span>
              </div>
              <div
                v-for="record in activeRecords"
                :key="record.id"
                class="detail-record"
                role="button"
                tabindex="0"
                @click="openDetailRecord(record)"
                @keyup.enter="openDetailRecord(record)"
              >
                <span class="detail-record-time">
                  {{ dayjs(record.startedAt).format('M月D日 HH:mm') }} · {{ fmtMin(record.durationSec / 60) }}
                </span>
                <span class="detail-record-title">{{ record.taskTitle || '未关联任务' }}</span>
                <span class="detail-record-edit">编辑</span>
              </div>
              <p v-if="!activeRecords.length" class="empty">该分类暂无记录</p>
            </div>
          </section>

          <section class="card stats-records">
            <div class="card-head">
              <h4>专注记录</h4>
              <span class="subtle">最近 {{ recentRecords.length }} 条</span>
            </div>
            <div v-if="recordGroups.length" class="record-groups stats-record-scroll">
              <section v-for="group in recordGroups" :key="group.key" class="record-group">
                <h5>{{ group.label }}</h5>
                <div v-for="item in group.items" :key="item.record.id" class="record-item">
                  <span class="record-rail">
                    <span class="record-dot" :style="{ background: item.color }"></span>
                  </span>
                  <div class="record-content">
                    <div class="record-line">
                      <span class="record-time">{{ item.range }}</span>
                      <span class="record-duration">{{ fmtMin(item.record.durationSec / 60) }}</span>
                    </div>
                    <div class="record-title">{{ item.record.taskTitle || '未关联任务' }}</div>
                    <div v-if="item.record.note" class="record-note">{{ item.record.note }}</div>
                  </div>
                </div>
              </section>
            </div>
            <p v-else class="empty">{{ loading ? '加载中…' : '暂无专注记录' }}</p>
          </section>
        </div>

        <div class="stats-two-col">
          <section class="card chart-card">
            <div class="card-head">
              <h4>专注趋势</h4>
              <div class="card-controls">
                <select v-model="trendPeriod" class="control-select" aria-label="趋势周期">
                  <option value="week">周</option>
                  <option value="month">月</option>
                </select>
                <div class="period-nav">
                  <button class="icon-btn" title="上一周期" aria-label="上一周期" @click="shiftTrend(-1)">‹</button>
                  <span>{{ trendLabel }}</span>
                  <button class="icon-btn" title="下一周期" aria-label="下一周期" :disabled="trendCurrent" @click="shiftTrend(1)">›</button>
                </div>
              </div>
            </div>
            <p class="chart-sub">每日平均：<strong>{{ fmtMin(trendStats.average) }}</strong></p>
            <EChart v-if="trendStats.hasData" :option="trendOption" height="230px" />
            <p v-else class="empty chart-empty">暂无数据</p>
          </section>

          <section class="card chart-card">
            <div class="card-head">
              <h4>专注时间线</h4>
              <div class="period-nav">
                <button class="icon-btn" title="上一周" aria-label="上一周" @click="shiftTimeline(-1)">‹</button>
                <span>{{ timelineLabel }}</span>
                <button class="icon-btn" title="下一周" aria-label="下一周" :disabled="timelineCurrent" @click="shiftTimeline(1)">›</button>
              </div>
            </div>
            <EChart v-if="timelineEventCount" :option="timelineOption" height="230px" />
            <p v-else class="empty chart-empty">暂无数据</p>
          </section>
        </div>

        <div class="stats-two-col">
          <section class="card chart-card">
            <div class="card-head">
              <h4>最佳专注时间</h4>
              <div class="period-nav">
                <button class="icon-btn" title="上一月" aria-label="上一月" @click="shiftBest(-1)">‹</button>
                <span>{{ bestLabel }}</span>
                <button class="icon-btn" title="下一月" aria-label="下一月" :disabled="bestCurrent" @click="shiftBest(1)">›</button>
              </div>
            </div>
            <EChart v-if="bestStats.hasData" :option="bestOption" height="230px" />
            <p v-else class="empty chart-empty">暂无数据</p>
          </section>

          <section class="card chart-card heatmap-card">
            <div class="card-head">
              <h4>年度热力图</h4>
              <div class="period-nav">
                <button class="icon-btn" title="上一年" aria-label="上一年" @click="heatYear--">‹</button>
                <span>{{ heatYear }}</span>
                <button
                  class="icon-btn"
                  title="下一年"
                  aria-label="下一年"
                  :disabled="heatYear >= dayjs().year()"
                  @click="heatYear++"
                >›</button>
              </div>
            </div>
            <div class="heatmap-scroll">
              <EChart :option="heatOption" height="190px" />
              <div class="heatmap-legend">
                <span><i class="heat-cell level-0"></i>0m</span>
                <span><i class="heat-cell level-1"></i>0-1h</span>
                <span><i class="heat-cell level-2"></i>1-3h</span>
                <span><i class="heat-cell level-3"></i>3-5h</span>
                <span><i class="heat-cell level-4"></i>&gt;5h</span>
              </div>
            </div>
          </section>
        </div>
      </template>
    </div>

    <SessionEditDialog
      :open="editorOpen"
      :session="editingSession"
      @close="closeDetailEditor"
      @saved="onDetailRecordSaved"
    />
  </main>
</template>

<style scoped>
.stats-page {
  min-height: 100%;
  background: var(--bg-soft);
}

.stats-head {
  align-items: center;
  padding-bottom: 18px;
  background: #fff;
  border-bottom: 1px solid var(--line);
}

.stats-body {
  gap: 16px;
  padding: 16px 24px 32px;
  background: var(--bg-soft);
}

.stats-body > * {
  flex-shrink: 0;
}

.card h4 {
  margin: 0;
  font-size: 13px;
  font-weight: 600;
}

.stats-overview {
  padding: 18px;
}

.stats-overview h4 {
  margin-bottom: 14px;
}

.stats-overview-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
}

.stats-overview-item {
  min-width: 0;
  padding: 7px 24px;
  border-left: 1px solid var(--line);
}

.stats-overview-item:first-child {
  padding-left: 0;
  border-left: 0;
}

.stats-overview-item strong,
.stats-overview-item span,
.stats-overview-item small {
  display: block;
}

.stats-overview-item strong {
  margin-bottom: 7px;
  font-size: 27px;
  font-weight: 650;
  line-height: 1.1;
  letter-spacing: -0.025em;
  font-variant-numeric: tabular-nums;
}

.stats-overview-item span {
  margin-bottom: 6px;
  font-size: 12px;
  color: var(--ink-2);
}

.stats-overview-item small {
  overflow: hidden;
  font-size: 10.5px;
  color: var(--muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.stats-overview-item small.up {
  color: #188977;
}

.stats-overview-item small.down {
  color: var(--danger);
}

.stats-main-grid,
.stats-two-col {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 16px;
}

.stats-main-grid {
  grid-template-columns: minmax(0, 1.55fr) minmax(310px, 0.9fr);
}

.stats-detail,
.stats-records {
  min-height: 356px;
}

.card-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  margin-bottom: 16px;
}

.card-head h4 {
  flex: 0 0 auto;
}

.card-controls {
  display: flex;
  align-items: center;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: 7px;
}

.control-select {
  min-width: 62px;
  padding: 5px 8px;
  border: 1px solid var(--line);
  border-radius: 7px;
  outline: none;
  background: #fff;
  color: var(--ink-2);
  font-size: 11.5px;
}

.control-select:focus {
  border-color: var(--accent);
}

.period-nav {
  display: flex;
  align-items: center;
  border: 1px solid var(--line);
  border-radius: 7px;
  background: #fff;
}

.period-nav .icon-btn {
  width: 26px;
  height: 26px;
  border-radius: 5px;
  font-size: 15px;
  line-height: 1;
  color: var(--ink-2);
}

.period-nav .icon-btn:disabled {
  opacity: 0.25;
  cursor: not-allowed;
}

.period-nav span {
  min-width: 72px;
  padding: 0 4px;
  font-size: 11.5px;
  color: var(--ink-2);
  text-align: center;
  white-space: nowrap;
  font-variant-numeric: tabular-nums;
}

.detail-content {
  display: grid;
  grid-template-columns: 215px minmax(0, 1fr);
  align-items: center;
  gap: 28px;
  min-height: 270px;
  padding: 8px 12px;
}

.donut {
  position: relative;
  display: grid;
  place-items: center;
  width: 215px;
  height: 215px;
}

.donut-svg {
  display: block;
  width: 100%;
  height: 100%;
}

.donut-chart {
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
  gap: 5px;
  pointer-events: none;
}

.donut-hole strong {
  font-size: 20px;
  font-weight: 650;
  letter-spacing: -0.02em;
}

.donut-hole span {
  font-size: 10.5px;
  color: var(--muted);
}

.donut-name {
  max-width: 120px;
  overflow: hidden;
  color: var(--muted);
  font-size: 10.5px;
  font-style: normal;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.custom-range {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}

.control-date {
  padding: 3px 6px;
  border: 1px solid var(--line);
  border-radius: 6px;
  background: #fff;
  color: var(--ink-2);
  font-size: 11.5px;
}

.range-sep {
  color: var(--muted);
  font-size: 11px;
}

.detail-records {
  max-height: 210px;
  margin-top: 12px;
  padding-top: 10px;
  border-top: 1px solid var(--line);
  overflow-y: auto;
}

.detail-records-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  margin-bottom: 6px;
  font-size: 12.5px;
}

.detail-records-head strong {
  color: var(--ink);
  font-weight: 600;
}

.detail-record {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 6px 8px;
  border-radius: 8px;
  color: var(--ink-2);
  font-size: 12px;
  cursor: pointer;
}

.detail-record:hover {
  background: var(--accent-soft);
}

.detail-record-time {
  flex: 0 0 auto;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.detail-record-title {
  flex: 1;
  min-width: 0;
  overflow: hidden;
  color: var(--ink);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.detail-record-edit {
  flex: 0 0 auto;
  color: var(--accent);
  font-size: 11.5px;
}

.stats-distribution {
  display: flex;
  flex-direction: column;
  gap: 16px;
  max-height: 250px;
  padding-right: 4px;
  overflow: auto;
}

.stats-dist-row {
  cursor: pointer;
}

.stats-dist-row.active .stats-dist-name {
  color: var(--accent);
  font-weight: 600;
}

.stats-dist-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin-bottom: 7px;
  font-size: 11.5px;
  color: var(--ink-2);
}

.stats-dist-head > span:last-child {
  flex: 0 0 auto;
  font-size: 10.5px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
}

.stats-dist-name {
  display: flex;
  align-items: center;
  gap: 7px;
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.dist-track {
  height: 8px;
  border-radius: 999px;
  background: var(--bg-soft);
  overflow: hidden;
}

.dist-fill {
  height: 100%;
  border-radius: 999px;
}

.stats-records {
  padding-right: 12px;
}

.stats-record-scroll {
  max-height: 256px;
  padding-right: 6px;
  overflow: auto;
  -webkit-mask-image: linear-gradient(to bottom, transparent 0, #000 10px, #000 calc(100% - 12px), transparent 100%);
  mask-image: linear-gradient(to bottom, transparent 0, #000 10px, #000 calc(100% - 12px), transparent 100%);
}

.record-groups {
  display: flex;
  flex-direction: column;
  gap: 14px;
}

.record-group h5 {
  margin: 0 0 2px 22px;
  font-size: 11px;
  font-weight: 500;
  color: var(--muted);
}

.record-item {
  display: grid;
  grid-template-columns: 14px minmax(0, 1fr);
  gap: 8px;
  align-items: start;
  padding: 7px 0;
}

.record-rail {
  position: relative;
  align-self: stretch;
  display: flex;
  justify-content: center;
  padding-top: 6px;
}

.record-rail::after {
  content: '';
  position: absolute;
  top: 17px;
  bottom: -15px;
  width: 2px;
  background: var(--line);
}

.record-item:last-child .record-rail::after {
  display: none;
}

.record-dot {
  position: relative;
  z-index: 1;
  width: 8px;
  height: 8px;
  flex: 0 0 8px;
  border: 2px solid #fff;
  border-radius: 50%;
  box-shadow: 0 0 0 1px var(--line);
}

.record-content {
  min-width: 0;
}

.record-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  min-height: 20px;
}

.record-time {
  font-size: 12px;
  color: var(--muted);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}

.record-duration {
  font-size: 12px;
  font-weight: 600;
  color: var(--ink-2);
  white-space: nowrap;
}

.record-title {
  margin-top: 2px;
  overflow: hidden;
  color: var(--ink);
  font-size: 14px;
  line-height: 1.5;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.record-note {
  margin-top: 3px;
  overflow: hidden;
  font-size: 11px;
  color: var(--muted);
  text-overflow: ellipsis;
  white-space: nowrap;
}

.chart-card {
  min-width: 0;
  overflow: hidden;
}

.chart-sub {
  margin: -5px 0 7px;
  font-size: 11px;
  color: var(--muted);
}

.chart-sub strong {
  color: var(--accent);
  font-weight: 600;
}

.chart-empty {
  padding: 36px 0;
}

.heatmap-scroll {
  padding: 12px 2px 4px;
  overflow-x: auto;
}

.heatmap-scroll :deep(.echart) {
  min-width: 528px;
}

.heat-cell {
  display: block;
  width: 100%;
  height: 8px;
  border-radius: 0;
  background: #edf0f5;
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

.heatmap-legend {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
  margin-top: 20px;
  color: var(--muted);
  font-size: 10px;
}

.heatmap-legend span {
  display: inline-flex;
  align-items: center;
  gap: 5px;
}

.heatmap-legend .heat-cell {
  width: 8px;
  flex: 0 0 8px;
}

.error-card {
  text-align: center;
}

.error-card .primary-btn {
  margin-top: 12px;
}

@media (max-width: 1180px) {
  .stats-main-grid {
    grid-template-columns: 1fr;
  }

  .stats-record-scroll {
    max-height: 330px;
  }
}

@media (max-width: 1024px) {
  .stats-two-col {
    grid-template-columns: 1fr;
  }
}

@media (max-width: 900px) {
  .stats-overview-item {
    padding-right: 14px;
    padding-left: 14px;
  }

  .detail-content {
    grid-template-columns: 160px minmax(0, 1fr);
    gap: 18px;
  }

  .donut {
    width: 160px;
    height: 160px;
  }
}

@media (max-width: 720px) {
  .stats-body {
    padding: 14px 14px 20px;
  }

  .stats-overview-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    row-gap: 20px;
  }

  .stats-overview-item:nth-child(3) {
    padding-left: 0;
    border-left: 0;
  }

  .stats-overview-item:nth-child(n + 3) {
    padding-top: 16px;
    border-top: 1px solid var(--line);
  }

  .detail-content {
    grid-template-columns: 140px minmax(0, 1fr);
    padding-right: 0;
    padding-left: 0;
  }

  .donut {
    width: 140px;
    height: 140px;
  }

  .donut-hole {
    inset: 0;
  }

  .donut-hole strong {
    font-size: 17px;
  }
}

@media (max-width: 520px) {
  .card {
    padding: 14px;
  }

  .card-head {
    flex-direction: column;
    align-items: stretch;
  }

  .card-controls {
    justify-content: flex-start;
  }

  .stats-records .card-head {
    flex-direction: row;
    align-items: center;
  }

  .detail-content {
    grid-template-columns: 1fr;
    justify-items: center;
  }

  .stats-distribution {
    width: 100%;
  }

  .stats-overview-item strong {
    font-size: 23px;
  }

  .stats-overview-item {
    padding-right: 8px;
    padding-left: 12px;
  }

  .record-time {
    font-size: 10.5px;
  }
}
</style>
