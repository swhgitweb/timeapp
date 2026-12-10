<template>
  <view class="page">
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

    <view v-if="loading" class="empty">加载中…</view>
    <view v-else-if="!groups.length" class="empty">暂无专注记录</view>

    <view v-for="group in groups" :key="group.date" class="group">
      <view class="group-head">
        <text class="group-date">{{ group.date }}</text>
        <text class="group-total">{{ fmtDuration(group.totalSec) }}</text>
      </view>
      <view v-for="item in group.items" :key="item.id" class="row" @tap="openEdit(item)">
        <view class="row-main">
          <text class="row-title">{{ item.taskTitle || '未命名专注' }}</text>
          <text class="row-sub">{{ fmtTime(item.startedAt) }} – {{ fmtTime(item.endedAt) }}</text>
        </view>
        <view class="row-right">
          <text class="row-dur">{{ fmtDuration(item.durationSec) }}</text>
          <text :class="['tag', item.status === 'completed' ? 'ok' : 'abort']">
            {{ item.status === 'completed' ? '完成' : '中断' }}
          </text>
        </view>
        <text class="row-del" @tap.stop="remove(item)">删除</text>
      </view>
    </view>

    <!-- 编辑弹层 -->
    <view v-if="editing" class="mask" @tap="closeEdit">
      <view class="sheet" @tap.stop>
        <text class="sheet-title">编辑记录</text>
        <view class="field">
          <text class="label">任务名</text>
          <input v-model="editTitle" class="input" maxlength="100" placeholder="任务名" />
        </view>
        <view class="field">
          <text class="label">备注</text>
          <textarea v-model="editNote" class="textarea" maxlength="2000" placeholder="备注" />
        </view>
        <view class="sheet-actions">
          <view class="ghost" @tap="closeEdit"><text>取消</text></view>
          <view class="primary" @tap="saveEdit"><text>{{ saving ? '保存中…' : '保存' }}</text></view>
        </view>
      </view>
    </view>
  </view>
</template>

<script setup lang="ts">
import { computed, ref } from 'vue'
import { onShow } from '@dcloudio/uni-app'
import { deleteSession, listSessions, updateSession } from '../../api/session'
import type { SessionVo } from '../../api/types'
import { fmtDuration, fmtTime, monthRange, weekRange } from '../../utils/time'

const ranges = [
  { key: 'week', label: '本周' },
  { key: 'month', label: '本月' },
  { key: 'all', label: '全部' },
] as const

type RangeKey = (typeof ranges)[number]['key']

const range = ref<RangeKey>('week')
const sessions = ref<SessionVo[]>([])
const loading = ref(false)
const saving = ref(false)

const editing = ref<SessionVo | null>(null)
const editTitle = ref('')
const editNote = ref('')

const groups = computed(() => {
  const map = new Map<string, SessionVo[]>()
  for (const item of sessions.value) {
    const key = item.sessionDate || item.startedAt.slice(0, 10)
    if (!map.has(key)) map.set(key, [])
    map.get(key)!.push(item)
  }
  return Array.from(map.entries()).map(([date, items]) => ({
    date,
    items,
    totalSec: items.reduce((sum, it) => sum + (it.durationSec || 0), 0),
  }))
})

async function load() {
  loading.value = true
  try {
    let params: { from?: string; to?: string; limit?: number } = { limit: 200 }
    if (range.value === 'week') params = { ...weekRange(), limit: 200 }
    if (range.value === 'month') params = { ...monthRange(), limit: 200 }
    sessions.value = await listSessions(params)
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '加载失败', icon: 'none' })
  } finally {
    loading.value = false
  }
}

function switchRange(key: RangeKey) {
  if (range.value === key) return
  range.value = key
  load()
}

function openEdit(item: SessionVo) {
  editing.value = item
  editTitle.value = item.taskTitle || ''
  editNote.value = item.note || ''
}

function closeEdit() {
  editing.value = null
}

async function saveEdit() {
  const item = editing.value
  if (!item || saving.value) return
  saving.value = true
  try {
    await updateSession(item.id, {
      taskId: item.taskId,
      habitId: item.habitId,
      taskTitle: editTitle.value.trim(),
      note: editNote.value,
      startedAt: item.startedAt,
      endedAt: item.endedAt,
      durationSec: item.durationSec,
      pausedSec: item.pausedSec,
      version: item.version,
    })
    uni.showToast({ title: '已保存', icon: 'none' })
    editing.value = null
    await load()
  } catch (e) {
    uni.showToast({ title: e instanceof Error ? e.message : '保存失败', icon: 'none' })
  } finally {
    saving.value = false
  }
}

function remove(item: SessionVo) {
  uni.showModal({
    title: '删除记录',
    content: '删除后统计会同步减少，确定删除？',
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

onShow(() => {
  load()
})
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 14px 16px 28px;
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
  display: flex;
  flex-direction: column;
  gap: 4px;
  overflow: hidden;
}

.row-title {
  font-size: 14px;
  color: #202124;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.row-sub {
  font-size: 11.5px;
  color: #9aa0a6;
}

.row-right {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 4px;
}

.row-dur {
  font-size: 13px;
  color: #202124;
}

.tag {
  font-size: 10.5px;
  padding: 2px 7px;
  border-radius: 8px;
}

.tag.ok {
  color: #22a06b;
  background: rgba(34, 160, 107, 0.12);
}

.tag.abort {
  color: #e05c5c;
  background: rgba(224, 92, 92, 0.12);
}

.row-del {
  font-size: 11.5px;
  color: #e05c5c;
  padding-left: 4px;
}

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
  background: #ffffff;
  border-radius: 16px 16px 0 0;
  padding: 20px 18px 28px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.sheet-title {
  font-size: 16px;
  font-weight: 600;
  color: #202124;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.label {
  font-size: 12.5px;
  color: #5f6368;
}

.input {
  height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 14px;
}

.textarea {
  height: 84px;
  padding: 10px 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13.5px;
}

.sheet-actions {
  display: flex;
  gap: 12px;
  margin-top: 6px;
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