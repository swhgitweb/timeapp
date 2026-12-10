/** 年度热力图：12 个月迷你网格，按日程数量着色 */
<script setup lang="ts">
import { computed } from 'vue'
import dayjs from 'dayjs'
import type { CalendarDaily } from '../api/calendar'
import { dateStr } from '../utils/time'

const props = defineProps<{
  year: number
  daily: CalendarDaily[]
  weekStart: 0 | 1
}>()

const emit = defineEmits<{ select: [date: string] }>()

const dailyMap = computed(() => new Map(props.daily.map((day) => [day.date, day])))
const maxCount = computed(() => Math.max(0, ...props.daily.map((day) => day.count)))
const weekdays = computed(() => {
  const names = ['日', '一', '二', '三', '四', '五', '六']
  return Array.from({ length: 7 }, (_, index) => names[(props.weekStart + index) % 7])
})
const today = dateStr()

const months = computed(() =>
  Array.from({ length: 12 }, (_, monthIndex) => {
    const first = dayjs(`${props.year}-${String(monthIndex + 1).padStart(2, '0')}-01`)
    const gridStart = first.subtract((first.day() - props.weekStart + 7) % 7, 'day')
    const cells = Array.from({ length: 42 }, (_, index) => {
      const date = gridStart.add(index, 'day')
      const key = date.format('YYYY-MM-DD')
      const day = dailyMap.value.get(key)
      return {
        date: key,
        day: date.date(),
        inMonth: date.month() === monthIndex,
        count: day?.count ?? 0,
        focusSec: day?.focusSec ?? 0,
      }
    })
    const inMonth = cells.filter((cell) => cell.inMonth)
    return {
      month: monthIndex + 1,
      firstDate: first.format('YYYY-MM-DD'),
      cells,
      totalCount: inMonth.reduce((sum, cell) => sum + cell.count, 0),
      totalFocusSec: inMonth.reduce((sum, cell) => sum + cell.focusSec, 0),
    }
  }),
)

function level(count: number): number {
  if (!count) return 0
  if (maxCount.value <= 1) return 2
  const ratio = count / maxCount.value
  return ratio <= 0.25 ? 1 : ratio <= 0.5 ? 2 : ratio <= 0.75 ? 3 : 4
}

function monthSummary(count: number, focusSec: number): string {
  if (!count) return '暂无安排'
  const text = `${count} 项`
  if (!focusSec) return text
  return focusSec >= 3600
    ? `${text} · 专注 ${(focusSec / 3600).toFixed(1)}h`
    : `${text} · 专注 ${Math.round(focusSec / 60)}m`
}
</script>

<template>
  <view class="year-grid">
    <view v-for="month in months" :key="month.month" class="month-card">
      <text class="month-title" @tap="emit('select', month.firstDate)">{{ month.month }}月</text>
      <view class="mini-weekdays">
        <text v-for="(day, index) in weekdays" :key="index" class="mini-weekday">{{ day }}</text>
      </view>
      <view class="mini-grid">
        <template v-for="cell in month.cells" :key="cell.date">
          <view
            v-if="cell.inMonth"
            :class="['heat-day', `lv${level(cell.count)}`, cell.date === today ? 'today' : '']"
            @tap="emit('select', cell.date)"
          >{{ cell.day }}</view>
          <view v-else class="heat-placeholder"></view>
        </template>
      </view>
      <text class="month-foot">{{ monthSummary(month.totalCount, month.totalFocusSec) }}</text>
    </view>
  </view>
</template>

<style scoped>
.year-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}

.month-card {
  padding: 10px;
  background: #ffffff;
  border-radius: 12px;
}

.month-title {
  display: block;
  padding-bottom: 6px;
  font-size: 12.5px;
  font-weight: 600;
  color: #202124;
}

.mini-weekdays,
.mini-grid {
  display: grid;
  grid-template-columns: repeat(7, minmax(0, 1fr));
  gap: 2px;
}

.mini-weekdays {
  margin-bottom: 3px;
}

.mini-weekday {
  font-size: 8.5px;
  color: #b0b4ba;
  text-align: center;
}

.heat-day,
.heat-placeholder {
  height: 18px;
  border-radius: 4px;
}

.heat-day {
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 9px;
  color: #9aa0a6;
  background: #f7f8fa;
}

.heat-day.lv1 {
  background: #e7edff;
  color: #3b5bdb;
}

.heat-day.lv2 {
  background: #cfdcff;
  color: #2f4bc0;
}

.heat-day.lv3 {
  background: #a9c0ff;
  color: #1f3799;
}

.heat-day.lv4 {
  background: #7f9fff;
  color: #ffffff;
}

.heat-day.today {
  outline: 1.5px solid #4772fa;
  font-weight: 700;
}

.month-foot {
  display: block;
  margin-top: 4px;
  font-size: 8.5px;
  color: #9aa0a6;
  text-align: right;
}
</style>