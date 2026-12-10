package com.focus.mobile.ui.stats

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.mobile.data.Repo
import com.focus.mobile.data.model.DailyVo
import com.focus.mobile.data.model.SummaryVo
import com.focus.mobile.data.model.TaskStatVo
import com.focus.mobile.data.toUserMessage
import com.focus.mobile.util.startOfDayIso
import com.focus.mobile.util.startOfNextDayIso
import com.focus.mobile.util.today
import kotlinx.coroutines.launch
import java.time.LocalDate

enum class StatsRange(val label: String) {
    Week("本周"), Month("本月"), All("全部")
}

class StatsViewModel : ViewModel() {

    var range by mutableStateOf(StatsRange.Week)
        private set
    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set

    var summary by mutableStateOf(SummaryVo())
        private set
    var daily by mutableStateOf<List<DailyVo>>(emptyList())
        private set
    var byTask by mutableStateOf<List<TaskStatVo>>(emptyList())
        private set

    private var loaded = false

    fun chooseRange(next: StatsRange) {
        if (next == range && loaded) return
        range = next
        load()
    }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val today = today()
                val (from, to) = when (range) {
                    StatsRange.Week -> {
                        val monday = today.minusDays((today.dayOfWeek.value - 1).toLong())
                        monday to monday.plusDays(7)
                    }
                    StatsRange.Month -> today.withDayOfMonth(1) to today.withDayOfMonth(1).plusMonths(1)
                    StatsRange.All -> null to null
                }
                val fromIso = from?.let { startOfDayIso(it) }
                val toIso = to?.let { startOfDayIso(it) }

                summary = Repo.summary(fromIso, toIso)
                byTask = Repo.byTask(fromIso, toIso)

                daily = if (from == null || to == null) {
                    Repo.daily(startOfDayIso(today.minusDays(29)), startOfNextDayIso(today))
                } else {
                    fillMissingDays(Repo.daily(startOfDayIso(from), startOfDayIso(to)), from, to)
                }
                loaded = true
            } catch (e: Exception) {
                error = e.toUserMessage()
            } finally {
                loading = false
            }
        }
    }

    /** 后端只返回有数据的日期，这里补齐成连续日期方便画柱状图 */
    private fun fillMissingDays(raw: List<DailyVo>, from: LocalDate, to: LocalDate): List<DailyVo> {
        val map = raw.associateBy { it.date }
        val out = mutableListOf<DailyVo>()
        var cursor = from
        while (cursor.isBefore(to)) {
            out += map[cursor.toString()] ?: DailyVo(date = cursor.toString())
            cursor = cursor.plusDays(1)
        }
        return out
    }
}
