package com.focus.mobile.ui.calendar

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.mobile.data.model.CalendarEventVo
import com.focus.mobile.ui.common.EmptyState
import com.focus.mobile.ui.common.ErrorBox
import com.focus.mobile.ui.common.LoadingBox
import com.focus.mobile.ui.common.PageHeader
import com.focus.mobile.ui.theme.FocusColors
import com.focus.mobile.util.formatMonthLabel
import com.focus.mobile.util.formatRange
import com.focus.mobile.util.formatTime
import com.focus.mobile.util.today
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

@Composable
fun CalendarScreen(vm: CalendarViewModel, modifier: Modifier = Modifier) {
    LaunchedEffect(vm.month) { vm.load() }

    Box(modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            PageHeader(
                title = "日历",
                subtitle = "任务、习惯与专注记录都在这里",
                trailing = {
                    TextButton(onClick = { vm.goToday() }) {
                        Text("回到今天", fontSize = 12.5.sp, color = FocusColors.Accent)
                    }
                },
            )

            MonthHeader(vm)
            WeekdayRow()
            MonthGrid(vm)

            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${vm.selectedDate.monthValue}月${vm.selectedDate.dayOfMonth}日 周${"一二三四五六日"[vm.selectedDate.dayOfWeek.value - 1]}",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { vm.creating = true }) {
                    Text("+ 新日程", fontSize = 12.5.sp, color = FocusColors.Accent)
                }
            }

            when {
                vm.loading && vm.monthEvents.isEmpty() -> LoadingBox()
                vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
                vm.selectedEvents.isEmpty() -> EmptyState("这一天还没有安排")
                else -> Column(
                    Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vm.selectedEvents.forEach { event ->
                        EventRow(event) { vm.detail = event }
                    }
                    Spacer(Modifier.height(24.dp))
                }
            }
        }

        vm.message?.let { msg ->
            LaunchedEffect(msg) {
                kotlinx.coroutines.delay(2400)
                vm.clearMessage()
            }
            Text(
                msg,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 16.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xE6202124))
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                color = Color.White,
                fontSize = 12.5.sp,
            )
        }
    }

    if (vm.creating) {
        CreateEventDialog(
            date = vm.selectedDate,
            onDismiss = { vm.creating = false },
            onCreate = { title, start, end -> vm.create(title, vm.selectedDate, start, end) },
        )
    }

    vm.detail?.let { event ->
        EventDetailDialog(
            event = event,
            onDismiss = { vm.detail = null },
            onDelete = { vm.delete(event) },
        )
    }
}

private fun kindColor(kind: String, fallback: String?): Color {
    fallback?.let { hex ->
        runCatching {
            if (hex.startsWith("#") && hex.length == 7) Color(android.graphics.Color.parseColor(hex))
            else null
        }.getOrNull()?.let { return it }
    }
    return when (kind) {
        "task" -> FocusColors.Accent
        "habit" -> FocusColors.Success
        "course" -> Color(0xFFF59E0B)
        "anniversary" -> FocusColors.Danger
        "ics", "subscription" -> Color(0xFF8B5CF6)
        "focus" -> Color(0xFF64748B)
        else -> FocusColors.Ink2
    }
}

private fun kindLabel(kind: String): String = when (kind) {
    "task" -> "任务"
    "habit" -> "习惯"
    "course" -> "课程"
    "anniversary" -> "纪念日"
    "ics" -> "订阅"
    "focus" -> "专注"
    else -> "日程"
}

@Composable
private fun MonthHeader(vm: CalendarViewModel) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(formatMonthLabel(vm.month.atDay(1)), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.weight(1f))
        NavCircle("‹") { vm.prevMonth() }
        Spacer(Modifier.width(8.dp))
        NavCircle("›") { vm.nextMonth() }
    }
}

@Composable
private fun NavCircle(text: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(FocusColors.BgSoft)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, fontSize = 15.sp, color = FocusColors.Ink2)
    }
}

@Composable
private fun WeekdayRow() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp)) {
        listOf("一", "二", "三", "四", "五", "六", "日").forEach { w ->
            Text(
                w,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                fontSize = 11.sp,
                color = FocusColors.Muted,
            )
        }
    }
}

@Composable
private fun MonthGrid(vm: CalendarViewModel) {
    val month = vm.month
    val firstDay = month.atDay(1)
    val leading = firstDay.dayOfWeek.value - 1
    val daysInMonth = month.lengthOfMonth()
    val cells: List<LocalDate?> = buildList {
        repeat(leading) { add(null) }
        for (d in 1..daysInMonth) add(month.atDay(d))
        while (size % 7 != 0) add(null)
    }
    val rows = cells.chunked(7) as List<List<LocalDate?>>

    Column(Modifier.padding(horizontal = 14.dp)) {
        rows.forEach { week ->
            Row(Modifier.fillMaxWidth()) {
                week.forEach { date ->
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        DayCell(date, vm)
                    }
                }
            }
        }
    }
}

@Composable
private fun DayCell(date: LocalDate?, vm: CalendarViewModel) {
    if (date == null) {
        Box(Modifier.height(48.dp).fillMaxWidth())
        return
    }
    val selected = date == vm.selectedDate
    val isToday = date == today()
    val count = vm.dailyCounts[date.toString()]?.count ?: 0
    Column(
        modifier = Modifier
            .height(48.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .clickable { vm.select(date) },
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(if (selected) FocusColors.Accent else Color.Transparent)
                .then(
                    if (!selected && isToday) Modifier.border(1.dp, FocusColors.Accent, CircleShape)
                    else Modifier,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "${date.dayOfMonth}",
                fontSize = 13.sp,
                color = when {
                    selected -> Color.White
                    isToday -> FocusColors.Accent
                    else -> FocusColors.Ink
                },
                fontWeight = if (selected || isToday) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
        if (count > 0) {
            Box(
                Modifier
                    .padding(top = 3.dp)
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (selected) FocusColors.Accent else FocusColors.Muted),
            )
        }
    }
}

@Composable
private fun EventRow(event: CalendarEventVo, onClick: () -> Unit) {
    val color = kindColor(event.kind, event.color)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(FocusColors.BgSoft.copy(alpha = 0.6f))
            .clickable(onClick = onClick)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(color),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(
                event.title.ifBlank { kindLabel(event.kind) },
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                (if (event.allDay) "全天" else formatRange(event.startAt, event.endAt)) +
                    if (!event.note.isNullOrBlank()) " · ${event.note}" else "",
                fontSize = 11.5.sp,
                color = FocusColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(6.dp))
        Text(kindLabel(event.kind), fontSize = 11.sp, color = color)
    }
}

@Composable
private fun EventDetailDialog(event: CalendarEventVo, onDismiss: () -> Unit, onDelete: () -> Unit) {
    val deletable = !event.readOnly && event.source != "focus" && event.kind != "focus"
    var confirm by remember(event.id) { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text(event.title.ifBlank { kindLabel(event.kind) }, style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.height(4.dp))
                Text(
                    "${if (event.allDay) "全天" else formatRange(event.startAt, event.endAt)} · ${kindLabel(event.kind)}",
                    fontSize = 12.sp,
                    color = FocusColors.Muted,
                )
            }
        },
        text = {
            Column {
                if (!event.note.isNullOrBlank()) {
                    Text(event.note ?: "", fontSize = 13.sp, color = FocusColors.Ink2)
                    Spacer(Modifier.height(8.dp))
                }
                if (confirm) {
                    Text("确认删除这个日程？", fontSize = 12.sp, color = FocusColors.Danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = FocusColors.Ink2) }
        },
        dismissButton = {
            if (deletable) {
                TextButton(onClick = { if (confirm) onDelete() else confirm = true }) {
                    Text(if (confirm) "确认删除" else "删除", color = FocusColors.Danger, fontSize = 13.sp)
                }
            }
        },
    )
}

@Composable
private fun CreateEventDialog(
    date: LocalDate,
    onDismiss: () -> Unit,
    onCreate: (String, LocalTime, LocalTime) -> Unit,
) {
    var title by remember { mutableStateOf("") }
    var startText by remember { mutableStateOf("09:00") }
    var endText by remember { mutableStateOf("10:00") }
    var error by remember { mutableStateOf<String?>(null) }

    val start = parseHm(startText)
    val end = parseHm(endText)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("新建日程", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${date.monthValue}月${date.dayOfMonth}日 周${"一二三四五六日"[date.dayOfWeek.value - 1]}",
                    fontSize = 12.sp,
                    color = FocusColors.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(200); error = null },
                    label = { Text("日程标题") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = dialogFieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = startText,
                        onValueChange = { startText = it.take(5); error = null },
                        label = { Text("开始") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = dialogFieldColors(),
                    )
                    OutlinedTextField(
                        value = endText,
                        onValueChange = { endText = it.take(5); error = null },
                        label = { Text("结束") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        colors = dialogFieldColors(),
                    )
                }
                if (error != null) {
                    Spacer(Modifier.height(6.dp))
                    Text(error!!, fontSize = 12.sp, color = FocusColors.Danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                when {
                    title.isBlank() -> error = "请填写日程标题"
                    start == null || end == null -> error = "时间格式应为 HH:mm，如 09:30"
                    !end.isAfter(start) -> error = "结束时间需晚于开始时间"
                    else -> onCreate(title, start, end)
                }
            }) {
                Text("创建", color = FocusColors.Accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("取消", color = FocusColors.Ink2, fontSize = 13.sp) }
        },
    )
}

private fun parseHm(text: String): LocalTime? = runCatching { LocalTime.parse(text.trim()) }.getOrNull()

@Composable
private fun dialogFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FocusColors.Accent,
    unfocusedBorderColor = FocusColors.Line,
)
