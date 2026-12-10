<template>
  <view v-if="open" class="mask" @tap="close">
    <view class="sheet" @tap.stop>
      <view class="sheet-head">
        <text class="sheet-title">{{ session ? '编辑记录' : '补记专注' }}</text>
        <text class="close" @tap="close">✕</text>
      </view>

      <scroll-view scroll-y class="sheet-body">
        <view class="field">
          <text class="label">关联</text>
          <view class="row">
            <picker class="flex1" :range="linkTypes" :value="linkTypeIndex" @change="onLinkTypeChange">
              <view class="select">{{ linkTypes[linkTypeIndex] }}</view>
            </picker>
            <picker
              v-if="linkType !== 'none'"
              class="flex1"
              :range="linkOptions"
              :value="linkIndex"
              @change="onLinkChange"
            >
              <view :class="['select', linkIndex === 0 ? 'placeholder' : '']">{{ linkOptions[linkIndex] }}</view>
            </picker>
          </view>
        </view>

        <view v-if="linkType === 'none'" class="field">
          <text class="label">专注事情</text>
          <input v-model="customTitle" class="input" maxlength="100" placeholder="这次专注在做什么（可选）" />
        </view>

        <view class="field">
          <text class="label">专注笔记</text>
          <textarea v-model="note" class="textarea" maxlength="2000" placeholder="记录这阶段做了什么（可选）" />
        </view>

        <view class="field">
          <text class="label">开始时间</text>
          <view class="row">
            <picker class="flex1" mode="date" :value="startDate" @change="onStartDate">
              <view class="select">{{ startDate }}</view>
            </picker>
            <picker class="flex1" mode="time" :value="startTime" @change="onStartTime">
              <view class="select">{{ startTime }}</view>
            </picker>
          </view>
        </view>

        <view class="field">
          <text class="label">结束时间</text>
          <view class="row">
            <picker class="flex1" mode="date" :value="endDate" @change="onEndDate">
              <view class="select">{{ endDate }}</view>
            </picker>
            <picker class="flex1" mode="time" :value="endTime" @change="onEndTime">
              <view class="select">{{ endTime }}</view>
            </picker>
          </view>
        </view>

        <view class="duration-line">
          <text class="label">专注时长</text>
          <text :class="['duration', durationSec <= 0 ? 'invalid' : '']">{{ durationDisplay }}</text>
        </view>

        <view class="field">
          <text class="label">暂停时长（秒）</text>
          <input class="input" type="number" :value="pausedInput" @input="onPausedInput" />
        </view>

        <view v-if="!session" class="field">
          <text class="label">状态</text>
          <picker :range="statusLabels" :value="statusIndex" @change="onStatusChange">
            <view class="select">{{ statusLabels[statusIndex] }}</view>
          </picker>
        </view>

        <text v-if="error" class="error">{{ error }}</text>

        <view class="actions">
          <view class="ghost" @tap="close"><text>取消</text></view>
          <view class="primary" @tap="save"><text>{{ saving ? '保存中…' : '保存' }}</text></view>
        </view>
      </scroll-view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { listHabits, listTasks } from '../api/basic'
import { createSession, updateSession } from '../api/session'
import type {
  FocusHabit,
  FocusTask,
  SessionCreateReq,
  SessionStatus,
  SessionVo,
} from '../api/types'
import { dateStr, pad2 } from '../utils/time'

const props = withDefaults(
  defineProps<{
    open: boolean
    session?: SessionVo | null
  }>(),
  { session: null },
)

const emit = defineEmits<{
  close: []
  saved: [session: SessionVo]
}>()

type LinkType = 'none' | 'task' | 'habit'

const linkTypes = ['不关联', '任务', '习惯']
const statusLabels = ['完成', '中断']

const tasks = ref<FocusTask[]>([])
const habits = ref<FocusHabit[]>([])

const linkType = ref<LinkType>('none')
const linkIndex = ref(0)
const taskId = ref<number | null>(null)
const habitId = ref<number | null>(null)
const customTitle = ref('')
const note = ref('')

const startDate = ref('')
const startTime = ref('')
const endDate = ref('')
const endTime = ref('')
const pausedInput = ref('0')
const status = ref<SessionStatus>('completed')

const saving = ref(false)
const error = ref('')
let manualClientId = ''

function uuid(): string {
  const c = (globalThis as unknown as { crypto?: { randomUUID?: () => string } }).crypto
  if (c && typeof c.randomUUID === 'function') return c.randomUUID()
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (ch) => {
    const r = (Math.random() * 16) | 0
    const v = ch === 'x' ? r : (r & 0x3) | 0x8
    return v.toString(16)
  })
}

const linkTypeIndex = computed(() => (linkType.value === 'task' ? 1 : linkType.value === 'habit' ? 2 : 0))

const linkOptions = computed(() => {
  if (linkType.value === 'task') return ['请选择任务', ...tasks.value.map((t) => t.title)]
  if (linkType.value === 'habit') return ['请选择习惯', ...habits.value.map((h) => h.name)]
  return ['不关联']
})

const statusIndex = computed(() => (status.value === 'aborted' ? 1 : 0))

function splitISO(iso: string): { date: string; time: string } {
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return { date: dateStr(), time: '00:00' }
  return { date: dateStr(d), time: `${pad2(d.getHours())}:${pad2(d.getMinutes())}` }
}

function toLocalDate(date: string, time: string): Date {
  return new Date(`${date}T${time}:00`)
}

const wallSec = computed(() => {
  if (!startDate.value || !startTime.value || !endDate.value || !endTime.value) return 0
  const start = toLocalDate(startDate.value, startTime.value)
  const end = toLocalDate(endDate.value, endTime.value)
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) return 0
  const span = Math.floor((end.getTime() - start.getTime()) / 1000)
  return span > 0 ? span : 0
})

const pausedSec = computed(() => {
  const value = Math.floor(Number(pausedInput.value || 0))
  return Number.isFinite(value) && value > 0 ? value : 0
})

const durationSec = computed(() => Math.max(0, wallSec.value - pausedSec.value))

const durationDisplay = computed(() => {
  const sec = durationSec.value
  const h = Math.floor(sec / 3600)
  const m = Math.floor((sec % 3600) / 60)
  const s = sec % 60
  if (h > 0) return `${h}小时${m}分钟`
  if (m > 0) return s > 0 ? `${m}分${s}秒` : `${m}分钟`
  return `${s}秒`
})

function syncLinkIndex() {
  if (linkType.value === 'task') {
    const index = tasks.value.findIndex((t) => t.id === taskId.value)
    linkIndex.value = index >= 0 ? index + 1 : 0
  } else if (linkType.value === 'habit') {
    const index = habits.value.findIndex((h) => h.id === habitId.value)
    linkIndex.value = index >= 0 ? index + 1 : 0
  } else {
    linkIndex.value = 0
  }
}

function resetForm() {
  const session = props.session
  linkType.value = session?.taskId != null ? 'task' : session?.habitId != null ? 'habit' : 'none'
  taskId.value = session?.taskId ?? null
  habitId.value = taskId.value == null ? (session?.habitId ?? null) : null
  customTitle.value = session?.taskTitle ?? ''
  note.value = session?.note ?? ''
  pausedInput.value = String(session?.pausedSec ?? 0)
  status.value = session?.status ?? 'completed'
  const end = session ? new Date(session.endedAt) : new Date()
  const start = session ? new Date(session.startedAt) : new Date(end.getTime() - 25 * 60000)
  const startParts = splitISO(start.toISOString())
  const endParts = splitISO(end.toISOString())
  startDate.value = startParts.date
  startTime.value = startParts.time
  endDate.value = endParts.date
  endTime.value = endParts.time
  manualClientId = uuid()
  error.value = ''
  syncLinkIndex()
}

async function loadLinks() {
  try {
    const [taskRows, habitRows] = await Promise.all([listTasks(), listHabits()])
    tasks.value = taskRows
    habits.value = habitRows
  } catch (e) {
    tasks.value = []
    habits.value = []
  }
  syncLinkIndex()
}

watch(
  () => props.open,
  (open) => {
    if (open) {
      resetForm()
      void loadLinks()
    }
  },
  { immediate: true },
)

function onLinkTypeChange(e: { detail: { value: number | string } }) {
  const index = Number(e.detail.value)
  linkType.value = index === 1 ? 'task' : index === 2 ? 'habit' : 'none'
  taskId.value = null
  habitId.value = null
  linkIndex.value = 0
}

function onLinkChange(e: { detail: { value: number | string } }) {
  const index = Number(e.detail.value)
  linkIndex.value = index
  if (linkType.value === 'task') {
    taskId.value = index > 0 ? tasks.value[index - 1].id : null
  } else if (linkType.value === 'habit') {
    habitId.value = index > 0 ? habits.value[index - 1].id : null
  }
}

const associationTitle = computed(() => {
  if (taskId.value != null) {
    return tasks.value.find((t) => t.id === taskId.value)?.title
      ?? (props.session?.taskId === taskId.value ? props.session.taskTitle : '')
  }
  if (habitId.value != null) {
    return habits.value.find((h) => h.id === habitId.value)?.name
      ?? (props.session?.habitId === habitId.value ? props.session.taskTitle : '')
  }
  return customTitle.value.trim()
})

function onStartDate(e: { detail: { value: string } }) {
  startDate.value = e.detail.value
}

function onStartTime(e: { detail: { value: string } }) {
  startTime.value = e.detail.value
}

function onEndDate(e: { detail: { value: string } }) {
  endDate.value = e.detail.value
}

function onEndTime(e: { detail: { value: string } }) {
  endTime.value = e.detail.value
}

function onPausedInput(e: { detail: { value: string } }) {
  pausedInput.value = e.detail.value
}

function onStatusChange(e: { detail: { value: number | string } }) {
  status.value = Number(e.detail.value) === 1 ? 'aborted' : 'completed'
}

function close() {
  if (!saving.value) emit('close')
}

async function save() {
  error.value = ''
  if (linkType.value === 'task' && taskId.value == null) {
    error.value = '请选择要关联的任务'
    return
  }
  if (linkType.value === 'habit' && habitId.value == null) {
    error.value = '请选择要关联的习惯'
    return
  }
  const start = toLocalDate(startDate.value, startTime.value)
  const end = toLocalDate(endDate.value, endTime.value)
  if (Number.isNaN(start.getTime()) || Number.isNaN(end.getTime())) {
    error.value = '请填写有效的开始和结束时间'
    return
  }
  if (start.getTime() >= end.getTime()) {
    error.value = '开始时间必须早于结束时间'
    return
  }
  if (durationSec.value < 1 || durationSec.value > 43200) {
    error.value = '扣除暂停后的专注时长需在 1—43200 秒之间'
    return
  }

  const common = {
    taskId: linkType.value === 'task' ? taskId.value : null,
    habitId: linkType.value === 'habit' ? habitId.value : null,
    taskTitle: associationTitle.value.trim().slice(0, 100),
    note: note.value.trim().slice(0, 2000),
    startedAt: start.toISOString(),
    endedAt: end.toISOString(),
    durationSec: durationSec.value,
    pausedSec: pausedSec.value,
  }

  saving.value = true
  try {
    let saved: SessionVo
    if (props.session) {
      saved = await updateSession(props.session.id, {
        ...common,
        version: props.session.version,
      })
    } else {
      const payload: SessionCreateReq = {
        ...common,
        clientId: manualClientId,
        mode: 'countup',
        plannedSec: null,
        status: status.value,
        source: 'manual',
      }
      saved = await createSession(payload)
    }
    emit('saved', saved)
    emit('close')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存失败，请重试'
  } finally {
    saving.value = false
  }
}
</script>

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
  z-index: 99;
}

.sheet {
  width: 100%;
  max-height: 90vh;
  background: #ffffff;
  border-radius: 16px 16px 0 0;
  padding: 18px 18px 0;
  display: flex;
  flex-direction: column;
}

.sheet-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 12px;
}

.sheet-title {
  font-size: 16px;
  font-weight: 600;
  color: #202124;
}

.close {
  font-size: 16px;
  color: #9aa0a6;
  padding: 4px 6px;
}

.sheet-body {
  max-height: calc(90vh - 60px);
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin-bottom: 12px;
}

.label {
  font-size: 12.5px;
  color: #5f6368;
}

.row {
  display: flex;
  gap: 10px;
}

.flex1 {
  flex: 1;
  min-width: 0;
}

.select {
  height: 42px;
  line-height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13.5px;
  color: #202124;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.select.placeholder {
  color: #9aa0a6;
}

.input {
  height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13.5px;
}

.textarea {
  height: 78px;
  padding: 10px 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13.5px;
  width: 100%;
}

.duration-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
  padding: 11px 12px;
  border-radius: 10px;
  background: #f7f8fa;
}

.duration {
  font-size: 15px;
  font-weight: 600;
  color: #4772fa;
}

.duration.invalid {
  color: #9aa0a6;
  font-weight: 400;
}

.error {
  display: block;
  margin-bottom: 10px;
  font-size: 12.5px;
  color: #e05c5c;
}

.actions {
  display: flex;
  gap: 12px;
  padding: 6px 0 24px;
}

.ghost,
.primary {
  flex: 1;
  height: 44px;
  border-radius: 10px;
  display: flex;
  align-items: center;
  justify-content: center;
  font-size: 14.5px;
}

.ghost {
  background: #f7f8fa;
  color: #5f6368;
}

.primary {
  background: #4772fa;
  color: #ffffff;
  font-weight: 600;
}
</style>