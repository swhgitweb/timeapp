package com.focus.mobile.ui.calendar

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.focus.mobile.data.Repo
import com.focus.mobile.data.model.CalendarDailyVo
import com.focus.mobile.data.model.CalendarEventReq
import com.focus.mobile.data.model.CalendarEventVo
import com.focus.mobile.data.toUserMessage
import com.focus.mobile.util.isoOf
import com.focus.mobile.util.localDateTime
import com.focus.mobile.util.startOfDayIso
import com.focus.mobile.util.startOfNextDayIso
import com.focus.mobile.util.today
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

class CalendarViewModel : ViewModel() {

    var month by mutableStateOf(YearMonth.now())
        private set
    var selectedDate by mutableStateOf(today())
        private set

    var dailyCounts by mutableStateOf<Map<String, CalendarDailyVo>>(emptyMap())
        private set
    var monthEvents by mutableStateOf<List<CalendarEventVo>>(emptyList())
        private set

    var loading by mutableStateOf(false)
        private set
    var error by mutableStateOf<String?>(null)
        private set
    var message by mutableStateOf<String?>(null)

    var creating by mutableStateOf(false)
    var detail by mutableStateOf<CalendarEventVo?>(null)

    /** 当前选中日的事件（按开始时间排序） */
    val selectedEvents: List<CalendarEventVo>
        get() {
            val dayStart = selectedDate.atStartOfDay()
            val dayEnd = dayStart.plusDays(1)
            return monthEvents.filter { ev ->
                val s = localDateTime(ev.startAt) ?: return@filter false
                val e = localDateTime(ev.endAt) ?: s
                s < dayEnd && (e.isAfter(dayStart) || e.isEqual(dayStart))
            }.sortedBy { it.startAt }
        }

    fun load() {
        viewModelScope.launch {
            loading = true
            error = null
            try {
                val first = month.atDay(1)
                val last = month.atEndOfMonth()
                val from = startOfDayIso(first.minusDays(7))
                val to = startOfDayIso(last.plusDays(8))
                monthEvents = Repo.calendarEvents(from, to)
                dailyCounts = Repo.calendarDaily(from, to).associateBy { it.date }
            } catch (e: Exception) {
                error = e.toUserMessage()
            } finally {
                loading = false
            }
        }
    }

    fun prevMonth() {
        month = month.minusMonths(1)
        load()
    }

    fun nextMonth() {
        month = month.plusMonths(1)
        load()
    }

    fun goToday() {
        month = YearMonth.now()
        selectedDate = today()
        load()
    }

    fun select(date: LocalDate) {
        selectedDate = date
    }

    fun create(title: String, date: LocalDate, start: LocalTime, end: LocalTime) {
        viewModelScope.launch {
            try {
                Repo.createEvent(
                    CalendarEventReq(
                        kind = "course",
                        title = title.trim().take(200),
                        startAt = isoOf(date, start),
                        endAt = isoOf(date, end),
                    ),
                )
                creating = false
                selectedDate = date
                month = YearMonth.from(date)
                message = "日程已创建"
                load()
            } catch (e: Exception) {
                message = e.toUserMessage()
            }
        }
    }

    fun delete(event: CalendarEventVo) {
        viewModelScope.launch {
            try {
                Repo.deleteEvent(event.id, event.version)
                detail = null
                message = "已删除"
                load()
            } catch (e: Exception) {
                message = e.toUserMessage()
            }
        }
    }

    fun clearMessage() {
        message = null
    }
}
