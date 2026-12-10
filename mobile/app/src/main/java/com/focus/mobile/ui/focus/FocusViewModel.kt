package com.focus.mobile.ui.focus

import android.app.Application
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.focus.mobile.data.ApiException
import com.focus.mobile.data.Repo
import com.focus.mobile.data.model.FocusHabit
import com.focus.mobile.data.model.FocusTask
import com.focus.mobile.data.model.SessionCreateReq
import com.focus.mobile.data.toUserMessage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.UUID

enum class Phase { Idle, Running, Paused }
enum class TimerMode { Countup, Countdown }

data class SavedInfo(val durationSec: Long, val status: String, val taskTitle: String)

/** 与 Web 端 timer store 等价的计时内核；状态变化即时持久化，进程被杀后可恢复 */
class FocusViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs: SharedPreferences = app.getSharedPreferences("focus_timer", Application.MODE_PRIVATE)

    var phase by mutableStateOf(Phase.Idle)
        private set
    var mode by mutableStateOf(TimerMode.Countdown)
        private set
    var presetSec by mutableLongStateOf(1500L)
        private set

    var taskTitle by mutableStateOf("")
    var note by mutableStateOf("")
    var taskId by mutableStateOf<Long?>(null)
        private set
    var habitId by mutableStateOf<Long?>(null)
        private set

    var tasks by mutableStateOf<List<FocusTask>>(emptyList())
        private set
    var habits by mutableStateOf<List<FocusHabit>>(emptyList())
        private set

    var saving by mutableStateOf(false)
        private set
    var message by mutableStateOf<String?>(null)
    var lastSaved by mutableStateOf<SavedInfo?>(null)

    /** 今日累计专注秒数 */
    var todaySec by mutableLongStateOf(0L)
        private set

    private var nowMs by mutableLongStateOf(System.currentTimeMillis())
    private var startedAtMs = 0L
    private var pausedAtMs: Long? = null
    private var pausedTotalMs = 0L
    private var clientId = ""

    /** 已专注毫秒：当前时刻 − 开始 − 累计暂停（只用时间戳，不做累加误差） */
    val elapsedMs: Long
        get() {
            if (phase == Phase.Idle) return 0
            val end = pausedAtMs ?: nowMs
            return (end - startedAtMs - pausedTotalMs).coerceAtLeast(0)
        }

    val remainingMs: Long
        get() = if (mode == TimerMode.Countdown) (presetSec * 1000 - elapsedMs).coerceAtLeast(0) else 0

    val displayMs: Long
        get() = when {
            phase == Phase.Idle && mode == TimerMode.Countdown -> presetSec * 1000
            phase == Phase.Idle -> 0
            mode == TimerMode.Countdown -> remainingMs
            else -> elapsedMs
        }

    val progress: Float
        get() = if (mode == TimerMode.Countdown) {
            val total = presetSec * 1000f
            if (total <= 0f) 0f else (displayMs / total).coerceIn(0f, 1f)
        } else {
            val goal = presetSec * 1000f
            if (goal <= 0f) 0f else (elapsedMs / goal).coerceIn(0f, 1f)
        }

    init {
        restore()
        viewModelScope.launch {
            while (true) {
                delay(250)
                if (phase == Phase.Running) {
                    nowMs = System.currentTimeMillis()
                    if (mode == TimerMode.Countdown && remainingMs <= 0) autoFinish()
                }
            }
        }
    }

    fun loadOptions() {
        viewModelScope.launch {
            runCatching { Repo.tasks().filter { !it.completed } }.onSuccess { tasks = it }
            runCatching { Repo.habits().filter { !it.archived } }.onSuccess { habits = it }
        }
        loadToday()
    }

    fun loadToday() {
        viewModelScope.launch {
            val start = com.focus.mobile.util.startOfDayIso(java.time.LocalDate.now())
            val end = com.focus.mobile.util.startOfNextDayIso(java.time.LocalDate.now())
            runCatching { Repo.summary(start, end) }.onSuccess { todaySec = it.totalSec }
        }
    }

    fun chooseMode(next: TimerMode) {
        if (phase != Phase.Idle) return
        mode = next
        persist()
    }

    fun setPreset(sec: Long) {
        if (phase != Phase.Idle) return
        presetSec = sec.coerceIn(60L, 180L * 60)
        persist()
    }

    fun associateTask(task: FocusTask?) {
        if (phase != Phase.Idle) return
        taskId = task?.id
        habitId = null
        taskTitle = task?.title ?: ""
        persist()
    }

    fun associateHabit(habit: FocusHabit?) {
        if (phase != Phase.Idle) return
        habitId = habit?.id
        taskId = null
        taskTitle = habit?.name ?: ""
        persist()
    }

    fun clearAssociation() {
        if (phase != Phase.Idle) return
        taskId = null
        habitId = null
        taskTitle = ""
        persist()
    }

    fun start() {
        if (phase != Phase.Idle || saving) return
        clientId = UUID.randomUUID().toString()
        startedAtMs = System.currentTimeMillis()
        pausedAtMs = null
        pausedTotalMs = 0
        nowMs = startedAtMs
        phase = Phase.Running
        persist()
    }

    fun pause() {
        if (phase != Phase.Running) return
        pausedAtMs = System.currentTimeMillis()
        phase = Phase.Paused
        persist()
    }

    fun resume() {
        if (phase != Phase.Paused) return
        pausedTotalMs += System.currentTimeMillis() - (pausedAtMs ?: System.currentTimeMillis())
        pausedAtMs = null
        nowMs = System.currentTimeMillis()
        phase = Phase.Running
        persist()
    }

    /** 手动结束：倒计时提前结束视为中断，正计时结束视为完成 */
    fun finish() {
        if (phase == Phase.Idle) return
        val endMs = pausedAtMs ?: System.currentTimeMillis()
        val durationSec = ((endMs - startedAtMs - pausedTotalMs) / 1000).coerceAtLeast(0)
        if (durationSec < 1) {
            resetTimer()
            clearPersist()
            return
        }
        val status = if (mode == TimerMode.Countdown && remainingMs > 0) "aborted" else "completed"
        submit(endMs, durationSec, status)
    }

    fun discard() {
        resetTimer()
        clearPersist()
        message = "本次未记录"
    }

    private fun autoFinish() {
        if (phase == Phase.Idle || saving) return
        val pausedSec = pausedTotalMs / 1000
        val endedMs = startedAtMs + presetSec * 1000 + pausedSec * 1000
        submit(endedMs, presetSec, "completed")
    }

    private fun submit(endMs: Long, durationSec: Long, status: String) {
        val payload = SessionCreateReq(
            clientId = clientId.ifEmpty { UUID.randomUUID().toString() },
            taskTitle = taskTitle.trim().take(100),
            taskId = taskId,
            habitId = habitId,
            note = note.trim().take(2000),
            mode = if (mode == TimerMode.Countdown) "countdown" else "countup",
            plannedSec = if (mode == TimerMode.Countdown) presetSec else null,
            startedAt = java.time.Instant.ofEpochMilli(startedAtMs).toString(),
            endedAt = java.time.Instant.ofEpochMilli(endMs).toString(),
            durationSec = durationSec,
            pausedSec = pausedTotalMs / 1000,
            status = status,
            source = "timer",
        )
        viewModelScope.launch {
            saving = true
            try {
                Repo.createSession(payload)
                lastSaved = SavedInfo(durationSec, status, payload.taskTitle)
                message = if (status == "completed") "已记录 ${durationSec / 60} 分钟" else "已记录中断 ${durationSec / 60} 分钟"
                resetTimer()
                clearPersist()
                loadToday()
            } catch (e: Exception) {
                message = "保存失败：${e.toUserMessage()}"
                phase = Phase.Idle
                pausedAtMs = null
            } finally {
                saving = false
            }
        }
    }

    private fun resetTimer() {
        phase = Phase.Idle
        startedAtMs = 0
        pausedAtMs = null
        pausedTotalMs = 0
        clientId = ""
        nowMs = System.currentTimeMillis()
    }

    // ---------- 持久化 ----------

    private fun persist() {
        if (phase == Phase.Idle) return
        prefs.edit()
            .putString("phase", phase.name)
            .putString("mode", mode.name)
            .putLong("presetSec", presetSec)
            .putLong("startedAt", startedAtMs)
            .putLong("pausedAt", pausedAtMs ?: -1L)
            .putLong("pausedTotal", pausedTotalMs)
            .putString("taskTitle", taskTitle)
            .putLong("taskId", taskId ?: -1L)
            .putLong("habitId", habitId ?: -1L)
            .putString("note", note)
            .putString("clientId", clientId)
            .apply()
    }

    private fun clearPersist() {
        prefs.edit().clear().apply()
    }

    private fun restore() {
        val savedPhase = prefs.getString("phase", null) ?: return
        phase = runCatching { Phase.valueOf(savedPhase) }.getOrDefault(Phase.Idle)
        mode = runCatching { TimerMode.valueOf(prefs.getString("mode", "Countdown")!!) }
            .getOrDefault(TimerMode.Countdown)
        presetSec = prefs.getLong("presetSec", 1500L)
        startedAtMs = prefs.getLong("startedAt", 0L)
        val pausedAt = prefs.getLong("pausedAt", -1L)
        pausedAtMs = if (pausedAt >= 0) pausedAt else null
        pausedTotalMs = prefs.getLong("pausedTotal", 0L)
        taskTitle = prefs.getString("taskTitle", "") ?: ""
        val savedTaskId = prefs.getLong("taskId", -1L)
        taskId = if (savedTaskId >= 0) savedTaskId else null
        val savedHabitId = prefs.getLong("habitId", -1L)
        habitId = if (savedHabitId >= 0) savedHabitId else null
        note = prefs.getString("note", "") ?: ""
        clientId = prefs.getString("clientId", "") ?: ""
        nowMs = System.currentTimeMillis()

        // 暂停状态恢复：把离开这段时间补进累计暂停，保持暂停时的读数
        if (pausedAtMs != null) {
            pausedTotalMs += (nowMs - (pausedAtMs ?: nowMs)).coerceAtLeast(0)
            pausedAtMs = nowMs
        }
        // 倒计时已到期：按完成补记
        if (mode == TimerMode.Countdown && nowMs - startedAtMs - pausedTotalMs >= presetSec * 1000) {
            autoFinish()
        }
    }

    fun clearMessage() {
        message = null
    }
}
