package com.focus.mobile.util

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

private val zone: ZoneId get() = ZoneId.systemDefault()
private val TIME_FMT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/** 解析后端返回的 ISO-8601 时间（带 Z 偏移） */
fun parseInstant(value: String): Instant? = try {
    Instant.parse(value)
} catch (e: Exception) {
    try {
        LocalDateTime.parse(value).toInstant(java.time.ZoneOffset.UTC)
    } catch (e2: Exception) {
        null
    }
}

/** 后端 UTC 时间 → 本地时间 */
fun localDateTime(value: String): LocalDateTime? =
    parseInstant(value)?.atZone(zone)?.toLocalDateTime()

fun localDate(value: String): LocalDate? = localDateTime(value)?.toLocalDate()

fun formatTime(value: String): String = localDateTime(value)?.format(TIME_FMT) ?: "--:--"

fun formatRange(start: String, end: String): String = "${formatTime(start)} - ${formatTime(end)}"

/** 秒 → "1小时20分钟" / "25分钟" / "45秒" */
fun formatDuration(totalSec: Long): String {
    val sec = totalSec.coerceAtLeast(0)
    val h = sec / 3600
    val m = (sec % 3600) / 60
    val s = sec % 60
    return when {
        h > 0 && m > 0 -> "${h}小时${m}分钟"
        h > 0 -> "${h}小时"
        m > 0 && s > 0 && h == 0L && m < 10 -> "${m}分${s}秒"
        m > 0 -> "${m}分钟"
        else -> "${s}秒"
    }
}

/** 毫秒 → "25:00" / "1:05:30"，用于计时器大字 */
fun formatClock(ms: Long): String {
    val total = (ms.coerceAtLeast(0) / 1000)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format("%d:%02d:%02d", h, m, s)
    } else {
        String.format("%02d:%02d", m, s)
    }
}

/** 当天 0 点对应的 Instant 字符串 */
fun startOfDayIso(date: LocalDate): String =
    date.atStartOfDay(zone).toInstant().toString()

/** 次日 0 点对应的 Instant 字符串（作为开区间上界） */
fun startOfNextDayIso(date: LocalDate): String =
    date.plusDays(1).atStartOfDay(zone).toInstant().toString()

/** LocalDateTime → 带本地时区偏移的 ISO 字符串，供后端 Instant 解析 */
fun isoOf(dateTime: LocalDateTime): String = dateTime.atZone(zone).toInstant().toString()

fun isoOf(date: LocalDate, time: LocalTime): String = isoOf(LocalDateTime.of(date, time))

fun today(): LocalDate = LocalDate.now(zone)

fun formatDateLabel(date: LocalDate): String =
    "${date.monthValue}月${date.dayOfMonth}日 周${"一二三四五六日"[date.dayOfWeek.value - 1]}"

fun formatMonthLabel(date: LocalDate): String = "${date.year}年${date.monthValue}月"
