package com.focus.mobile.data

import android.content.Context
import android.content.SharedPreferences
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
import okhttp3.Cookie
import okhttp3.CookieJar
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.Body
import retrofit2.http.DELETE
import retrofit2.http.GET
import retrofit2.http.PATCH
import retrofit2.http.POST
import retrofit2.http.PUT
import retrofit2.http.Path
import retrofit2.http.Query
import java.io.IOException
import java.util.concurrent.TimeUnit

/** 统一响应体 {code, message, data}，0 成功 / 40000 参数 / 40100 未登录 / 50000 系统 */
data class Envelope<T>(
    val code: Int = -1,
    val message: String? = null,
    val data: T? = null,
)

class ApiException(val code: Int, override val message: String) : Exception(message)

object Api {
    const val DEFAULT_BASE_URL = "http://10.0.2.2:8080"
    private const val KEY_BASE_URL = "server_base_url"
    private const val KEY_COOKIES = "session_cookies"

    private lateinit var prefs: SharedPreferences
    private var serviceRef: FocusApi? = null

    var baseUrl: String = DEFAULT_BASE_URL
        private set

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences("focus_mobile", Context.MODE_PRIVATE)
        baseUrl = prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL
    }

    fun updateBaseUrl(value: String) {
        val normalized = normalize(value)
        if (normalized == baseUrl) return
        baseUrl = normalized
        prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        serviceRef = null
    }

    private fun normalize(raw: String): String {
        var v = raw.trim()
        if (v.isEmpty()) return DEFAULT_BASE_URL
        if (!v.startsWith("http://") && !v.startsWith("https://")) v = "http://$v"
        return if (v.endsWith("/")) v.dropLast(1) else v
    }

    fun clearSession() {
        prefs.edit().remove(KEY_COOKIES).apply()
    }

    val service: FocusApi
        get() = serviceRef ?: buildService().also { serviceRef = it }

    private fun buildService(): FocusApi {
        val client = OkHttpClient.Builder()
            .cookieJar(PrefsCookieJar(prefs))
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        return Retrofit.Builder()
            .baseUrl("$baseUrl/")
            .client(client)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(FocusApi::class.java)
    }

    /** Cookie 持久化，App 重启后仍保持登录态 */
    private class PrefsCookieJar(private val prefs: SharedPreferences) : CookieJar {
        override fun saveFromResponse(url: HttpUrl, cookies: List<Cookie>) {
            val merged = LinkedHashMap<String, Cookie>()
            loadAll(url).forEach { merged[it.name] = it }
            cookies.forEach { merged[it.name] = it }
            prefs.edit().putString(KEY_COOKIES, merged.values.joinToString("\n") { it.toString() }).apply()
        }

        override fun loadForRequest(url: HttpUrl): List<Cookie> = loadAll(url)

        private fun loadAll(url: HttpUrl): List<Cookie> {
            val raw = prefs.getString(KEY_COOKIES, null) ?: return emptyList()
            val now = System.currentTimeMillis()
            return raw.split("\n")
                .mapNotNull { Cookie.parse(url, it) }
                .filter { it.expiresAt > now }
        }
    }
}

interface FocusApi {
    @GET("api/health")
    suspend fun health(): Envelope<Map<String, Any>>

    @GET("api/auth/status")
    suspend fun authStatus(): Envelope<AuthStatusVo>

    @POST("api/auth/login")
    suspend fun login(@Body req: AuthReq): Envelope<UserVo>

    @POST("api/auth/initialize")
    suspend fun initialize(@Body req: AuthReq): Envelope<UserVo>

    @POST("api/auth/logout")
    suspend fun logout(): Envelope<Any>

    @GET("api/sessions")
    suspend fun sessions(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("limit") limit: Int? = null,
    ): Envelope<List<SessionVo>>

    @POST("api/sessions")
    suspend fun createSession(@Body req: SessionCreateReq): Envelope<SessionVo>

    @PATCH("api/sessions/{id}")
    suspend fun updateSession(@Path("id") id: Long, @Body req: SessionUpdateReq): Envelope<SessionVo>

    @DELETE("api/sessions/{id}")
    suspend fun deleteSession(@Path("id") id: Long): Envelope<Any>

    @GET("api/tasks")
    suspend fun tasks(): Envelope<List<FocusTask>>

    @GET("api/habits")
    suspend fun habits(): Envelope<List<FocusHabit>>

    @GET("api/stats/summary")
    suspend fun summary(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
    ): Envelope<SummaryVo>

    @GET("api/stats/daily")
    suspend fun daily(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
    ): Envelope<List<DailyVo>>

    @GET("api/stats/by-task")
    suspend fun byTask(
        @Query("from") from: String? = null,
        @Query("to") to: String? = null,
        @Query("limit") limit: Int? = null,
    ): Envelope<List<TaskStatVo>>

    @GET("api/calendar/events")
    suspend fun calendarEvents(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("kinds") kinds: String,
        @Query("listIds") listIds: String? = null,
        @Query("includeFocus") includeFocus: Boolean = true,
    ): Envelope<List<CalendarEventVo>>

    @GET("api/calendar/daily")
    suspend fun calendarDaily(
        @Query("from") from: String,
        @Query("to") to: String,
        @Query("kinds") kinds: String,
        @Query("listIds") listIds: String? = null,
        @Query("includeFocus") includeFocus: Boolean = true,
    ): Envelope<List<CalendarDailyVo>>

    @POST("api/calendar/events")
    suspend fun createEvent(@Body req: CalendarEventReq): Envelope<CalendarEventVo>

    @PUT("api/calendar/events/{id}")
    suspend fun updateEvent(@Path("id") id: Long, @Body req: CalendarEventReq): Envelope<CalendarEventVo>

    @DELETE("api/calendar/events/{id}")
    suspend fun deleteEvent(@Path("id") id: Long, @Query("version") version: Int): Envelope<Any>
}

/** 解包统一响应；网络层异常转成可读文案 */
suspend fun <T> apiCall(block: suspend () -> Envelope<T>): T? {
    val env = try {
        block()
    } catch (e: IOException) {
        throw ApiException(-1, "无法连接服务器，请检查服务地址与网络")
    } catch (e: HttpException) {
        throw ApiException(-1, "服务异常（HTTP ${e.code()}）")
    }
    return when (env.code) {
        0 -> env.data
        40100 -> throw ApiException(40100, env.message ?: "登录已过期，请重新登录")
        else -> throw ApiException(env.code, env.message ?: "请求失败")
    }
}
