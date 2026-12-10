/** 筛选与显示：清单可见性、事件类型、农历节假日与每周起始日 */
<script setup lang="ts">
import { computed } from 'vue'
import { CALENDAR_KIND_LABELS, type CalendarKind } from '../api/calendar'
import { useCalendarStore } from '../stores/calendar'

const props = defineProps<{ open: boolean }>()
const emit = defineEmits<{ close: [] }>()

const store = useCalendarStore()

const activeLists = computed(() => store.lists.filter((list) => !list.archived))
const kindOptions = (['task', 'habit', 'anniversary', 'course', 'ics'] as CalendarKind[]).map((value) => ({
  value,
  label: CALENDAR_KIND_LABELS[value],
}))
const weekIndex = computed(() => (store.settings.weekStart === 1 ? 0 : 1))

function isListVisible(id: number): boolean {
  const visible = store.settings.visibleListIds
  return visible.length === 0 || visible.includes(id)
}

function toggleListFilter(id: number) {
  if (store.settingsSaving) return
  void store.toggleList(id)
}

function showAllLists() {
  if (store.settingsSaving) return
  store.clearSelection()
  void store.saveSettings({ visibleListIds: [] }, true)
}

function toggleKind(kind: CalendarKind) {
  if (store.settingsSaving) return
  const current = store.settings.visibleKinds.filter((item) => item !== 'focus')
  const next = current.includes(kind) ? current.filter((item) => item !== kind) : [...current, kind]
  void store.setVisibleKinds(next)
}

function toggleBoolean(key: 'showFocus' | 'showLunar' | 'showHolidays') {
  if (store.settingsSaving) return
  store.clearSelection()
  void store.saveSettings({ [key]: !store.settings[key] }, true)
}

function onWeekStart(event: { detail: { value: number | string } }) {
  const weekStart = Number(event.detail.value) === 0 ? 1 : 0
  void store.saveSettings({ weekStart }, true)
}
</script>

<template>
  <view v-if="open" class="mask" @tap="emit('close')">
    <view class="sheet" @tap.stop>
      <view class="sheet-head">
        <text class="sheet-title">筛选与显示</text>
        <text class="close" @tap="emit('close')">✕</text>
      </view>

      <scroll-view scroll-y class="sheet-body">
        <view class="group">
          <view class="group-head">
            <text class="group-title">清单筛选</text>
            <text class="group-link" @tap="showAllLists">全部显示</text>
          </view>
          <view v-if="!activeLists.length" class="hint">暂无清单，可到「我的」页创建</view>
          <view v-else class="chip-wrap">
            <view
              v-for="list in activeLists"
              :key="list.id"
              :class="['chip', isListVisible(list.id) ? 'active' : '']"
              @tap="toggleListFilter(list.id)"
            >
              <view class="dot" :style="{ background: list.color }"></view>
              <text>{{ list.name }}</text>
            </view>
          </view>
        </view>

        <view class="group">
          <text class="group-title">事件类型</text>
          <view class="chip-wrap">
            <view
              v-for="kind in kindOptions"
              :key="kind.value"
              :class="['chip', store.settings.visibleKinds.includes(kind.value) ? 'active' : '']"
              @tap="toggleKind(kind.value)"
            >
              <text>{{ kind.label }}</text>
            </view>
          </view>
        </view>

        <view class="group">
          <text class="group-title">显示内容</text>
          <view class="switch-row">
            <text class="switch-label">专注记录</text>
            <switch :checked="store.settings.showFocus" :disabled="store.settingsSaving" color="#4772fa" @change="toggleBoolean('showFocus')" />
          </view>
          <view class="switch-row">
            <text class="switch-label">农历</text>
            <switch :checked="store.settings.showLunar" :disabled="store.settingsSaving" color="#4772fa" @change="toggleBoolean('showLunar')" />
          </view>
          <view class="switch-row">
            <text class="switch-label">节假日</text>
            <switch :checked="store.settings.showHolidays" :disabled="store.settingsSaving" color="#4772fa" @change="toggleBoolean('showHolidays')" />
          </view>
        </view>

        <view class="group">
          <text class="group-title">每周起始日</text>
          <picker :range="['周一', '周日']" :value="weekIndex" :disabled="store.settingsSaving" @change="onWeekStart">
            <view class="picker-value">{{ store.settings.weekStart === 1 ? '周一' : '周日' }}<text class="arrow">›</text></view>
          </picker>
        </view>

        <text v-if="store.settingsSaving" class="saving">正在保存设置…</text>
        <text v-if="store.actionError" class="error">{{ store.actionError }}</text>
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
  max-height: 86vh;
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
  max-height: 70vh;
  padding: 4px 0 24px;
}

.group {
  padding: 12px 0;
  border-bottom: 1px solid #f4f6f8;
}

.group:last-of-type {
  border-bottom: none;
}

.group-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
}

.group-title {
  display: block;
  margin-bottom: 8px;
  font-size: 12.5px;
  font-weight: 600;
  color: #202124;
}

.group-link {
  font-size: 12px;
  color: #4772fa;
}

.chip-wrap {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
}

.chip {
  display: flex;
  align-items: center;
  gap: 5px;
  padding: 6px 12px;
  border-radius: 999px;
  background: #f5f6f8;
  font-size: 12px;
  color: #5f6368;
}

.chip.active {
  background: #eef2ff;
  color: #4772fa;
}

.dot {
  width: 7px;
  height: 7px;
  border-radius: 50%;
}

.switch-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 4px 0;
}

.switch-label {
  font-size: 13px;
  color: #202124;
}

.picker-value {
  display: flex;
  align-items: center;
  justify-content: space-between;
  height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 13.5px;
  color: #202124;
}

.arrow {
  color: #c4c8ce;
  font-size: 16px;
}

.hint {
  font-size: 12px;
  color: #9aa0a6;
}

.saving {
  display: block;
  padding-top: 10px;
  font-size: 11.5px;
  color: #9aa0a6;
}

.error {
  display: block;
  padding-top: 10px;
  font-size: 12px;
  color: #e05c5c;
}
</style>