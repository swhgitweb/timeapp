<template>
  <view class="page">
    <view class="head">
      <view class="head-left">
        <text class="head-title">专注记录</text>
        <text class="head-sub">{{ countText }} · 回顾每一次专注</text>
      </view>
      <view class="head-actions">
        <text class="head-manage" @tap="toggleManage">{{ manageMode ? '完成' : '管理' }}</text>
        <text v-if="!manageMode" class="add-btn" @tap="openCreate">+ 补记</text>
      </view>
    </view>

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

    <view v-if="manageMode" class="manage-bar">
      <text class="manage-all" @tap="toggleSelectAll">{{ allSelected ? '取消全选' : '全选' }}</text>
      <text class="manage-count">已选 {{ selectedIds.length }} 条</text>
      <view class="manage-actions">
        <text :class="['manage-btn', selectedIds.length ? '' : 'disabled']" @tap="batchRemove">批量删除</text>
        <text class="manage-btn danger" @tap="clearAll">清空</text>
      </view>
    </view>

    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!groups.length" class="empty">暂无专注记录，去专注或补记一次吧</view>

    <view v-for="group in groups" :key="group.date" class="group">
      <view class="group-head">
        <text class="group-date">{{ group.label }}</text>
        <text class="group-total">{{ fmtDuration(group.totalSec) }}</text>
      </view>
      <view
        v-for="item in group.items"
        :key="item.id"
        :class="['row', manageMode && selectedIds.includes(item.id) ? 'selected' : '']"
        @tap="onRowTap(item)"
      >
        <view v-if="manageMode" :class="['checkbox', selectedIds.includes(item.id) ? 'checked' : '']">
          <text v-if="selectedIds.includes(item.id)" class="checkbox-mark">✓</text>
        </view>
        <view class="row-main">
          <view class="row-line">
            <text class="row-title">{{ item.taskTitle || '未命名专注' }}</text>
            <text class="row-dur">{{ fmtDuration(item.durationSec) }}</text>
          </view>
          <view class="row-line">
            <text class="row-sub">{{ fmtTime(item.startedAt) }} - {{ fmtTime(item.endedAt) }}</text>
            <text :class="['tag', item.status === 'completed' ? 'ok' : 'abort']">
              {{ item.status === 'completed' ? '完成' : '中断' }}
            </text>
          </view>
          <text v-if="item.note" class="row-note">{{ item.note }}</text>
        </view>
        <text v-if="!manageMode" class="row-del" @tap.stop="remove(item)">删除</text>
      </view>
    </view>

    <SessionEditor
      :open="editorOpen"
      :session="editingSession"
      @close="closeEditor"
      @saved="onSaved"
    />
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import SessionEditor from '../../components/SessionEditor.vue'
import { batchDeleteSessions, clearSessions, deleteSession, listSessions } from '../../api/session'
import type { SessionVo } from '../../api/types'
import { dateStr, dayLabel, fmtDuration, fmtTime, monthRange, weekRange } from '../../utils/time'

const ranges = [
  { key: 'today', label: '今天' },
  { key: 'week', label: '本周' },
  { key: 'month', label: '本月' },
  { key: 'all', label: '全部' },
] as const

type RangeKey = (typeof ranges)[number]['key']

const range = ref<RangeKey>('week')
const sessions = ref<SessionVo[]>([])
const loading = ref(false)

const editorOpen = ref(false)
const editingSession = ref<SessionVo | null>(null)

const manageMode = ref(false)
const selectedIds = ref<number[]>([])

const allSelected = computed(
  () => sessions.value.length > 0 && selectedIds.value.length === sessions.value.length,
)

const groups = computed(() => {
  const map = new Map<string, SessionVo[]>()
  for (const item of sessions.value) {
    const key = item.sessionDate || item.startedAt.slice(0, 10)
    if (!map.has(key)) map.set(key, [])
    map.get(key)!.push(item)
  }
  return Array.from(map.entries()).map(([date, items]) => ({
    date,
    label: dayLabel(date),
    items,
    totalSec: items.reduce((sum, it) => sum + (it.durationSec || 0), 0),
  }))
})

const countText = computed(() => (loading.value ? '正在加载…' : `共 ${sessions.value.length} 条记录`))

function rangeParams(): { from?: string; to?: string } {
  if (range.value === 'today') {
    const day = dateStr()
    return { from: day, to: day }
  }
  if (range.value === 'week') return weekRange()
  if (range.value === 'month') return monthRange()
  return {}
}

async function load() {
  loading.value = true
  try {
    sessions.value = await listSessions({ ...rangeParams(), limit: 200 })
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function switchRange(key: RangeKey) {
  if (range.value === key) return
  range.value = key
  selectedIds.value = []
  load()
}

function openCreate() {
  editingSession.value = null
  editorOpen.value = true
}

function openEdit(item: SessionVo) {
  editingSession.value = item
  editorOpen.value = true
}

function closeEditor() {
  editorOpen.value = false
  editingSession.value = null
}

async function onSaved() {
  closeEditor()
  await load()
}

function remove(item: SessionVo) {
  uni.showModal({
    title: '删除记录',
    content: `${item.taskTitle || '未关联'} · ${fmtDuration(item.durationSec)}，删除后统计会同步减少。`,
    confirmText: '删除',
    success: async (res) => {
      if (!res.confirm) return
      try {
        await deleteSession(item.id)
        uni.showToast({ title: '已删除', icon: 'none' })
        await load()
      } catch (e) {
        uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
      }
    },
  })
}

function toggleManage() {
  manageMode.value = !manageMode.value
  selectedIds.value = []
}

function toggleOne(id: number) {
  selectedIds.value = selectedIds.value.includes(id)
    ? selectedIds.value.filter((value) => value !== id)
    : [...selectedIds.value, id]
}

function toggleSelectAll() {
  selectedIds.value = allSelected.value ? [] : sessions.value.map((item) => item.id)
}

function onRowTap(item: SessionVo) {
  if (manageMode.value) toggleOne(item.id)
  else openEdit(item)
}

const rangeLabel = computed(() => ranges.find((item) => item.key === range.value)?.label || '全部')

function batchRemove() {
  if (!selectedIds.value.length) return
  const count = selectedIds.value.length
  uni.showModal({
    title: '批量删除',
    content: `确定删除选中的 ${count} 条专注记录？删除后统计会同步减少。`,
    confirmText: '删除',
    success: async (res) => {
      if (!res.confirm) return
      try {
        const removed = await batchDeleteSessions(selectedIds.value)
        uni.showToast({ title: `已删除 ${removed} 条`, icon: 'none' })
        manageMode.value = false
        selectedIds.value = []
        await load()
      } catch (e) {
        uni.showToast({ title: e instanceof Error ? e.message : '删除失败', icon: 'none' })
      }
    },
  })
}

function clearAll() {
  if (!sessions.value.length) return
  const count = sessions.value.length
  uni.showModal({
    title: '清空记录',
    content: `将清空「${rangeLabel.value}」范围内的 ${count} 条专注记录，且无法恢复。`,
    confirmText: '清空',
    confirmColor: '#e05c5c',
    success: async (res) => {
      if (!res.confirm) return
      try {
        const removed = await clearSessions(rangeParams())
        uni.showToast({ title: `已清空 ${removed} 条`, icon: 'none' })
        manageMode.value = false
        selectedIds.value = []
        await load()
      } catch (e) {
        uni.showToast({ title: e instanceof Error ? e.message : '清空失败', icon: 'none' })
      }
    },
  })
}

onShow(() => {
  load()
})
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 16px 16px 28px;
}

.head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin-bottom: 12px;
}

.head-left {
  display: flex;
  flex-direction: column;
  gap: 3px;
}

.head-title {
  font-size: 18px;
  font-weight: 600;
  color: #202124;
}

.head-sub {
  font-size: 11.5px;
  color: #9aa0a6;
}

.head-actions {
  display: flex;
  align-items: center;
  gap: 14px;
}

.head-manage {
  font-size: 12.5px;
  color: #5f6368;
}

.add-btn {
  padding: 7px 13px;
  border-radius: 16px;
  background: #4772fa;
  color: #ffffff;
  font-size: 12.5px;
  font-weight: 600;
}

.manage-bar {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-bottom: 12px;
  padding: 9px 12px;
  border-radius: 10px;
  background: #eef2ff;
}

.manage-all {
  font-size: 12.5px;
  font-weight: 600;
  color: #4772fa;
}

.manage-count {
  font-size: 11.5px;
  color: #5f6368;
}

.manage-actions {
  margin-left: auto;
  display: flex;
  align-items: center;
  gap: 12px;
}

.manage-btn {
  font-size: 12px;
  color: #5f6368;
}

.manage-btn.danger {
  color: #e05c5c;
}

.manage-btn.disabled {
  color: #b0b4ba;
}

.checkbox {
  width: 20px;
  height: 20px;
  flex: 0 0 20px;
  border-radius: 50%;
  border: 1.5px solid #d5d9df;
  display: flex;
  align-items: center;
  justify-content: center;
  background: #ffffff;
}

.checkbox.checked {
  border-color: #4772fa;
  background: #4772fa;
}

.checkbox-mark {
  font-size: 11px;
  line-height: 1;
  color: #ffffff;
}

.row.selected {
  background: #f5f8ff;
  box-shadow: inset 0 0 0 1px #dbe5ff;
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

.empty {
  padding: 60px 0;
  text-align: center;
  font-size: 13px;
  color: #9aa0a6;
}

.group {
  margin-bottom: 16px;
}

.group-head {
  display: flex;
  justify-content: space-between;
  padding: 6px 4px;
}

.group-date {
  font-size: 12px;
  color: #9aa0a6;
}

.group-total {
  font-size: 12px;
  color: #9aa0a6;
}

.row {
  background: #ffffff;
  border-radius: 12px;
  padding: 13px 14px;
  margin-bottom: 8px;
  display: flex;
  align-items: center;
  gap: 10px;
}

.row-main {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 5px;
}

.row-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
}

.row-title {
  font-size: 14px;
  color: #202124;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-dur {
  font-size: 13px;
  color: #202124;
  flex: 0 0 auto;
}

.row-sub {
  font-size: 11.5px;
  color: #9aa0a6;
}

.tag {
  font-size: 10.5px;
  padding: 2px 7px;
  border-radius: 8px;
  flex: 0 0 auto;
}

.tag.ok {
  color: #22a06b;
  background: rgba(34, 160, 107, 0.12);
}

.tag.abort {
  color: #e05c5c;
  background: rgba(224, 92, 92, 0.12);
}

.row-note {
  font-size: 11.5px;
  color: #9aa0a6;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-del {
  font-size: 11.5px;
  color: #e05c5c;
  padding-left: 4px;
  flex: 0 0 auto;
}
</style>