/** 日历：年/月/周/日程/多日/多周视图 + 日程增删改 + 批量操作 + 订阅导出 */
<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import dayjs from 'dayjs'
import CalendarEventEditor from '../../components/CalendarEventEditor.vue'
import CalendarFilterSheet from '../../components/CalendarFilterSheet.vue'
import CalendarSubscriptionSheet from '../../components/CalendarSubscriptionSheet.vue'
import CalendarTimeGrid from '../../components/CalendarTimeGrid.vue'
import CalendarYearView from '../../components/CalendarYearView.vue'
import SessionEditor from '../../components/SessionEditor.vue'
import { getSession } from '../../api/session'
import type { SessionVo } from '../../api/types'
import {
  CALENDAR_KIND_LABELS,
  calendarEventKey,
  type CalendarEvent,
  type CalendarView,
} from '../../api/calendar'
import { useCalendarStore } from '../../stores/calendar'
import { dateStr } from '../../utils/time'

const store = useCalendarStore()

const views: { value: CalendarView; label: string }[] = [
  { value: 'year', label: '年' },
  { value: 'month', label: '月' },
  { value: 'week', label: '周' },
  { value: 'agenda', label: '日程' },
  { value: 'multi-day', label: '多日' },
  { value: 'multi-week', label: '多周' },
]

const editorOpen = ref(false)
const editingEvent = ref<CalendarEvent | null>(null)
const editorDate = ref(dateStr())
const selectedDate = ref(dateStr())
const filterOpen = ref(false)
const subscriptionOpen = ref(false)
const batchMoveId = ref<number | null>(null)
const batchDate = ref(dateStr())

const activeLists = computed(() => store.lists.filter((list) => !list.archived))
const batchMoveIndex = computed(() => {
  const index = activeLists.value.findIndex((list) => list.id === batchMoveId.value)
  return index < 0 ? 0 : index
})

const periodTitle = computed(() => {
  const range = store.range
  const last = range.end.subtract(1, 'day')
  if (store.view === 'year') return dayjs(store.anchor).format('YYYY年')
  if (store.view === 'month') return dayjs(store.anchor).format('YYYY年M月')
  if (store.view === 'agenda') return `${range.start.format('M月D日')} 起 30 天`
  if (store.view === 'multi-day') return `${range.start.format('M月D日')} – ${last.format('M月D日')}`
  return `${range.start.format('M月D日')} – ${last.format('M月D日')}`
})

const infoMap = computed(() => new Map(store.dayInfo.map((info) => [info.date, info])))

const subtitle = computed(() => {
  const info = infoMap.value.get(store.anchor)
  if (!info) return '安排任务、习惯、纪念日与课程'
  const parts: string[] = []
  if (store.settings.showLunar && info.lunar) parts.push(info.lunar)
  if (store.settings.showHolidays && info.holiday) parts.push(info.holiday)
  if (store.settings.showHolidays && info.lunarFestivals?.length) parts.push(info.lunarFestivals.join('、'))
  return parts.length ? parts.join(' · ') : '安排任务、习惯、纪念日与课程'
})

const weekdayNames = computed(() => {
  const names = ['日', '一', '二', '三', '四', '五', '六']
  return Array.from({ length: 7 }, (_, index) => names[(store.settings.weekStart + index) % 7])
})

const gridDays = computed(() => store.range.days || 42)
const showDayPanel = computed(() => store.view === 'month' || store.view === 'multi-week')

const monthCells = computed(() => {
  const start = store.range.start
  const anchorMonth = dayjs(store.anchor).month()
  const today = dateStr()
  return Array.from({ length: gridDays.value }, (_, index) => {
    const date = start.add(index, 'day')
    const key = date.format('YYYY-MM-DD')
    const dayStart = date.startOf('day')
    const dayEnd = dayStart.add(1, 'day')
    const events = store.events
      .filter((event) => dayjs(event.startAt).isBefore(dayEnd) && dayjs(event.endAt).isAfter(dayStart))
      .sort((a, b) => Number(b.allDay) - Number(a.allDay) || a.startAt.localeCompare(b.startAt))
    return {
      date: key,
      day: date.date(),
      inMonth: date.month() === anchorMonth,
      isToday: key === today,
      isWeekend: [0, 6].includes(date.day()),
      events,
      info: infoMap.value.get(key),
    }
  })
})

function dayEvents(date: string): CalendarEvent[] {
  const dayStart = dayjs(date).startOf('day')
  const dayEnd = dayStart.add(1, 'day')
  return store.events
    .filter((event) => dayjs(event.startAt).isBefore(dayEnd) && dayjs(event.endAt).isAfter(dayStart))
    .sort((a, b) => Number(b.allDay) - Number(a.allDay) || a.startAt.localeCompare(b.startAt))
}

const selectedEvents = computed(() => (selectedDate.value ? dayEvents(selectedDate.value) : []))

const agendaGroups = computed(() => {
  const map = new Map<string, CalendarEvent[]>()
  for (const event of [...store.events].sort((a, b) => a.startAt.localeCompare(b.startAt))) {
    const date = dayjs(event.startAt).format('YYYY-MM-DD')
    const list = map.get(date) ?? []
    list.push(event)
    map.set(date, list)
  }
  return [...map.entries()].map(([date, events]) => ({ date, events }))
})

const yearIsEmpty = computed(
  () => store.view === 'year' && !store.loading && store.daily.every((day) => day.count === 0),
)

const selected = computed(() => store.selectedEvents)
const canComplete = computed(() => selected.value.length > 0 && selected.value.every(isEditableTask))
const canMove = canComplete
const canDelete = computed(() => selected.value.length > 0 && selected.value.every(isLocalEvent))
const canReschedule = canDelete
const batchReason = computed(() => {
  if (!selected.value.length) return '点击日程进行选择'
  const reasons: string[] = []
  if (selected.value.some((event) => event.kind !== 'task')) reasons.push('完成/移动仅支持任务')
  if (selected.value.some((event) => event.source === 'ics' || event.readOnly)) reasons.push('ICS 订阅只读')
  if (selected.value.some((event) => event.kind === 'focus')) reasons.push('专注记录不参与批量操作')
  return reasons.length ? reasons.join('；') : '改期会保留原开始时刻和时长'
})

function isEditableTask(event: CalendarEvent): boolean {
  return event.kind === 'task' && !!event.taskId && event.source === 'local' && !event.readOnly
}

function isLocalEvent(event: CalendarEvent): boolean {
  return event.source === 'local' && !event.readOnly && event.kind !== 'ics' && event.kind !== 'focus'
}

function secondaryText(date: string): string {
  const info = infoMap.value.get(date)
  if (!info) return ''
  if (store.settings.showHolidays && info.holiday) return info.holiday
  if (store.settings.showHolidays && info.lunarFestivals?.length) return info.lunarFestivals[0]
  return store.settings.showLunar ? info.lunar || '' : ''
}

function dayTypeText(date: string): string {
  const info = infoMap.value.get(date)
  if (!store.settings.showHolidays || !info?.dayType) return ''
  return info.dayType === 'holiday' ? '休' : '班'
}

function dayLabel(date: string): string {
  const day = dayjs(date)
  return `${day.format('M月D日')} 周${'日一二三四五六'[day.day()]}`
}

function dayMeta(date: string): string {
  const info = infoMap.value.get(date)
  if (!info) return ''
  const values: string[] = []
  if (store.settings.showHolidays && info.holiday) values.push(info.holiday)
  if (store.settings.showHolidays && info.lunarFestivals?.length) values.push(...info.lunarFestivals)
  if (store.settings.showLunar && info.lunar) values.push(info.lunar)
  return [...new Set(values)].join(' · ')
}

function timeText(event: CalendarEvent): string {
  if (event.allDay) return '全天'
  const start = dayjs(event.startAt)
  const end = dayjs(event.endAt)
  return start.isSame(end, 'day')
    ? `${start.format('HH:mm')}–${end.format('HH:mm')}`
    : `${start.format('HH:mm')} → ${end.format('M月D日 HH:mm')}`
}

function eventColor(event: CalendarEvent): string {
  return event.color || '#4772fa'
}

function isSelected(event: CalendarEvent): boolean {
  return store.selectedIds.includes(calendarEventKey(event))
}

/** 专注记录：直接在日历中打开记录编辑器 */
const sessionEditorOpen = ref(false)
const editingSession = ref<SessionVo | null>(null)

async function openFocusSession(event: CalendarEvent) {
  const sessionId = event.sessionId ?? event.id
  try {
    editingSession.value = await getSession(sessionId)
    sessionEditorOpen.value = true
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '无法打开专注记录', icon: 'none' })
  }
}

function closeSessionEditor() {
  sessionEditorOpen.value = false
  editingSession.value = null
}

async function onSessionSaved() {
  closeSessionEditor()
  await store.load()
}

function openEvent(event: CalendarEvent) {
  if (event.kind === 'focus') {
    void openFocusSession(event)
    return
  }
  editingEvent.value = event
  editorDate.value = dayjs(event.startAt).format('YYYY-MM-DD')
  editorOpen.value = true
}

function activateEvent(event: CalendarEvent) {
  if (store.selectionMode) store.toggleSelection(event)
  else openEvent(event)
}

function createEvent(date?: string) {
  editingEvent.value = null
  editorDate.value = date || selectedDate.value || store.anchor
  editorOpen.value = true
}

async function onSaved() {
  await store.load()
}

function pickDay(date: string) {
  selectedDate.value = date
}

async function goToday() {
  await store.goToday()
  selectedDate.value = store.anchor
}

async function shift(delta: number) {
  await store.shift(delta)
  selectedDate.value = store.anchor
}

async function changeView(view: CalendarView) {
  if (view !== 'year' && selectedDate.value) store.anchor = selectedDate.value
  await store.changeView(view)
  selectedDate.value = store.anchor
}

async function openMonth(date: string) {
  store.anchor = dayjs(date).format('YYYY-MM-DD')
  selectedDate.value = store.anchor
  await store.changeView('month')
}

function onBatchMove(event: { detail: { value: number | string } }) {
  batchMoveId.value = activeLists.value[Number(event.detail.value)]?.id ?? null
}

async function runComplete() {
  const ok = await store.runBatch('complete')
  if (ok) uni.showToast({ title: '已完成所选任务', icon: 'none' })
}

function confirmBatchDelete() {
  uni.showModal({
    title: '删除选中的日程？',
    content: `将删除 ${selected.value.length} 项选中日程，重复日程会删除整个系列。`,
    confirmColor: '#e05c5c',
    success: async (res) => {
      if (res.confirm) await store.runBatch('delete')
    },
  })
}

async function runMove() {
  if (!batchMoveId.value) {
    uni.showToast({ title: '请选择目标清单', icon: 'none' })
    return
  }
  await store.runBatch('move-list', { listId: batchMoveId.value })
}

async function runReschedule() {
  if (!batchDate.value) return
  await store.runBatch('reschedule', { date: batchDate.value })
}

onShow(async () => {
  if (!store.settingsLoaded) await store.bootstrap()
  else {
    await store.refreshMeta()
    await store.load()
  }
  if (!selectedDate.value) selectedDate.value = dateStr()
})
</script>

<template>
  <view class="page">
    <view class="head">
      <view class="head-main">
        <text class="title">{{ periodTitle }}</text>
        <text class="subtitle">{{ subtitle }}</text>
      </view>
      <view class="add-btn" @tap="createEvent()">+ 新增</view>
    </view>

    <view class="toolbar">
      <view class="nav">
        <text class="tool-btn" @tap="goToday">今天</text>
        <text class="tool-btn icon" @tap="shift(-1)">‹</text>
        <text class="tool-btn icon" @tap="shift(1)">›</text>
      </view>
      <view class="nav">
        <text :class="['tool-btn', filterOpen ? 'active' : '']" @tap="filterOpen = true">筛选</text>
        <text :class="['tool-btn', subscriptionOpen ? 'active' : '']" @tap="subscriptionOpen = true">订阅</text>
        <text :class="['tool-btn', store.selectionMode ? 'active' : '']" @tap="store.toggleSelectionMode()">
          {{ store.selectionMode ? '退出' : '批量' }}
        </text>
      </view>
    </view>

    <view class="seg">
      <text
        v-for="item in views"
        :key="item.value"
        :class="['seg-item', store.view === item.value ? 'active' : '']"
        @tap="changeView(item.value)"
      >{{ item.label }}</text>
    </view>

    <view v-if="store.selectionMode" class="card batch-panel">
      <view class="batch-head">
        <text class="batch-title">已选 {{ selected.length }} 项</text>
        <text class="batch-hint">{{ batchReason }}</text>
        <text v-if="selected.length" class="batch-clear" @tap="store.clearSelection()">清空</text>
      </view>
      <view class="batch-actions">
        <text :class="['batch-btn', !canComplete || store.batchLoading ? 'disabled' : '']" @tap="canComplete && runComplete()">完成任务</text>
        <text :class="['batch-btn danger', !canDelete || store.batchLoading ? 'disabled' : '']" @tap="canDelete && confirmBatchDelete()">删除</text>
      </view>
      <view class="batch-field">
        <picker
          class="batch-picker"
          :range="activeLists.map((list) => list.name)"
          :value="batchMoveIndex"
          :disabled="!canMove || !activeLists.length"
          @change="onBatchMove"
        >
          <view class="batch-picker-value">{{ batchMoveId ? activeLists[batchMoveIndex]?.name : '移动到清单…' }}<text class="arrow">›</text></view>
        </picker>
        <text :class="['batch-btn', !canMove || !batchMoveId || store.batchLoading ? 'disabled' : '']" @tap="canMove && runMove()">移动</text>
      </view>
      <view class="batch-field">
        <picker class="batch-picker" mode="date" :value="batchDate" :disabled="!canReschedule" @change="batchDate = $event.detail.value">
          <view class="batch-picker-value">{{ batchDate }}<text class="arrow">›</text></view>
        </picker>
        <text :class="['batch-btn', !canReschedule || !batchDate || store.batchLoading ? 'disabled' : '']" @tap="canReschedule && runReschedule()">改期</text>
      </view>
    </view>

    <view v-if="store.actionError" class="notice error-notice" @tap="store.actionError = ''">
      <text>{{ store.actionError }}</text>
      <text class="notice-close">关闭</text>
    </view>
    <view v-if="store.actionMessage" class="notice success-notice">{{ store.actionMessage }}</view>

    <view v-if="store.loadError" class="card error-card">
      <text class="error-text">{{ store.loadError }}</text>
      <text class="retry" @tap="store.bootstrap()">重新加载</text>
    </view>

    <template v-else>
      <view v-if="store.loading" class="loading">正在加载日历…</view>

      <view v-if="store.view === 'year'" class="year-wrap">
        <view v-if="yearIsEmpty" class="card empty">这一年还没有日程，点击日期可回到对应月份</view>
        <CalendarYearView
          :year="dayjs(store.anchor).year()"
          :daily="store.daily"
          :week-start="store.settings.weekStart"
          @select="openMonth"
        />
      </view>

      <view v-else-if="showDayPanel" class="card calendar-card">
        <view class="weekday-row">
          <text v-for="name in weekdayNames" :key="name" class="weekday">周{{ name }}</text>
        </view>
        <view class="month-grid">
          <view
            v-for="cell in monthCells"
            :key="cell.date"
            :class="[
              'day-cell',
              !cell.inMonth ? 'out-month' : '',
              cell.isToday ? 'today' : '',
              selectedDate === cell.date ? 'selected' : '',
            ]"
            @tap="pickDay(cell.date)"
          >
            <view class="cell-head">
              <text :class="['day-number', cell.isWeekend ? 'weekend' : '']">{{ cell.day }}</text>
              <text v-if="dayTypeText(cell.date)" :class="['day-type', cell.info?.dayType]">
                {{ dayTypeText(cell.date) }}
              </text>
            </view>
            <text class="cell-meta">{{ secondaryText(cell.date) }}</text>
            <view class="cell-events">
              <view
                v-for="event in cell.events.slice(0, 2)"
                :key="calendarEventKey(event)"
                :class="['event-chip', isSelected(event) ? 'selected' : '']"
                :style="{ borderLeftColor: eventColor(event), background: eventColor(event) + '1f' }"
                @tap.stop="activateEvent(event)"
              >
                <text :class="['chip-text', event.completed ? 'done' : '']">{{ event.title }}</text>
              </view>
              <text v-if="cell.events.length > 2" class="more-count">+{{ cell.events.length - 2 }}</text>
            </view>
          </view>
        </view>
      </view>

      <view v-else-if="store.view === 'week' || store.view === 'multi-day'" class="time-wrap">
        <CalendarTimeGrid
          :key="`${store.view}-${store.range.start.format('YYYY-MM-DD')}`"
          :start-date="store.range.start.format('YYYY-MM-DD')"
          :days="store.view === 'week' ? 7 : 3"
          :events="store.events"
          :selection-mode="store.selectionMode"
          :selected-ids="store.selectedIds"
          @open="openEvent"
          @select="store.toggleSelection"
          @create="createEvent"
        />
      </view>

      <view v-else class="agenda-wrap">
        <view v-if="!store.loading && !agendaGroups.length" class="card empty">当前范围暂无安排，点击右上角「+ 新增」</view>
        <template v-else>
          <view v-for="group in agendaGroups" :key="group.date" class="card agenda-day">
            <view class="agenda-head">
              <text class="agenda-date">{{ dayLabel(group.date) }}</text>
              <text v-if="dayMeta(group.date)" class="agenda-meta">{{ dayMeta(group.date) }}</text>
              <text class="agenda-count">{{ group.events.length }} 项</text>
            </view>
            <view
              v-for="event in group.events"
              :key="calendarEventKey(event)"
              class="event-row"
              @tap="activateEvent(event)"
            >
              <text v-if="store.selectionMode" :class="['select-mark', isSelected(event) ? 'on' : '']">
                {{ isSelected(event) ? '✓' : '' }}
              </text>
              <text class="event-time">{{ timeText(event) }}</text>
              <view class="event-main">
                <text :class="['event-title', event.completed ? 'done' : '']">{{ event.title }}</text>
                <text v-if="event.note" class="event-note">{{ event.note }}</text>
              </view>
              <text v-if="event.status === 'aborted'" class="aborted">已中断</text>
              <text class="kind-badge" :style="{ background: eventColor(event) + '1f', color: eventColor(event) }">
                {{ CALENDAR_KIND_LABELS[event.kind] }}
              </text>
            </view>
          </view>
        </template>
      </view>

      <view v-if="showDayPanel" class="card day-panel">
        <view class="panel-head">
          <view class="panel-title-wrap">
            <text class="panel-title">{{ dayLabel(selectedDate) }}</text>
            <text v-if="dayMeta(selectedDate)" class="panel-meta">{{ dayMeta(selectedDate) }}</text>
          </view>
          <text class="panel-add" @tap="createEvent(selectedDate)">+ 新增当天</text>
        </view>
        <view v-if="!selectedEvents.length" class="empty">这一天暂无安排</view>
        <template v-else>
          <view
            v-for="event in selectedEvents"
            :key="calendarEventKey(event)"
            class="event-row"
            @tap="activateEvent(event)"
          >
            <text v-if="store.selectionMode" :class="['select-mark', isSelected(event) ? 'on' : '']">
              {{ isSelected(event) ? '✓' : '' }}
            </text>
            <text class="event-time">{{ timeText(event) }}</text>
            <view class="event-main">
              <text :class="['event-title', event.completed ? 'done' : '']">{{ event.title }}</text>
              <text v-if="event.note" class="event-note">{{ event.note }}</text>
            </view>
            <text v-if="event.status === 'aborted'" class="aborted">已中断</text>
            <text class="kind-badge" :style="{ background: eventColor(event) + '1f', color: eventColor(event) }">
              {{ CALENDAR_KIND_LABELS[event.kind] }}
            </text>
          </view>
        </template>
      </view>
    </template>

    <CalendarEventEditor
      :open="editorOpen"
      :event="editingEvent"
      :initial-date="editorDate"
      :tasks="store.tasks"
      :habits="store.habits"
      @close="editorOpen = false"
      @saved="onSaved"
    />
    <CalendarFilterSheet :open="filterOpen" @close="filterOpen = false" />
    <SessionEditor
      :open="sessionEditorOpen"
      :session="editingSession"
      @close="closeSessionEditor"
      @saved="onSessionSaved"
    />
    <CalendarSubscriptionSheet
      :open="subscriptionOpen"
      @close="subscriptionOpen = false"
      @changed="store.load()"
    />
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  padding: 14px 14px 32px;
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
}

.head-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}

.title {
  font-size: 21px;
  font-weight: 700;
  color: #202124;
}

.subtitle {
  font-size: 12px;
  color: #9aa0a6;
}

.add-btn {
  flex: 0 0 auto;
  padding: 8px 14px;
  border-radius: 10px;
  background: #4772fa;
  color: #ffffff;
  font-size: 13px;
}

.toolbar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 10px;
  background: #ffffff;
  border-radius: 12px;
}

.nav {
  display: flex;
  align-items: center;
  gap: 6px;
}

.tool-btn {
  padding: 6px 10px;
  border-radius: 8px;
  background: #f5f6f8;
  color: #5f6368;
  font-size: 12.5px;
}

.tool-btn.active {
  background: #eef2ff;
  color: #4772fa;
}

.tool-btn.icon {
  width: 30px;
  text-align: center;
  font-size: 17px;
  line-height: 1;
}

.seg {
  display: flex;
  padding: 3px;
  border-radius: 10px;
  background: #ffffff;
}

.seg-item {
  flex: 1;
  padding: 7px 0;
  border-radius: 8px;
  text-align: center;
  color: #5f6368;
  font-size: 12px;
}

.seg-item.active {
  background: #eef2ff;
  color: #4772fa;
  font-weight: 600;
}

.card {
  background: #ffffff;
  border-radius: 14px;
  padding: 12px;
}

.batch-panel {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.batch-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  flex-wrap: wrap;
}

.batch-title {
  font-size: 13px;
  font-weight: 600;
  color: #202124;
}

.batch-hint {
  flex: 1;
  min-width: 0;
  font-size: 11px;
  color: #9aa0a6;
}

.batch-clear {
  font-size: 12px;
  color: #4772fa;
}

.batch-actions {
  display: flex;
  gap: 8px;
}

.batch-btn {
  padding: 7px 14px;
  border-radius: 8px;
  background: #f5f6f8;
  color: #5f6368;
  font-size: 12.5px;
}

.batch-btn.danger {
  color: #e05c5c;
}

.batch-btn.disabled {
  opacity: 0.45;
}

.batch-field {
  display: flex;
  align-items: center;
  gap: 8px;
}

.batch-picker {
  flex: 1;
  min-width: 0;
}

.batch-picker-value {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 36px;
  padding: 0 10px;
  border: 1px solid #ebedf0;
  border-radius: 8px;
  font-size: 12.5px;
  color: #202124;
}

.arrow {
  color: #c4c8ce;
  font-size: 15px;
}

.notice {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 8px;
  padding: 8px 12px;
  border-radius: 10px;
  font-size: 12px;
}

.error-notice {
  background: #fdecec;
  color: #e05c5c;
}

.success-notice {
  background: #eef2ff;
  color: #4772fa;
}

.notice-close {
  font-size: 11px;
  opacity: 0.8;
}

.loading {
  padding: 4px 2px;
  font-size: 11.5px;
  color: #9aa0a6;
}

.error-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.error-text {
  flex: 1;
  font-size: 12.5px;
  color: #e05c5c;
}

.retry {
  font-size: 12.5px;
  color: #4772fa;
}

.year-wrap,
.time-wrap,
.agenda-wrap {
  display: flex;
  flex-direction: column;
  gap: 10px;
}

.calendar-card {
  padding: 10px 8px;
}

.weekday-row {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  padding-bottom: 6px;
  border-bottom: 1px solid #f0f2f5;
}

.weekday {
  text-align: center;
  font-size: 11px;
  color: #9aa0a6;
}

.month-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
}

.day-cell {
  min-height: 84px;
  padding: 4px 3px;
  border-right: 1px solid #f4f6f8;
  border-bottom: 1px solid #f4f6f8;
  overflow: hidden;
}

.day-cell:nth-child(7n) {
  border-right: none;
}

.day-cell.out-month {
  background: #fcfcfd;
}

.out-month .day-number,
.out-month .cell-meta {
  color: #c4c8ce;
}

.day-cell.selected {
  background: #eef2ff;
}

.cell-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 18px;
}

.day-number {
  font-size: 12px;
  font-weight: 600;
  color: #202124;
  padding: 1px 3px;
  border-radius: 4px;
}

.day-number.weekend {
  color: #c0392b;
}

.day-cell.today .day-number {
  background: #4772fa;
  color: #ffffff;
}

.day-type {
  font-size: 8.5px;
  line-height: 1;
  padding: 1px 3px;
  border-radius: 3px;
}

.day-type.holiday {
  background: #fdecec;
  color: #c0392b;
}

.day-type.workday {
  background: #eef2ff;
  color: #3b5bdb;
}

.cell-meta {
  display: block;
  height: 13px;
  line-height: 13px;
  font-size: 9px;
  color: #b0b4ba;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.cell-events {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin-top: 2px;
}

.event-chip {
  border-left: 2px solid #4772fa;
  border-radius: 3px;
  padding: 1px 3px;
  overflow: hidden;
}

.event-chip.selected {
  outline: 1.5px solid #4772fa;
}

.chip-text {
  display: block;
  font-size: 9px;
  line-height: 1.4;
  color: #202124;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.chip-text.done {
  color: #9aa0a6;
  text-decoration: line-through;
}

.more-count {
  font-size: 8.5px;
  color: #9aa0a6;
}

.day-panel {
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.panel-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  padding-bottom: 8px;
  border-bottom: 1px solid #f4f6f8;
}

.panel-title-wrap {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.panel-title {
  font-size: 14.5px;
  font-weight: 600;
  color: #202124;
}

.panel-meta {
  font-size: 11px;
  color: #9aa0a6;
}

.panel-add {
  flex: 0 0 auto;
  font-size: 12.5px;
  color: #4772fa;
}

.empty {
  padding: 18px 0;
  text-align: center;
  font-size: 12.5px;
  color: #9aa0a6;
}

.event-row {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 11px 0;
  border-bottom: 1px solid #f4f6f8;
}

.event-row:last-child {
  border-bottom: none;
}

.select-mark {
  flex: 0 0 17px;
  width: 17px;
  height: 17px;
  border: 1px solid #4772fa;
  border-radius: 4px;
  color: #4772fa;
  font-size: 11px;
  line-height: 15px;
  text-align: center;
}

.select-mark.on {
  background: #4772fa;
  color: #ffffff;
}

.event-time {
  flex: 0 0 78px;
  font-size: 11.5px;
  color: #5f6368;
}

.event-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.event-title {
  font-size: 13.5px;
  color: #202124;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.event-title.done {
  color: #9aa0a6;
  text-decoration: line-through;
}

.event-note {
  font-size: 11px;
  color: #9aa0a6;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.aborted {
  flex: 0 0 auto;
  font-size: 10.5px;
  color: #e05c5c;
}

.kind-badge {
  flex: 0 0 auto;
  padding: 2px 6px;
  border-radius: 999px;
  font-size: 10px;
}

.agenda-day {
  padding: 12px;
}

.agenda-head {
  display: flex;
  align-items: baseline;
  gap: 8px;
  padding-bottom: 8px;
  border-bottom: 1px solid #f4f6f8;
}

.agenda-date {
  font-size: 13.5px;
  font-weight: 600;
  color: #202124;
}

.agenda-meta {
  flex: 1;
  min-width: 0;
  font-size: 10.5px;
  color: #9aa0a6;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.agenda-count {
  margin-left: auto;
  font-size: 11px;
  color: #9aa0a6;
}
</style>