package com.focus.mobile.ui.records

import androidx.compose.foundation.background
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.mobile.data.model.SessionVo
import com.focus.mobile.ui.common.EmptyState
import com.focus.mobile.ui.common.ErrorBox
import com.focus.mobile.ui.common.LoadingBox
import com.focus.mobile.ui.common.PageHeader
import com.focus.mobile.ui.common.TagBadge
import com.focus.mobile.ui.theme.FocusColors
import com.focus.mobile.util.formatDuration
import com.focus.mobile.util.formatRange
import com.focus.mobile.util.localDate
import com.focus.mobile.util.today
import kotlinx.coroutines.delay

@Composable
fun RecordsScreen(vm: RecordsViewModel, modifier: Modifier = Modifier) {
    LaunchedEffect(Unit) { vm.load() }

    Box(modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize()) {
            PageHeader("记录", "共 ${vm.totalCount} 条专注记录")

            when {
                vm.loading && vm.groups.isEmpty() -> LoadingBox()
                vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
                vm.groups.isEmpty() -> EmptyState("还没有专注记录，去专注页开启第一次吧")
                else -> LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(
                        start = 20.dp, end = 20.dp, bottom = 24.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    vm.groups.forEach { group ->
                        item(key = "head-${group.date}") {
                            Text(
                                dateHeader(group.date),
                                modifier = Modifier.padding(top = 10.dp, bottom = 2.dp),
                                fontSize = 12.sp,
                                color = FocusColors.Muted,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        items(group.items, key = { it.id }) { session ->
                            RecordItem(session) { vm.editing = session }
                        }
                    }
                }
            }
        }

        vm.message?.let { msg ->
            LaunchedEffect(msg) {
                delay(2400)
                vm.clearMessage()
            }
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            ) {
                Text(
                    msg,
                    modifier = Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xE6202124))
                        .padding(horizontal = 14.dp, vertical = 9.dp),
                    color = Color.White,
                    fontSize = 12.5.sp,
                )
            }
        }
    }

    vm.editing?.let { session ->
        EditSessionDialog(
            session = session,
            onDismiss = { vm.editing = null },
            onSave = { title, note -> vm.save(session, title, note) },
            onDelete = { vm.delete(session) },
        )
    }
}

private fun dateHeader(date: java.time.LocalDate): String {
    val today = today()
    return when (date) {
        today -> "今天 · ${date.monthValue}月${date.dayOfMonth}日"
        today.minusDays(1) -> "昨天 · ${date.monthValue}月${date.dayOfMonth}日"
        else -> "${date.monthValue}月${date.dayOfMonth}日 周${"一二三四五六日"[date.dayOfWeek.value - 1]}"
    }
}

@Composable
private fun RecordItem(session: SessionVo, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color.White)
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .width(3.dp)
                .height(34.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(if (session.status == "aborted") FocusColors.Danger else FocusColors.Accent),
        )
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    session.taskTitle.ifBlank { "未关联" },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (session.status == "aborted") {
                    Spacer(Modifier.width(6.dp))
                    TagBadge("中断", FocusColors.Danger)
                }
            }
            Spacer(Modifier.height(3.dp))
            Text(
                "${formatRange(session.startedAt, session.endedAt)} · ${session.note.ifBlank { "无笔记" }}",
                fontSize = 11.5.sp,
                color = FocusColors.Muted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            formatDuration(session.durationSec),
            fontSize = 12.5.sp,
            color = FocusColors.Ink2,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun EditSessionDialog(
    session: SessionVo,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit,
    onDelete: () -> Unit,
) {
    val linked = session.taskId != null || session.habitId != null
    var title by remember(session.id) { mutableStateOf(session.taskTitle) }
    var note by remember(session.id) { mutableStateOf(session.note) }
    var confirmDelete by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("编辑记录", style = MaterialTheme.typography.titleLarge)
                Text(
                    "${localDate(session.startedAt)?.let { "${it.monthValue}月${it.dayOfMonth}日" } ?: ""} · " +
                        "${formatRange(session.startedAt, session.endedAt)} · ${formatDuration(session.durationSec)}",
                    fontSize = 11.5.sp,
                    color = FocusColors.Muted,
                    modifier = Modifier.padding(top = 4.dp),
                )
            }
        },
        text = {
            Column {
                OutlinedTextField(
                    value = title,
                    onValueChange = { if (!linked) title = it.take(100) },
                    label = { Text(if (linked) "关联标题（随任务/习惯）" else "专注事情") },
                    enabled = !linked,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FocusColors.Accent,
                        unfocusedBorderColor = FocusColors.Line,
                        disabledBorderColor = FocusColors.Line,
                        disabledContainerColor = FocusColors.BgSoft,
                    ),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it.take(2000) },
                    label = { Text("专注笔记") },
                    modifier = Modifier.fillMaxWidth().height(100.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = FocusColors.Accent,
                        unfocusedBorderColor = FocusColors.Line,
                    ),
                )
                if (confirmDelete) {
                    Spacer(Modifier.height(8.dp))
                    Text("确认删除这条记录？删除后不可恢复。", fontSize = 12.sp, color = FocusColors.Danger)
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(title, note) }) {
                Text("保存", color = FocusColors.Accent, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { if (confirmDelete) onDelete() else confirmDelete = true }) {
                    Text(if (confirmDelete) "确认删除" else "删除", color = FocusColors.Danger, fontSize = 13.sp)
                }
                Spacer(Modifier.size(4.dp))
                TextButton(onClick = onDismiss) {
                    Text("取消", color = FocusColors.Ink2, fontSize = 13.sp)
                }
            }
        },
    )
}
