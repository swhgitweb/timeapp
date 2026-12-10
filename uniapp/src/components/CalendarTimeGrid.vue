/** 周 / 多日时间网格：横向滚动的时间轴视图 */
<script setup lang="ts">
import { computed } from 'vue'
import dayjs from 'dayjs'
import { calendarEventKey, type CalendarEvent } from '../api/calendar'
import { dateStr, pad2 } from '../utils/time'

const HOUR_HEIGHT = 48

const props = defineProps<{
  startDate: string
  days: number
  events: CalendarEvent[]
  selectionMode: boolean
  selectedIds: string[]
}>()

const emit = defineEmits<{
  open: [event: CalendarEvent]
  select: [event: CalendarEvent]
  create: [date: string]
}>()

const colWidth = computed(() => (props.days > 3 ? 112 : 150))
const innerWidth = computed(() => 46 + props.days * colWidth.value)
const gridStyle = computed(() => ({
  gridTemplateColumns: `46px repeat(${props.days}, ${colWidth.value}px)`,
}))

const columns = computed(() =>
  Array.from({ length: props.days }, (_, index) => {
    const day = dayjs(props.startDate).add(index, 'day')
    return {
      date: day.format('YYYY-MM-DD'),
      day: day.date(),
      month: day.format('M月'),
      weekday: `周${'日一二三四五六'[day.day()]}`,
    }
  }),
)

const hours = Array.from({ length: 24 }, (_, hour) => hour)
const gridHeight = 24 * HOUR_HEIGHT
const nowTop = (() => {
  const now = new Date()
  return ((now.getHours() * 60 + now.getMinutes()) / 60) * HOUR_HEIGHT
})()

const blocksByDay = computed(() => {
  const map = new Map<string, { event: CalendarEvent; style: Record<string, string>; time: string; continued: boolean }[]>()
  for (const column of columns.value) {
    const dayStart = dayjs(column.date).startOf('day')
    const dayEnd = dayStart.add(1, 'day')
    const blocks: { event: CalendarEvent; style: Record<string, string>; time: string; continued: boolean }[] = []
    for (const event of props.events) {
      if (event.allDay) continue
      const start = dayjs(event.startAt)
      const end = dayjs(event.endAt)
      if (!start.isBefore(dayEnd) || !end.isAfter(dayStart)) continue
      const visibleStart = start.isBefore(dayStart) ? dayStart : start
      const visibleEnd = end.isAfter(dayEnd) ? dayEnd : end
      const top = (visibleStart.diff(dayStart, 'minute') / 60) * HOUR_HEIGHT
      const height = Math.max(20, (visibleEnd.diff(visibleStart, 'minute') / 60) * HOUR_HEIGHT)
      const startLabel = start.isBefore(dayStart) ? '00:00' : start.format('HH:mm')
      const endLabel = end.isAfter(dayEnd) ? '24:00' : end.format('HH:mm')
      const color = event.color || '#4772fa'
      blocks.push({
        event,
        continued: start.isBefore(dayStart),
        time: `${startLabel}-${endLabel}`,
        style: {
          top: `${top}px`,
          height: `${height}px`,
          borderLeftColor: color,
          background: `${color}20`,
        },
      })
    }
    map.set(column.date, blocks.sort((a, b) => a.event.startAt.localeCompare(b.event.startAt)))
  }
  return map
})

function allDayEvents(date: string): CalendarEvent[] {
  const start = dayjs(date).startOf('day')
  const end = start.add(1, 'day')
  return props.events.filter(
    (event) => event.allDay && dayjs(event.startAt).isBefore(end) && dayjs(event.endAt).isAfter(start),
  )
}

function isSelected(event: CalendarEvent): boolean {
  return props.selectedIds.includes(calendarEventKey(event))
}

function activate(event: CalendarEvent) {
  emit(props.selectionMode ? 'select' : 'open', event)
}

function isToday(date: string): boolean {
  return dateStr() === date
}
</script>

<template>
  <scroll-view scroll-x class="time-scroll" :show-scrollbar="false">
    <view class="time-inner" :style="{ width: innerWidth + 'px' }">
      <view class="time-head" :style="gridStyle">
        <view class="axis-head"></view>
        <view
          v-for="column in columns"
          :key="column.date"
          :class="['day-head', isToday(column.date) ? 'today' : '']"
          @tap="emit('create', column.date)"
        >
          <text class="head-week">{{ column.weekday }}</text>
          <text class="head-date">{{ column.month }}{{ column.day }}日</text>
        </view>
      </view>

      <view class="all-day-row" :style="gridStyle">
        <text class="all-day-label">全天</text>
        <view v-for="column in columns" :key="column.date" class="all-day-cell">
          <view
            v-for="event in allDayEvents(column.date)"
            :key="calendarEventKey(event)"
            :class="['all-day-event', isSelected(event) ? 'selected' : '']"
            :style="{ borderLeftColor: event.color || '#4772fa', background: (event.color || '#4772fa') + '20' }"
            @tap="activate(event)"
          >
            <text class="all-day-text">{{ event.title }}</text>
          </view>
        </view>
      </view>

      <view class="time-grid" :style="{ ...gridStyle, height: gridHeight + 'px' }">
        <view class="time-axis">
          <text
            v-for="hour in hours"
            :key="hour"
            class="axis-label"
            :style="{ top: hour * HOUR_HEIGHT + 'px' }"
          >{{ pad2(hour) }}:00</text>
        </view>
        <view v-for="column in columns" :key="column.date" class="time-column">
          <view
            v-for="block in blocksByDay.get(column.date)"
            :key="`${calendarEventKey(block.event)}-${column.date}`"
            :class="[
              'time-block',
              Number.parseFloat(block.style.height) < 34 ? 'compact' : '',
              isSelected(block.event) ? 'selected' : '',
              block.event.completed ? 'done' : '',
            ]"
            :style="block.style"
            @tap="activate(block.event)"
          >
            <text class="block-time">{{ block.time }}{{ block.continued ? ' · 续' : '' }}</text>
            <text class="block-title">{{ block.event.title }}</text>
          </view>
          <view v-if="isToday(column.date)" class="now-line" :style="{ top: nowTop + 'px' }"></view>
        </view>
      </view>
    </view>
  </scroll-view>
</template>

<style scoped>
.time-scroll {
  width: 100%;
  background: #ffffff;
  border-radius: 14px;
}

.time-inner {
  padding-bottom: 8px;
}

.time-head,
.all-day-row,
.time-grid {
  display: grid;
}

.time-head {
  position: sticky;
  top: 0;
  z-index: 2;
  background: #ffffff;
  border-bottom: 1px solid #f0f2f5;
}

.axis-head {
  position: sticky;
  left: 0;
  z-index: 3;
  background: #ffffff;
}

.day-head {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  padding: 8px 4px;
}

.head-week {
  font-size: 10.5px;
  color: #9aa0a6;
}

.head-date {
  font-size: 12px;
  font-weight: 600;
  color: #202124;
}

.day-head.today .head-date {
  color: #4772fa;
}

.all-day-row {
  border-bottom: 1px solid #f0f2f5;
}

.all-day-label {
  position: sticky;
  left: 0;
  z-index: 2;
  padding: 8px 0;
  background: #ffffff;
  font-size: 10px;
  color: #9aa0a6;
  text-align: center;
}

.all-day-cell {
  padding: 4px;
  border-left: 1px solid #f4f6f8;
}

.all-day-event {
  margin-bottom: 3px;
  padding: 2px 5px;
  border-left: 2px solid #4772fa;
  border-radius: 4px;
}

.all-day-event.selected {
  outline: 1.5px solid #4772fa;
}

.all-day-text {
  font-size: 10px;
  color: #202124;
}

.time-grid {
  position: relative;
}

.time-axis {
  position: sticky;
  left: 0;
  z-index: 2;
  background: #ffffff;
  border-right: 1px solid #f0f2f5;
}

.axis-label {
  position: absolute;
  left: 0;
  width: 44px;
  padding-right: 4px;
  font-size: 9.5px;
  color: #b0b4ba;
  text-align: right;
  transform: translateY(-6px);
}

.time-column {
  position: relative;
  border-left: 1px solid #f4f6f8;
  background-image: repeating-linear-gradient(
    to bottom,
    #f7f8fa 0,
    #f7f8fa 1px,
    transparent 1px,
    transparent 48px
  );
}

.time-block {
  position: absolute;
  left: 3px;
  right: 3px;
  display: flex;
  flex-direction: column;
  gap: 1px;
  padding: 3px 5px;
  border-left: 2px solid #4772fa;
  border-radius: 5px;
  overflow: hidden;
}

.time-block.selected {
  outline: 1.5px solid #4772fa;
}

.block-time {
  font-size: 8.5px;
  color: #5f6368;
  line-height: 1.2;
}

.block-title {
  font-size: 10px;
  color: #202124;
  line-height: 1.3;
  overflow: hidden;
  white-space: nowrap;
  text-overflow: ellipsis;
}

.time-block.compact .block-title {
  font-size: 9px;
}

.time-block.done .block-title {
  color: #9aa0a6;
  text-decoration: line-through;
}

.now-line {
  position: absolute;
  left: 0;
  right: 0;
  z-index: 1;
  height: 1.5px;
  background: #e05c5c;
}
</style>