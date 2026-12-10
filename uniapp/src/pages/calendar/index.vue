/** 日历：月视图 + 议程列表 + 日程增删改 */
<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import dayjs from 'dayjs'
import CalendarEventEditor from '../../components/CalendarEventEditor.vue'
import { CALENDAR_KIND_LABELS, calendarEventKey, type CalendarEvent } from '../../api/calendar'
import { useCalendarStore } from '../../stores/calendar'
import { dateStr } from '../../utils/time'

const store = useCalendarStore()

const editorOpen = ref(false)
const editingEvent = ref<CalendarEvent | null>(null)
const editorDate = ref(dateStr())
const selectedDate = ref(dateStr())

const periodTitle = computed(() => {
  if (store.view === 'year') return dayjs(store.anchor).format('YYYY年')
  if (store.view === 'month') return dayjs(store.anchor).format('YYYY年M月')
  return `${dayjs(store.range.start).format('M月D日')} 起 30 天`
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

const monthCells = computed(() => {
  const start = store.range.start
  const anchorMonth = dayjs(store.anchor).month()
  const today = dateStr()
  return Array.from({ length: 42 }, (_, index) => {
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

const selectedEvents = computed(() => {
  const date = selectedDate.value
  if (!date) return []
  const dayStart = dayjs(date).startOf('day')
  const dayEnd = dayStart.add(1, 'day')
  return store.events
    .filter((event) => dayjs(event.startAt).isBefore(dayEnd) && dayjs(event.endAt).isAfter(dayStart))
    .sort((a, b) => Number(b.allDay) - Number(a.allDay) || a.startAt.localeCompare(b.startAt))
})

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

function openEvent(event: CalendarEvent) {
  if (event.kind === 'focus') {
    uni.showToast({ title: '专注记录请在记录页查看', icon: 'none' })
    uni.switchTab({ url: '/pages/records/index' })
    return
  }
  editingEvent.value = event
  editorDate.value = dayjs(event.startAt).format('YYYY-MM-DD')
  editorOpen.value = true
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

async function changeView(view: 'month' | 'agenda') {
  if (view === 'agenda') store.anchor = selectedDate.value || store.anchor
  await store.changeView(view)
}

onShow(async () => {
  if (!store.settingsLoaded) await store.bootstrap()
  else {
    await store.refreshMeta()
    await store.load()
  }
  if (store.view === 'month') selectedDate.value = selectedDate.value || dateStr()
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
      <view class="seg">
        <text :class="['seg-item', store.view === 'month' ? 'active' : '']" @tap="changeView('month')">月</text>
        <text :class="['seg-item', store.view === 'agenda' ? 'active' : '']" @tap="changeView('agenda')">日程</text>
      </view>
    </view>

    <view v-if="store.loadError" class="card error-card">
      <text class="error-text">{{ store.loadError }}</text>
      <text class="retry" @tap="store.load()">重新加载</text>
    </view>

    <view v-else-if="store.view === 'month'" class="card calendar-card">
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
              class="event-chip"
              :style="{ borderLeftColor: eventColor(event), background: eventColor(event) + '1f' }"
              @tap.stop="openEvent(event)"
            >
              <text :class="['chip-text', event.completed ? 'done' : '']">{{ event.title }}</text>
            </view>
            <text v-if="cell.events.length > 2" class="more-count">+{{ cell.events.length - 2 }}</text>
          </view>
        </view>
      </view>
    </view>

    <view v-if="store.view === 'month'" class="card day-panel">
      <view class="panel-head">
        <view class="panel-title-wrap">
          <text class="panel-title">{{ dayLabel(selectedDate) }}</text>
          <text v-if="dayMeta(selectedDate)" class="panel-meta">{{ dayMeta(selectedDate) }}</text>
        </view>
        <text class="panel-add" @tap="createEvent(selectedDate)">+ 新增当天</text>
      </view>
      <view v-if="store.loading" class="empty">加载中…</view>
      <view v-else-if="!selectedEvents.length" class="empty">这一天暂无安排</view>
      <template v-else>
        <view
          v-for="event in selectedEvents"
          :key="calendarEventKey(event)"
          class="event-row"
          @tap="openEvent(event)"
        >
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

    <view v-if="store.view === 'agenda'" class="agenda-wrap">
      <view v-if="store.loading" class="card empty">加载中…</view>
      <view v-else-if="!agendaGroups.length" class="card empty">未来 30 天暂无安排</view>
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
            @tap="openEvent(event)"
          >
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

    <CalendarEventEditor
      :open="editorOpen"
      :event="editingEvent"
      :initial-date="editorDate"
      :tasks="store.tasks"
      :habits="store.habits"
      @close="editorOpen = false"
      @saved="onSaved"
    />
  </view>
</template>

<style scoped>
.page {
  min-height: 100vh;
  padding: 14px 14px 32px;
  display: flex;
  flex-direction: column;
  gap: 12px;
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
  gap: 10px;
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

.tool-btn.icon {
  width: 30px;
  text-align: center;
  font-size: 17px;
  line-height: 1;
}

.seg {
  display: flex;
  padding: 3px;
  border-radius: 9px;
  background: #f5f6f8;
}

.seg-item {
  padding: 6px 16px;
  border-radius: 7px;
  color: #5f6368;
  font-size: 12.5px;
}

.seg-item.active {
  background: #ffffff;
  color: #4772fa;
  font-weight: 600;
  box-shadow: 0 1px 3px rgba(0, 0, 0, 0.06);
}

.card {
  background: #ffffff;
  border-radius: 14px;
  padding: 12px;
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

.day-cell:nth-last-child(-n + 7) {
  border-bottom: none;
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

.agenda-wrap {
  display: flex;
  flex-direction: column;
  gap: 12px;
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