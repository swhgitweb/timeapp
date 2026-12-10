/** ICS 日历订阅与导出 */
<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import dayjs from 'dayjs'
import { getServerBase } from '../api/http'
import {
  createSubscription,
  deleteSubscription,
  enableCalendarExport,
  getCalendarExport,
  listSubscriptions,
  refreshSubscription,
  revokeCalendarExport,
  updateSubscription,
  type CalendarSubscription,
  type ExportStatus,
} from '../api/subscription'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ close: []; changed: [] }>()

const COLOR_OPTIONS = ['#7c6cf7', '#4772fa', '#22a06b', '#f2994a', '#e05c5c', '#2d9cdb']
const loading = ref(false)
const saving = ref(false)
const refreshingId = ref<number | null>(null)
const error = ref('')
const notice = ref('')
const subscriptions = ref<CalendarSubscription[]>([])
const exportStatus = ref<ExportStatus>({ enabled: false, url: null })
const editingId = ref<number | null>(null)
const form = reactive({ name: '', url: '', color: COLOR_OPTIONS[0], enabled: true })

const exportUrl = computed(() => {
  const url = exportStatus.value.url
  if (!url) return ''
  if (/^https?:\/\//i.test(url)) return url
  const base = getServerBase()
  return base ? `${base}${url.startsWith('/') ? '' : '/'}${url}` : url
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [items, status] = await Promise.all([listSubscriptions(), getCalendarExport()])
    subscriptions.value = items
    exportStatus.value = status
  } catch (e) {
    error.value = e instanceof Error ? e.message : '加载订阅失败'
  } finally {
    loading.value = false
  }
}

watch(
  () => props.open,
  (open) => {
    if (!open) return
    resetForm()
    notice.value = ''
    void load()
  },
  { immediate: true },
)

function resetForm() {
  editingId.value = null
  form.name = ''
  form.url = ''
  form.color = COLOR_OPTIONS[0]
  form.enabled = true
}

function edit(item: CalendarSubscription) {
  editingId.value = item.id
  form.name = item.name
  form.url = item.url
  form.color = item.color
  form.enabled = item.enabled
  notice.value = ''
  error.value = ''
}

async function submit() {
  if (!form.name.trim() || !form.url.trim()) {
    error.value = '请填写订阅名称和地址'
    return
  }
  saving.value = true
  error.value = ''
  notice.value = ''
  try {
    const payload = { name: form.name.trim(), url: form.url.trim(), color: form.color, enabled: form.enabled }
    const saved = editingId.value
      ? await updateSubscription(editingId.value, payload)
      : await createSubscription(payload)
    notice.value = saved.lastError || '订阅已保存'
    resetForm()
    await load()
    emit('changed')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '保存订阅失败'
  } finally {
    saving.value = false
  }
}

async function toggle(item: CalendarSubscription) {
  error.value = ''
  try {
    await updateSubscription(item.id, {
      name: item.name, url: item.url, color: item.color, enabled: !item.enabled,
    })
    await load()
    emit('changed')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '更新订阅状态失败'
  }
}

async function refresh(item: CalendarSubscription) {
  refreshingId.value = item.id
  error.value = ''
  notice.value = ''
  try {
    const result = await refreshSubscription(item.id)
    notice.value = result.ok
      ? result.notModified ? '订阅已是最新' : `刷新成功，共 ${result.eventCount ?? 0} 条日程`
      : result.lastError || '刷新失败'
    await load()
    if (result.ok) emit('changed')
  } catch (e) {
    error.value = e instanceof Error ? e.message : '刷新订阅失败'
  } finally {
    refreshingId.value = null
  }
}

function remove(item: CalendarSubscription) {
  uni.showModal({
    title: '取消订阅',
    content: `取消订阅「${item.name}」？其外部日程也会移除。`,
    confirmColor: '#e05c5c',
    success: async (res) => {
      if (!res.confirm) return
      error.value = ''
      try {
        await deleteSubscription(item.id)
        if (editingId.value === item.id) resetForm()
        await load()
        emit('changed')
      } catch (e) {
        error.value = e instanceof Error ? e.message : '取消订阅失败'
      }
    },
  })
}

async function enableExport() {
  error.value = ''
  try {
    exportStatus.value = await enableCalendarExport()
  } catch (e) {
    error.value = e instanceof Error ? e.message : '生成导出地址失败'
  }
}

function revokeExport() {
  uni.showModal({
    title: '撤销导出地址',
    content: '撤销后旧地址会立即失效，确定继续吗？',
    confirmColor: '#e05c5c',
    success: async (res) => {
      if (!res.confirm) return
      error.value = ''
      try {
        await revokeCalendarExport()
        exportStatus.value = { enabled: false, url: null }
        notice.value = '旧导出地址已撤销'
      } catch (e) {
        error.value = e instanceof Error ? e.message : '撤销导出地址失败'
      }
    },
  })
}

function copyExportUrl() {
  if (!exportUrl.value) return
  uni.setClipboardData({
    data: exportUrl.value,
    success: () => { notice.value = '导出地址已复制' },
    fail: () => { error.value = '复制失败，请长按地址手动复制' },
  })
}

function formatRefreshed(value: string | null) {
  return value ? dayjs(`${value}Z`).format('YYYY-MM-DD HH:mm') : '尚未刷新'
}
</script>

<template>
  <view v-if="open" class="mask" @tap="emit('close')">
    <view class="sheet" @tap.stop>
      <view class="sheet-head">
        <text class="sheet-title">订阅与导出</text>
        <text class="close" @tap="emit('close')">✕</text>
      </view>

      <scroll-view scroll-y class="sheet-body">
        <text v-if="error" class="message error">{{ error }}</text>
        <text v-if="notice" class="message notice">{{ notice }}</text>

        <view class="group">
          <text class="group-title">{{ editingId ? '编辑订阅' : '添加 ICS 订阅' }}</text>
          <input v-model="form.name" class="input" maxlength="100" placeholder="订阅名称（如：工作日历）" />
          <input v-model="form.url" class="input" maxlength="2000" placeholder="https://example.com/calendar.ics" />
          <view class="form-line">
            <view class="color-row">
              <view
                v-for="item in COLOR_OPTIONS"
                :key="item"
                :class="['color-dot', form.color === item ? 'active' : '']"
                :style="{ background: item }"
                @tap="form.color = item"
              ></view>
            </view>
            <view class="enable-row">
              <text class="enable-label">显示</text>
              <switch :checked="form.enabled" color="#4772fa" @change="form.enabled = $event.detail.value" />
            </view>
          </view>
          <view class="form-actions">
            <view v-if="editingId" class="ghost-btn" @tap="resetForm">取消编辑</view>
            <view :class="['primary-btn', saving ? 'disabled' : '']" @tap="saving ? null : submit()">
              {{ saving ? '保存中…' : editingId ? '保存修改' : '添加订阅' }}
            </view>
          </view>
        </view>

        <view class="group">
          <text class="group-title">已有订阅</text>
          <text v-if="loading" class="hint">正在加载…</text>
          <text v-else-if="!subscriptions.length" class="hint">暂无外部日历订阅</text>
          <template v-else>
            <view v-for="item in subscriptions" :key="item.id" class="sub-item">
              <view class="sub-main">
                <view class="dot" :style="{ background: item.color }"></view>
                <view class="sub-info">
                  <text class="sub-name">{{ item.name }}</text>
                  <text class="sub-meta">上次刷新：{{ formatRefreshed(item.lastRefreshedAt) }}</text>
                  <text v-if="item.lastError" class="sub-error">{{ item.lastError }}</text>
                </view>
              </view>
              <view class="sub-actions">
                <text class="action" @tap="toggle(item)">{{ item.enabled ? '停用' : '启用' }}</text>
                <text class="action" @tap="refreshingId === item.id ? null : refresh(item)">
                  {{ refreshingId === item.id ? '刷新中…' : '刷新' }}
                </text>
                <text class="action" @tap="edit(item)">编辑</text>
                <text class="action danger" @tap="remove(item)">取消订阅</text>
              </view>
            </view>
          </template>
        </view>

        <view class="group">
          <text class="group-title">导出本站日程</text>
          <text class="hint">包含任务、习惯、纪念日和课程，不导出专注记录及外部订阅。</text>
          <view v-if="!exportStatus.enabled" class="form-actions">
            <view class="primary-btn" @tap="enableExport">生成导出地址</view>
          </view>
          <template v-else>
            <text class="export-url" selectable>{{ exportUrl }}</text>
            <view class="form-actions">
              <view class="ghost-btn" @tap="copyExportUrl">复制地址</view>
              <view class="ghost-btn danger" @tap="revokeExport">撤销旧地址</view>
            </view>
          </template>
        </view>
      </scroll-view>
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
  z-index: 99;
  display: flex;
  align-items: flex-end;
  justify-content: center;
  background: rgba(0, 0, 0, 0.35);
}

.sheet {
  width: 100%;
  max-height: 88vh;
  display: flex;
  flex-direction: column;
  padding: 16px 18px 0;
  background: #ffffff;
  border-radius: 16px 16px 0 0;
}

.sheet-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding-bottom: 10px;
  border-bottom: 1px solid #f0f2f5;
}

.sheet-title {
  font-size: 16px;
  font-weight: 600;
  color: #202124;
}

.close {
  font-size: 16px;
  color: #9aa0a6;
  padding: 2px 4px;
}

.sheet-body {
  flex: 1;
  max-height: 72vh;
  padding: 4px 0 26px;
}

.message {
  display: block;
  margin-top: 10px;
  padding: 8px 10px;
  border-radius: 8px;
  font-size: 12px;
}

.message.error {
  background: #fdecec;
  color: #e05c5c;
}

.message.notice {
  background: #eef2ff;
  color: #4772fa;
}

.group {
  padding: 12px 0;
  border-bottom: 1px solid #f4f6f8;
}

.group:last-of-type {
  border-bottom: none;
}

.group-title {
  display: block;
  margin-bottom: 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: #202124;
}

.input {
  width: 100%;
  height: 42px;
  margin-bottom: 8px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13px;
  color: #202124;
}

.form-line {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 10px;
  margin: 4px 0 10px;
}

.color-row {
  display: flex;
  align-items: center;
  gap: 8px;
}

.color-dot {
  width: 22px;
  height: 22px;
  border-radius: 50%;
  border: 2px solid transparent;
}

.color-dot.active {
  border-color: #ffffff;
  box-shadow: 0 0 0 2px #4772fa;
}

.enable-row {
  display: flex;
  align-items: center;
  gap: 6px;
}

.enable-label {
  font-size: 12px;
  color: #5f6368;
}

.form-actions {
  display: flex;
  justify-content: flex-end;
  gap: 8px;
}

.primary-btn {
  padding: 8px 18px;
  border-radius: 9px;
  background: #4772fa;
  color: #ffffff;
  font-size: 13px;
}

.primary-btn.disabled {
  opacity: 0.6;
}

.ghost-btn {
  padding: 8px 16px;
  border-radius: 9px;
  background: #f5f6f8;
  color: #5f6368;
  font-size: 13px;
}

.ghost-btn.danger {
  color: #e05c5c;
}

.hint {
  display: block;
  font-size: 12px;
  color: #9aa0a6;
  line-height: 1.5;
}

.sub-item {
  padding: 10px 0;
  border-bottom: 1px solid #f4f6f8;
}

.sub-item:last-child {
  border-bottom: none;
}

.sub-main {
  display: flex;
  align-items: flex-start;
  gap: 8px;
}

.dot {
  flex: 0 0 auto;
  width: 8px;
  height: 8px;
  margin-top: 5px;
  border-radius: 50%;
}

.sub-info {
  flex: 1;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 2px;
}

.sub-name {
  font-size: 13.5px;
  color: #202124;
}

.sub-meta {
  font-size: 11px;
  color: #9aa0a6;
}

.sub-error {
  font-size: 11px;
  color: #e05c5c;
  word-break: break-all;
}

.sub-actions {
  display: flex;
  flex-wrap: wrap;
  gap: 14px;
  margin-top: 8px;
  padding-left: 16px;
}

.action {
  font-size: 12px;
  color: #4772fa;
}

.action.danger {
  color: #e05c5c;
}

.export-url {
  display: block;
  margin-top: 8px;
  padding: 9px 10px;
  border-radius: 8px;
  background: #f7f8fa;
  font-size: 11px;
  color: #5f6368;
  word-break: break-all;
}
</style>