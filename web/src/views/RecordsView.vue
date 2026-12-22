<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import dayjs from 'dayjs'
import {
  batchDeleteSessions,
  clearSessions,
  deleteSession,
  getSession,
  listSessions,
  type SessionVO,
} from '../api/session'
import { fmtDateCN, fmtDuration, todayStr, weekStartStr } from '../utils/date'
import { useAutoRefresh } from '../composables/useAutoRefresh'
import SessionItem from '../components/SessionItem.vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'
import SessionEditDialog from '../components/SessionEditDialog.vue'

const route = useRoute()
const router = useRouter()

// ---------- 范围筛选 ----------
const RANGES = [
  { key: 'today', label: '今天' },
  { key: 'week', label: '本周' },
  { key: 'month', label: '本月' },
  { key: 'all', label: '全部' },
] as const

type RangeKey = (typeof RANGES)[number]['key']

const range = ref<RangeKey>('all')

/** 当前范围对应的查询参数；全部范围不传时间条件 */
const rangeParams = computed<{ from?: string; to?: string }>(() => {
  const today = dayjs().format('YYYY-MM-DD')
  if (range.value === 'today') return { from: today, to: today }
  if (range.value === 'week') return { from: weekStartStr(), to: today }
  if (range.value === 'month') return { from: dayjs().startOf('month').format('YYYY-MM-DD'), to: today }
  return {}
})

const rangeLabel = computed(() => RANGES.find((item) => item.key === range.value)?.label ?? '全部')

// ---------- 数据 ----------
const sessions = ref<SessionVO[]>([])
const loading = ref(true)
const loadError = ref('')
const notice = ref('')

async function loadAll(silent = false) {
  if (!silent) {
    loading.value = true
    loadError.value = ''
  }
  try {
    sessions.value = await listSessions({ ...rangeParams.value, limit: 500 })
    loadError.value = ''
  } catch (e) {
    if (!silent) loadError.value = e instanceof Error ? e.message : '加载失败'
  } finally {
    if (!silent) loading.value = false
  }
}

function switchRange(key: RangeKey) {
  if (range.value === key) return
  range.value = key
  selectedIds.value = []
  notice.value = ''
  void loadAll()
}

onMounted(async () => {
  await loadAll()
  const id = Number(route.query.edit)
  if (!Number.isInteger(id) || id <= 0) return
  try {
    openEdit(await getSession(id))
  } catch (e) {
    loadError.value = e instanceof Error ? e.message : '无法打开这条专注记录'
  }
})

// 多端同步：其他端新增/删除记录后自动刷新（编辑中不打断）
useAutoRefresh(async () => {
  if (editorOpen.value || pendingRemove.value) return
  await loadAll(true)
})

// ---------- 补记 / 编辑 ----------
const editorOpen = ref(false)
const editing = ref<SessionVO | null>(null)

function openCreate() {
  editing.value = null
  editorOpen.value = true
}

function openEdit(session: SessionVO) {
  editing.value = session
  editorOpen.value = true
}

function closeEditor() {
  editorOpen.value = false
  editing.value = null
  if (route.query.edit !== undefined) {
    const query = { ...route.query }
    delete query.edit
    void router.replace({ query })
  }
}

async function onEditorSaved() {
  closeEditor()
  await loadAll()
}

// ---------- 列表按日分组 ----------
const groups = computed(() => {
  const today = todayStr()
  const yesterday = dayjs().subtract(1, 'day').format('YYYY-MM-DD')
  const map = new Map<string, SessionVO[]>()
  for (const s of sessions.value) {
    const arr = map.get(s.sessionDate) ?? []
    arr.push(s)
    map.set(s.sessionDate, arr)
  }
  return [...map.entries()].map(([date, items]) => ({
    date,
    label: date === today ? '今天' : date === yesterday ? '昨天' : fmtDateCN(date),
    items,
  }))
})

const isEmpty = computed(() => !loading.value && !loadError.value && sessions.value.length === 0)
const countText = computed(() =>
  loading.value ? '正在加载…' : `共 ${sessions.value.length} 条记录 · ${rangeLabel.value}`,
)

// ---------- 删除（软删除，二次确认） ----------
const pendingRemove = ref<SessionVO | null>(null)
const removing = ref(false)

function askRemove(session: SessionVO) {
  pendingRemove.value = session
}

async function confirmRemove() {
  if (!pendingRemove.value) return
  removing.value = true
  try {
    await deleteSession(pendingRemove.value.id)
    pendingRemove.value = null
    await loadAll()
  } catch (e) {
    loadError.value = e instanceof Error ? e.message : '删除失败'
  } finally {
    removing.value = false
  }
}

// ---------- 批量管理 ----------
const selectionMode = ref(false)
const selectedIds = ref<number[]>([])
const submitting = ref(false)
const confirmBatchDelete = ref(false)
const confirmClear = ref(false)

const allSelected = computed(
  () => sessions.value.length > 0 && selectedIds.value.length === sessions.value.length,
)

function toggleSelectionMode() {
  selectionMode.value = !selectionMode.value
  selectedIds.value = []
  notice.value = ''
}

function toggleItem(session: SessionVO) {
  const index = selectedIds.value.indexOf(session.id)
  if (index >= 0) selectedIds.value.splice(index, 1)
  else selectedIds.value.push(session.id)
}

function toggleAll() {
  selectedIds.value = allSelected.value ? [] : sessions.value.map((item) => item.id)
}

async function runBatchDelete() {
  if (!selectedIds.value.length) return
  submitting.value = true
  try {
    const count = await batchDeleteSessions([...selectedIds.value])
    confirmBatchDelete.value = false
    selectedIds.value = []
    notice.value = `已删除 ${count} 条记录`
    await loadAll()
  } catch (e) {
    loadError.value = e instanceof Error ? e.message : '批量删除失败'
  } finally {
    submitting.value = false
  }
}

async function runClear() {
  submitting.value = true
  try {
    const count = await clearSessions(rangeParams.value)
    confirmClear.value = false
    selectionMode.value = false
    selectedIds.value = []
    notice.value = `已清空${rangeLabel.value} ${count} 条记录`
    await loadAll()
  } catch (e) {
    loadError.value = e instanceof Error ? e.message : '清空失败'
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="page records-page">
    <header class="page-head">
      <div>
        <h1>专注记录</h1>
        <p class="head-sub">{{ countText }} · 回顾每一次专注</p>
      </div>
      <div class="toolbar">
        <button
          class="ghost-btn small"
          :class="{ active: selectionMode }"
          @click="toggleSelectionMode"
        >{{ selectionMode ? '退出管理' : '管理' }}</button>
        <button class="primary-btn" @click="openCreate">
          <svg viewBox="0 0 24 24" width="14" height="14" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round"><path d="M12 5v14M5 12h14" /></svg>
          补记专注
        </button>
      </div>
    </header>

    <div class="page-body records-body">
      <div class="range-row">
        <button
          v-for="item in RANGES"
          :key="item.key"
          class="range-chip"
          :class="{ active: range === item.key }"
          @click="switchRange(item.key)"
        >{{ item.label }}</button>
        <span v-if="notice" class="range-notice">{{ notice }}</span>
      </div>

      <section v-if="selectionMode" class="card batch-panel">
        <div class="batch-head">
          <label class="check-all">
            <input type="checkbox" :checked="allSelected" @change="toggleAll" />
            全选（已选 {{ selectedIds.length }} / {{ sessions.length }}）
          </label>
          <div class="batch-actions">
            <button
              class="ghost-btn small danger-text"
              :disabled="!selectedIds.length || submitting"
              @click="confirmBatchDelete = true"
            >批量删除</button>
            <button
              class="ghost-btn small danger-text"
              :disabled="submitting"
              @click="confirmClear = true"
            >清空{{ rangeLabel }}</button>
          </div>
        </div>
      </section>

      <div v-if="loadError" class="card error-card">
        <p>{{ loadError }}</p>
        <button class="btn" @click="loadAll">重试</button>
      </div>

      <template v-else>
        <div v-if="loading" class="muted empty-hint">加载中…</div>

        <div v-else-if="isEmpty" class="card empty-card">
          <p class="muted">{{ range === 'all' ? '还没有记录，去专注一次吧' : `${rangeLabel}还没有记录` }}</p>
          <RouterLink to="/" class="btn btn-primary">去专注</RouterLink>
        </div>

        <div v-else class="card records-card">
          <div v-for="g in groups" :key="g.date" class="group">
            <div class="group-label">{{ g.label }}</div>
            <SessionItem
              v-for="s in g.items"
              :key="s.id"
              :session="s"
              :selectable="selectionMode"
              :selected="selectedIds.includes(s.id)"
              @edit="openEdit"
              @remove="askRemove"
              @toggle="toggleItem"
            />
          </div>
        </div>
      </template>
    </div>

    <SessionEditDialog
      :open="editorOpen"
      :session="editing"
      @close="closeEditor"
      @saved="onEditorSaved"
    />

    <!-- 删除确认 -->
    <ConfirmDialog
      :open="!!pendingRemove"
      title="删除这条记录？"
      :message="pendingRemove ? `${pendingRemove.taskTitle || '未关联'} · ${fmtDuration(pendingRemove.durationSec)}` : ''"
      confirm-text="删除"
      danger
      :loading="removing"
      @confirm="confirmRemove"
      @cancel="pendingRemove = null"
    />

    <!-- 批量删除确认 -->
    <ConfirmDialog
      :open="confirmBatchDelete"
      title="删除选中的记录？"
      :message="`将删除 ${selectedIds.length} 条专注记录，删除后统计会同步减少。`"
      confirm-text="删除"
      danger
      :loading="submitting"
      @confirm="runBatchDelete"
      @cancel="confirmBatchDelete = false"
    />

    <!-- 清空确认 -->
    <ConfirmDialog
      :open="confirmClear"
      title="清空记录？"
      :message="`将清空${rangeLabel}的 ${sessions.length} 条专注记录，删除后不可恢复。`"
      confirm-text="清空"
      danger
      :loading="submitting"
      @confirm="runClear"
      @cancel="confirmClear = false"
    />
  </main>
</template>

<style scoped>
.records-page {
  min-height: 100%;
}

.records-body {
  padding: 0 24px 28px;
  background: var(--bg-soft);
}

.range-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  padding: 14px 0 12px;
}

.range-chip {
  padding: 5px 14px;
  border: 1px solid var(--line);
  border-radius: 999px;
  background: #fff;
  color: var(--ink-2);
  font-size: 12px;
}

.range-chip.active {
  border-color: var(--accent);
  background: var(--accent-soft);
  color: var(--accent);
  font-weight: 600;
}

.range-notice {
  color: var(--success, #22a06b);
  font-size: 12px;
}

.batch-panel {
  margin-bottom: 12px;
  padding: 10px 16px;
}

.batch-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 10px;
}

.check-all {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--ink-2);
  font-size: 12.5px;
  cursor: pointer;
}

.batch-actions {
  display: flex;
  align-items: center;
  gap: 8px;
}

.danger-text {
  color: var(--danger);
}

.records-card {
  max-width: 900px;
  padding: 8px 18px 14px;
}

.group-label {
  padding: 12px 4px 4px;
  color: var(--muted);
  font-size: 11.5px;
  font-weight: 500;
}

.group + .group .group-label {
  border-top: 1px solid var(--line);
  margin-top: 8px;
}

.empty-hint {
  padding: 20px 0;
}

.empty-card {
  text-align: center;
  padding: 40px 24px;
}

.empty-card .btn {
  margin-top: 12px;
}

.error-card {
  text-align: center;
}

.error-card .btn {
  margin-top: 12px;
}

@media (max-width: 720px) {
  .records-body {
    padding: 0 16px 24px;
  }

  .records-card {
    padding: 6px 12px 10px;
  }
}
</style>
