package com.focus.mobile.data

import com.focus.mobile.data.model.AuthReq
import com.focus.mobile.data.model.AuthStatusVo
import com.focus.mobile.data.model.CalendarDailyVo
import com.focus.mobile.data.model.CalendarEventReq
import com.focus.mobile.data.model.CalendarEventVo
import com.focus.mobile.data.model.DailyVo
import com.focus.mobile.data.model.FocusHabit
import com.focus.mobile.data.model.FocusTask
import com.focus.mobile.data.model.SessionCreateReq
import com.focus.mobile.data.model.SessionUpdateReq
import com.focus.mobile.data.model.SessionVo
import com.focus.mobile.data.model.SummaryVo
import com.focus.mobile.data.model.TaskStatVo
import com.focus.mobile.data.model.UserVo

/** 所有接口的统一入口，页面只依赖这里 */
object Repo {

    suspend fun authStatus(): AuthStatusVo =
        apiCall { Api.service.authStatus() } ?: AuthStatusVo()

    /** 测试服务地址是否可达 */
    suspend fun health(): Boolean =
        runCatching { apiCall { Api.service.health() }?.get("status") == "UP" }.getOrDefault(false)

    suspend fun login(username: String, password: String, timezone: String): UserVo =
        apiCall { Api.service.login(AuthReq(username, password, timezone = timezone)) }
            ?: throw ApiException(-1, "登录失败")

    suspend fun initialize(username: String, password: String, displayName: String, timezone: String): UserVo =
        apiCall { Api.service.initialize(AuthReq(username, password, displayName, timezone)) }
            ?: throw ApiException(-1, "初始化失败")

    suspend fun logout() {
        runCatching { apiCall { Api.service.logout() } }
        Api.clearSession()
    }

    suspend fun sessions(from: String? = null, to: String? = null, limit: Int? = 100): List<SessionVo> =
        apiCall { Api.service.sessions(from, to, limit) } ?: emptyList()

    suspend fun createSession(req: SessionCreateReq): SessionVo =
        apiCall { Api.service.createSession(req) } ?: throw ApiException(-1, "保存失败")

    suspend fun updateSession(id: Long, req: SessionUpdateReq): SessionVo =
        apiCall { Api.service.updateSession(id, req) } ?: throw ApiException(-1, "保存失败")

    suspend fun deleteSession(id: Long) {
        apiCall { Api.service.deleteSession(id) }
    }

    suspend fun tasks(): List<FocusTask> = apiCall { Api.service.tasks() } ?: emptyList()

    suspend fun habits(): List<FocusHabit> = apiCall { Api.service.habits() } ?: emptyList()

    suspend fun summary(from: String?, to: String?): SummaryVo =
        apiCall { Api.service.summary(from, to) } ?: SummaryVo()

    suspend fun daily(from: String, to: String): List<DailyVo> =
        apiCall { Api.service.daily(from, to) } ?: emptyList()

    suspend fun byTask(from: String?, to: String?): List<TaskStatVo> =
        apiCall { Api.service.byTask(from, to, 20) } ?: emptyList()

    suspend fun calendarEvents(from: String, to: String): List<CalendarEventVo> =
        apiCall {
            Api.service.calendarEvents(
                from = from,
                to = to,
                kinds = "task,habit,anniversary,course,ics",
                includeFocus = true,
            )
        } ?: emptyList()

    suspend fun calendarDaily(from: String, to: String): List<CalendarDailyVo> =
        apiCall {
            Api.service.calendarDaily(
                from = from,
                to = to,
                kinds = "task,habit,anniversary,course,ics",
                includeFocus = true,
            )
        } ?: emptyList()

    suspend fun createEvent(req: CalendarEventReq): CalendarEventVo =
        apiCall { Api.service.createEvent(req) } ?: throw ApiException(-1, "创建失败")

    suspend fun updateEvent(id: Long, req: CalendarEventReq): CalendarEventVo =
        apiCall { Api.service.updateEvent(id, req) } ?: throw ApiException(-1, "保存失败")

    suspend fun deleteEvent(id: Long, version: Int) {
        apiCall { Api.service.deleteEvent(id, version) }
    }
}
