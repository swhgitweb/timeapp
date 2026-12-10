package com.focus.mobile.data.model

/** 登录用户 */
data class UserVo(
    val id: Long = 0,
    val username: String = "",
    val displayName: String = "",
    val timezone: String = "Asia/Shanghai",
)

data class AuthStatusVo(
    val initialized: Boolean = false,
    val authenticated: Boolean = false,
    val user: UserVo? = null,
)

data class AuthReq(
    val username: String,
    val password: String,
    val displayName: String? = null,
    val timezone: String? = null,
)

/** 专注记录（后端时间字段为 ISO-8601 UTC） */
data class SessionVo(
    val id: Long = 0,
    val clientId: String = "",
    val taskId: Long? = null,
    val habitId: Long? = null,
    val taskTitle: String = "",
    val note: String = "",
    val mode: String = "countdown",
    val plannedSec: Long? = null,
    val startedAt: String = "",
    val endedAt: String = "",
    val durationSec: Long = 0,
    val pausedSec: Long = 0,
    val status: String = "completed",
    val source: String = "timer",
    val sessionDate: String = "",
    val version: Int = 1,
)

data class SessionCreateReq(
    val clientId: String,
    val taskTitle: String,
    val taskId: Long?,
    val habitId: Long?,
    val note: String,
    val mode: String,
    val plannedSec: Long?,
    val startedAt: String,
    val endedAt: String,
    val durationSec: Long,
    val pausedSec: Long,
    val status: String,
    val source: String,
)

data class SessionUpdateReq(
    val taskId: Long?,
    val habitId: Long?,
    val taskTitle: String,
    val note: String,
    val startedAt: String,
    val endedAt: String,
    val durationSec: Long,
    val pausedSec: Long,
    val version: Int,
)

data class FocusTask(
    val id: Long = 0,
    val title: String = "",
    val listId: Long? = null,
    val note: String = "",
    val completed: Boolean = false,
    val version: Int = 0,
)

data class FocusHabit(
    val id: Long = 0,
    val name: String = "",
    val color: String = "#4772fa",
    val archived: Boolean = false,
)

data class SummaryVo(
    val totalSec: Long = 0,
    val pomodoroCount: Int = 0,
    val abortedCount: Int = 0,
    val activeDays: Int = 0,
)

data class DailyVo(
    val date: String = "",
    val totalSec: Long = 0,
    val pomodoroCount: Int = 0,
)

data class TaskStatVo(
    val taskTitle: String = "",
    val totalSec: Long = 0,
    val pomodoroCount: Int = 0,
    val sessionCount: Int = 0,
)

/** 日历事件（含任务/习惯/课程/订阅/专注聚合） */
data class CalendarEventVo(
    val id: Long = 0,
    val eventId: Long? = null,
    val occurrenceId: String = "",
    val source: String = "local",
    val kind: String = "task",
    val taskId: Long? = null,
    val habitId: Long? = null,
    val listId: Long? = null,
    val subscriptionId: Long? = null,
    val title: String = "",
    val note: String = "",
    val startAt: String = "",
    val endAt: String = "",
    val allDay: Boolean = false,
    val timezone: String = "",
    val rrule: String? = null,
    val color: String? = null,
    val completed: Boolean = false,
    val version: Int = 1,
    val readOnly: Boolean = false,
    val sessionId: Long? = null,
    val durationSec: Long? = null,
    val status: String? = null,
    val mode: String? = null,
    val taskTitle: String? = null,
)

data class CalendarEventReq(
    val kind: String,
    val taskId: Long? = null,
    val habitId: Long? = null,
    val title: String? = null,
    val note: String? = null,
    val startAt: String,
    val endAt: String,
    val allDay: Boolean = false,
    val timezone: String = "Asia/Shanghai",
    val rrule: String? = null,
    val color: String? = null,
    val version: Int? = null,
)

data class CalendarDailyVo(
    val date: String = "",
    val count: Int = 0,
    val focusSec: Long = 0,
)
