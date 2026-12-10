/** 日程编辑器：新增 / 编辑 / 删除，本地时区保存 */
<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import dayjs from 'dayjs'
import {
  createCalendarEvent,
  deleteCalendarEvent,
  updateCalendarEvent,
  type CalendarEvent,
  type CalendarEventPayload,
  type CalendarHabit,
  type CalendarTask,
  type EditableCalendarKind,
} from '../api/calendar'

const props = defineProps<{
  open: boolean
  event: CalendarEvent | null
  initialDate: string
  tasks: CalendarTask[]
  habits: CalendarHabit[]
}>()

const emit = defineEmits<{ close: []; saved: [] }>()

const KIND_OPTIONS: { value: EditableCalendarKind; label: string }[] = [
  { value: 'task', label: '任务' },
  { value: 'habit', label: '习惯' },
  { value: 'anniversary', label: '纪念日' },
  { value: 'course', label: '课程' },
]
const COLOR_OPTIONS = ['#4772fa', '#22a06b', '#e05c5c', '#f2994a', '#7c6cf7', '#2d9cdb', '#eb5757', '#9b51e0']
const REPEAT_OPTIONS = [
  { value: '', label: '不重复' },
  { value: 'FREQ=DAILY', label: '每天' },
  { value: 'FREQ=WEEKLY', label: '每周' },
  { value: 'FREQ=MONTHLY', label: '每月' },
  { value: 'FREQ=YEARLY', label: '每年' },
]

function detectTimezone(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().timeZone || 'Asia/Shanghai'
  } catch (e) {
    return 'Asia/Shanghai'
  }
}

const kind = ref<EditableCalendarKind>('task')
const taskId = ref<number | null>(null)
const habitId = ref<number | null>(null)
const title = ref('')
const note = ref('')
const startDate = ref('')
const startTime = ref('09:00')
const endDate = ref('')
const endTime = ref('10:00')
const allDay = ref(false)
const rrule = ref('')
const color = ref(COLOR_OPTIONS[0])
const saving = ref(false)
const deleting = ref(false)
const error = ref('')

const readOnly = computed(() => !!props.event && (props.event.readOnly || props.event.source === 'ics'))
const editingId = computed(() => (props.event ? props.event.eventId ?? props.event.id : null))
const activeHabits = computed(() =>
  props.habits.filter((habit) => !habit.archived || habit.id === props.event?.habitId),
)
const taskOptions = computed(() =>
  props.tasks.map((task) => `${task.title}${task.completed ? '（已完成）' : ''}`),
)
const taskIndex = computed(() => {
  const index = props.tasks.findIndex((task) => task.id === taskId.value)
  return index < 0 ? 0 : index
})
const habitIndex = computed(() => {
  const index = activeHabits.value.findIndex((habit) => habit.id === habitId.value)
  return index < 0 ? 0 : index
})
const repeatIndex = computed(() => {
  const index = REPEAT_OPTIONS.findIndex((option) => option.value === rrule.value)
  return index < 0 ? 0 : index
})
const kindLocked = computed(() => !!editingId.value)
const titleLabel = computed(() =>
  kind.value === 'task' || kind.value === 'habit' ? '标题（可选）' : '标题',
)
const titlePlaceholder = computed(() =>
  kind.value === 'task' || kind.value === 'habit' ? '留空则使用关联任务或习惯的名称' : '请输入标题',
)

function reset() {
  if (!props.open) return
  error.value = ''
  const event = props.event
  kind.value = event && ['task', 'habit', 'anniversary', 'course'].includes(event.kind)
    ? (event.kind as EditableCalendarKind)
    : 'task'
  taskId.value = event?.taskId ?? null
  habitId.value = event?.habitId ?? null
  title.value = event?.title ?? ''
  note.value = event?.note ?? ''
  allDay.value = event?.allDay ?? false
  rrule.value = event?.rrule || ''
  color.value = event?.color && /^#[0-9a-fA-F]{6}$/.test(event.color) ? event.color : COLOR_OPTIONS[0]
  if (event) {
    const start = dayjs(event.startAt)
    const end = dayjs(event.endAt)
    startDate.value = start.format('YYYY-MM-DD')
    startTime.value = start.format('HH:mm')
    endDate.value = (allDay.value ? end.subtract(1, 'day') : end).format('YYYY-MM-DD')
    endTime.value = end.format('HH:mm')
  } else {
    const date = dayjs(props.initialDate || undefined).format('YYYY-MM-DD')
    startDate.value = date
    endDate.value = date
    startTime.value = '09:00'
    endTime.value = '10:00'
  }
}

watch(() => [props.open, props.event?.occurrenceId, props.initialDate], reset, { immediate: true })

function localInstant(date: string, time: string): string {
  return new Date(`${date}T${time}:00`).toISOString()
}

function close() {
  if (!saving.value && !deleting.value) emit('close')
}

async function save() {
  error.value = ''
  if (kind.value === 'task' && !taskId.value) { error.value = '请选择关联任务'; return }
  if (kind.value === 'habit' && !habitId.value) { error.value = '请选择关联习惯'; return }
  if (['anniversary', 'course'].includes(kind.value) && !title.value.trim()) { error.value = '请填写日程标题'; return }
  if (!startDate.value || !endDate.value) { error.value = '请选择起止日期'; return }
  if (allDay.value && endDate.value < startDate.value) { error.value = '结束日期不能早于开始日期'; return }

  const startAt = localInstant(startDate.value, allDay.value ? '00:00' : startTime.value)
  const finalEndDate = allDay.value ? dayjs(endDate.value).add(1, 'day').format('YYYY-MM-DD') : endDate.value
  const endAt = localInstant(finalEndDate, allDay.value ? '00:00' : endTime.value)
  if (dayjs(startAt).valueOf() >= dayjs(endAt).valueOf()) { error.value = '结束时间必须晚于开始时间'; return }

  const payload: CalendarEventPayload = {
    kind: kind.value,
    taskId: kind.value === 'task' ? taskId.value : null,
    habitId: kind.value === 'habit' ? habitId.value : null,
    title: title.value.trim() || undefined,
    note: note.value.trim(),
    startAt,
    endAt,
    allDay: allDay.value,
    timezone: detectTimezone(),
    rrule: rrule.value || null,
    color: color.value,
    version: props.event?.version,
  }
  saving.value = true
  try {
    if (editingId.value) await updateCalendarEvent(editingId.value, payload)
    else await createCalendarEvent(payload)
    emit('saved')
    emit('close')
  } catch (cause) {
    error.value = cause instanceof Error ? cause.message : '保存失败，请重试'
  } finally {
    saving.value = false
  }
}

function remove() {
  if (!editingId.value || !props.event) return
  uni.showModal({
    title: '删除这项日程？',
    content: '重复日程会删除整个系列，此操作无法撤销。',
    confirmColor: '#e05c5c',
    success: async (res) => {
      if (!res.confirm || !props.event || !editingId.value) return
      deleting.value = true
      error.value = ''
      try {
        await deleteCalendarEvent(editingId.value, props.event.version)
        emit('saved')
        emit('close')
      } catch (cause) {
        error.value = cause instanceof Error ? cause.message : '删除失败，请重试'
      } finally {
        deleting.value = false
      }
    },
  })
}

function onKind(value: EditableCalendarKind) {
  if (kindLocked.value) return
  kind.value = value
}

function onTaskChange(event: { detail: { value: number | string } }) {
  taskId.value = props.tasks[Number(event.detail.value)]?.id ?? null
}

function onHabitChange(event: { detail: { value: number | string } }) {
  habitId.value = activeHabits.value[Number(event.detail.value)]?.id ?? null
}

function onRepeatChange(event: { detail: { value: number | string } }) {
  rrule.value = REPEAT_OPTIONS[Number(event.detail.value)]?.value ?? ''
}
</script>

<template>
  <view v-if="open" class="mask" @tap="close">
    <view class="sheet" @tap.stop>
      <view class="sheet-head">
        <view>
          <text class="sheet-title">{{ readOnly ? '查看订阅日程' : editingId ? '编辑日程' : '新增日程' }}</text>
          <text v-if="event?.rrule" class="sheet-sub">重复日程的修改将作用于整个系列</text>
        </view>
        <text class="close" @tap="close">✕</text>
      </view>

      <scroll-view scroll-y class="sheet-body">
        <text v-if="readOnly" class="readonly-tip">ICS 订阅内容只读，请在订阅来源处修改。</text>

        <view class="field">
          <text class="label">类型</text>
          <view class="kind-row">
            <view
              v-for="option in KIND_OPTIONS"
              :key="option.value"
              :class="['kind-chip', kind === option.value ? 'active' : '', kindLocked ? 'locked' : '']"
              @tap="onKind(option.value)"
            >{{ option.label }}</view>
          </view>
        </view>

        <view v-if="kind === 'task'" class="field">
          <text class="label">关联任务</text>
          <picker
            v-if="tasks.length"
            :range="taskOptions"
            :value="taskIndex"
            :disabled="readOnly"
            @change="onTaskChange"
          >
            <view class="picker-value">
              {{ taskId ? tasks[taskIndex]?.title : '请选择任务' }}
              <text class="arrow">›</text>
            </view>
          </picker>
          <text v-else class="hint">暂无任务，请先到「我的」页创建任务</text>
        </view>

        <view v-else-if="kind === 'habit'" class="field">
          <text class="label">关联习惯</text>
          <picker
            v-if="activeHabits.length"
            :range="activeHabits.map((item) => item.name)"
            :value="habitIndex"
            :disabled="readOnly"
            @change="onHabitChange"
          >
            <view class="picker-value">
              {{ habitId ? activeHabits[habitIndex]?.name : '请选择习惯' }}
              <text class="arrow">›</text>
            </view>
          </picker>
          <text v-else class="hint">暂无习惯，请先到「我的」页创建习惯</text>
        </view>

        <view class="field">
          <text class="label">{{ titleLabel }}</text>
          <input
            v-model="title"
            class="input"
            maxlength="200"
            :disabled="readOnly"
            :placeholder="titlePlaceholder"
          />
        </view>

        <view class="field switch-field">
          <text class="label">全天日程</text>
          <switch :checked="allDay" :disabled="readOnly" color="#4772fa" @change="allDay = $event.detail.value" />
        </view>

        <view class="field">
          <text class="label">开始{{ allDay ? '日期' : '时间' }}</text>
          <view class="date-row">
            <picker mode="date" :value="startDate" :disabled="readOnly" @change="startDate = $event.detail.value">
              <view class="picker-value">{{ startDate || '选择日期' }}<text class="arrow">›</text></view>
            </picker>
            <picker
              v-if="!allDay"
              mode="time"
              :value="startTime"
              :disabled="readOnly"
              @change="startTime = $event.detail.value"
            >
              <view class="picker-value">{{ startTime }}<text class="arrow">›</text></view>
            </picker>
          </view>
        </view>

        <view class="field">
          <text class="label">结束{{ allDay ? '日期（含当天）' : '时间' }}</text>
          <view class="date-row">
            <picker mode="date" :value="endDate" :disabled="readOnly" @change="endDate = $event.detail.value">
              <view class="picker-value">{{ endDate || '选择日期' }}<text class="arrow">›</text></view>
            </picker>
            <picker
              v-if="!allDay"
              mode="time"
              :value="endTime"
              :disabled="readOnly"
              @change="endTime = $event.detail.value"
            >
              <view class="picker-value">{{ endTime }}<text class="arrow">›</text></view>
            </picker>
          </view>
        </view>

        <view class="field">
          <text class="label">重复</text>
          <picker :range="REPEAT_OPTIONS.map((item) => item.label)" :value="repeatIndex" :disabled="readOnly" @change="onRepeatChange">
            <view class="picker-value">{{ REPEAT_OPTIONS[repeatIndex]?.label }}<text class="arrow">›</text></view>
          </picker>
        </view>

        <view class="field">
          <text class="label">颜色</text>
          <view class="color-row">
            <view
              v-for="item in COLOR_OPTIONS"
              :key="item"
              :class="['color-dot', color === item ? 'active' : '']"
              :style="{ background: item }"
              @tap="!readOnly && (color = item)"
            ></view>
          </view>
        </view>

        <view class="field">
          <text class="label">备注</text>
          <textarea
            v-model="note"
            class="input textarea"
            maxlength="2000"
            :disabled="readOnly"
            placeholder="补充地点、说明等信息"
          />
        </view>

        <text v-if="error" class="error">{{ error }}</text>
      </scroll-view>

      <view class="actions">
        <text
          v-if="editingId && !readOnly"
          class="danger-btn"
          @tap="deleting ? null : remove()"
        >{{ deleting ? '删除中…' : '删除' }}</text>
        <view class="action-space"></view>
        <view class="ghost-btn" @tap="close">{{ readOnly ? '关闭' : '取消' }}</view>
        <view v-if="!readOnly" :class="['primary-btn', saving ? 'disabled' : '']" @tap="saving ? null : save()">
          {{ saving ? '保存中…' : '保存' }}
        </view>
      </view>
    </view>
  </view>
</template>

<style scoped>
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
  max-height: 90vh;
  display: flex;
  flex-direction: column;
  background: #ffffff;
  border-radius: 16px 16px 0 0;
  padding: 16px 18px 0;
}

.sheet-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: 12px;
  padding-bottom: 12px;
  border-bottom: 1px solid #f0f2f5;
}

.sheet-title {
  display: block;
  font-size: 16px;
  font-weight: 600;
  color: #202124;
}

.sheet-sub {
  display: block;
  margin-top: 4px;
  font-size: 11.5px;
  color: #9aa0a6;
}

.close {
  padding: 2px 4px;
  font-size: 16px;
  color: #9aa0a6;
}

.sheet-body {
  flex: 1;
  max-height: 66vh;
  padding: 12px 0 4px;
}

.readonly-tip {
  display: block;
  margin-bottom: 10px;
  font-size: 12px;
  color: #9aa0a6;
}

.field {
  margin-bottom: 14px;
}

.label {
  display: block;
  margin-bottom: 6px;
  font-size: 12px;
  color: #5f6368;
}

.input {
  width: 100%;
  height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  background: #ffffff;
  font-size: 13.5px;
  color: #202124;
}

.textarea {
  height: 76px;
  padding: 10px 12px;
}

.picker-value {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  background: #ffffff;
  font-size: 13.5px;
  color: #202124;
}

.arrow {
  color: #c4c8ce;
  font-size: 16px;
}

.date-row {
  display: flex;
  gap: 8px;
}

.date-row > picker {
  flex: 1;
  min-width: 0;
}

.kind-row {
  display: flex;
  gap: 8px;
}

.kind-chip {
  flex: 1;
  height: 34px;
  border-radius: 9px;
  background: #f5f6f8;
  color: #5f6368;
  font-size: 12.5px;
  line-height: 34px;
  text-align: center;
}

.kind-chip.active {
  background: #eef2ff;
  color: #4772fa;
  font-weight: 600;
}

.kind-chip.locked {
  opacity: 0.6;
}

.switch-field {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.switch-field .label {
  margin-bottom: 0;
}

.color-row {
  display: flex;
  flex-wrap: wrap;
  gap: 10px;
}

.color-dot {
  width: 26px;
  height: 26px;
  border-radius: 50%;
  border: 2px solid transparent;
}

.color-dot.active {
  border-color: #ffffff;
  box-shadow: 0 0 0 2px #4772fa;
}

.hint {
  display: block;
  font-size: 12px;
  color: #9aa0a6;
}

.error {
  display: block;
  margin-bottom: 8px;
  font-size: 12.5px;
  color: #e05c5c;
}

.actions {
  display: flex;
  align-items: center;
  gap: 10px;
  padding: 12px 0 22px;
  border-top: 1px solid #f0f2f5;
  background: #ffffff;
}

.action-space {
  flex: 1;
}

.ghost-btn {
  padding: 9px 18px;
  border-radius: 10px;
  background: #f5f6f8;
  color: #5f6368;
  font-size: 13.5px;
}

.primary-btn {
  padding: 9px 22px;
  border-radius: 10px;
  background: #4772fa;
  color: #ffffff;
  font-size: 13.5px;
  font-weight: 500;
}

.primary-btn.disabled {
  opacity: 0.6;
}

.danger-btn {
  padding: 9px 6px;
  color: #e05c5c;
  font-size: 13.5px;
}
</style>