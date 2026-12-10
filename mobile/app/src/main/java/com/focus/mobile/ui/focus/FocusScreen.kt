package com.focus.mobile.ui.focus

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.mobile.ui.common.CardBox
import com.focus.mobile.ui.common.GhostButton
import com.focus.mobile.ui.common.PageHeader
import com.focus.mobile.ui.common.PrimaryButton
import com.focus.mobile.ui.common.SelectChip
import com.focus.mobile.ui.theme.FocusColors
import com.focus.mobile.util.formatClock
import com.focus.mobile.util.formatDuration
import kotlinx.coroutines.delay

private val PRESETS = listOf(15L, 25L, 45L, 60L)

@Composable
fun FocusScreen(vm: FocusViewModel, modifier: Modifier = Modifier) {
    val scroll = rememberScrollState()
    var customOpen by remember { mutableStateOf(false) }
    var customText by remember { mutableStateOf("") }

    Box(modifier.fillMaxSize().background(Color.White)) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            PageHeader(
                title = "番茄专注",
                subtitle = "把注意力留给当下，每次专注都有迹可循",
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(999.dp),
                        color = FocusColors.BgSoft,
                    ) {
                        Text(
                            "今日 ${formatDuration(vm.todaySec)}",
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            fontSize = 11.5.sp,
                            color = FocusColors.Ink2,
                        )
                    }
                },
            )

            TimerRing(
                progress = vm.progress,
                text = formatClock(vm.displayMs),
                running = vm.phase != Phase.Idle,
                label = when (vm.phase) {
                    Phase.Idle -> if (vm.mode == TimerMode.Countdown) "目标 ${vm.presetSec / 60} 分钟" else "正计时"
                    Phase.Running -> if (vm.mode == TimerMode.Countdown) "专注中" else "正计时中"
                    Phase.Paused -> "已暂停"
                },
            )

            // 模式切换（仅未开始时可用）
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SelectChip("番茄计时", vm.mode == TimerMode.Countdown, Modifier.weight(1f)) {
                    vm.chooseMode(TimerMode.Countdown)
                }
                SelectChip("正计时", vm.mode == TimerMode.Countup, Modifier.weight(1f)) {
                    vm.chooseMode(TimerMode.Countup)
                }
            }

            if (vm.mode == TimerMode.Countdown) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    PRESETS.forEach { min ->
                        SelectChip(
                            "${min}分",
                            selected = !customOpen && vm.presetSec == min * 60,
                        ) {
                            customOpen = false
                            vm.setPreset(min * 60)
                        }
                    }
                    SelectChip("自定义", selected = customOpen) { customOpen = !customOpen }
                }
                if (customOpen) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OutlinedTextField(
                            value = customText,
                            onValueChange = { v ->
                                customText = v.filter { it.isDigit() }.take(3)
                                customText.toLongOrNull()?.let { vm.setPreset(it * 60) }
                            },
                            modifier = Modifier.width(120.dp),
                            label = { Text("分钟") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            colors = fieldColors(),
                        )
                        Spacer(Modifier.width(10.dp))
                        Text("1 ~ 180 分钟", fontSize = 12.sp, color = FocusColors.Muted)
                    }
                }
            } else {
                Spacer(Modifier.height(10.dp))
            }

            // 关联与说明
            CardBox(Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                AssociationRow(vm)
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = vm.taskTitle,
                    onValueChange = { vm.taskTitle = it.take(100) },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("专注事情") },
                    placeholder = { Text("不关联时，直接填写这次专注在做什么", fontSize = 12.5.sp) },
                    singleLine = true,
                    enabled = vm.phase == Phase.Idle && vm.taskId == null && vm.habitId == null,
                    colors = fieldColors(),
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = vm.note,
                    onValueChange = { vm.note = it.take(2000) },
                    modifier = Modifier.fillMaxWidth().height(88.dp),
                    label = { Text("专注笔记") },
                    placeholder = { Text("这次专注的收获、卡点或提醒", fontSize = 12.5.sp) },
                    colors = fieldColors(),
                )
            }

            Spacer(Modifier.height(6.dp))

            Column(Modifier.padding(horizontal = 20.dp)) {
                when (vm.phase) {
                    Phase.Idle -> PrimaryButton(
                        if (vm.mode == TimerMode.Countdown) "开始专注" else "开始正计时",
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !vm.saving,
                        onClick = { vm.start() },
                    )

                    Phase.Running -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton("暂停", Modifier.weight(1f)) { vm.pause() }
                        PrimaryButton("结束并记录", Modifier.weight(1.6f), enabled = !vm.saving) { vm.finish() }
                    }

                    Phase.Paused -> Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GhostButton("继续", Modifier.weight(1f)) { vm.resume() }
                        PrimaryButton("结束并记录", Modifier.weight(1.6f), enabled = !vm.saving) { vm.finish() }
                    }
                }
                if (vm.phase != Phase.Idle) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        TextButton(onClick = { vm.discard() }) {
                            Text("放弃本次", fontSize = 12.5.sp, color = FocusColors.Muted)
                        }
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
        }

        // 轻提示
        vm.message?.let { msg ->
            LaunchedEffect(msg) {
                delay(2600)
                vm.clearMessage()
            }
            Surface(
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp, start = 20.dp, end = 20.dp),
                shape = RoundedCornerShape(10.dp),
                color = Color(0xE6202124),
            ) {
                Text(msg, modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp), color = Color.White, fontSize = 12.5.sp)
            }
        }
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FocusColors.Accent,
    unfocusedBorderColor = FocusColors.Line,
    focusedLabelColor = FocusColors.Accent,
    cursorColor = FocusColors.Accent,
    disabledBorderColor = FocusColors.Line,
    disabledContainerColor = FocusColors.BgSoft,
)

@Composable
private fun AssociationRow(vm: FocusViewModel) {
    var expanded by remember { mutableStateOf(false) }
    val label = when {
        vm.taskId != null -> "任务 · ${vm.taskTitle}"
        vm.habitId != null -> "习惯 · ${vm.taskTitle}"
        else -> "不关联"
    }
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(Color.White, RoundedCornerShape(8.dp))
                .clickable(enabled = vm.phase == Phase.Idle) { expanded = true }
                .padding(vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text("关联任务 / 习惯", fontSize = 11.5.sp, color = FocusColors.Muted)
                Text(
                    label,
                    fontSize = 14.sp,
                    color = if (vm.phase == Phase.Idle) FocusColors.Ink else FocusColors.Muted,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.padding(top = 2.dp),
                )
            }
            Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = FocusColors.Muted)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            DropdownMenuItem(
                text = { Text("不关联", fontSize = 14.sp) },
                onClick = { expanded = false; vm.clearAssociation() },
            )
            vm.tasks.forEach { task ->
                DropdownMenuItem(
                    text = { Text("任务 · ${task.title}", fontSize = 14.sp) },
                    onClick = { expanded = false; vm.associateTask(task) },
                )
            }
            vm.habits.forEach { habit ->
                DropdownMenuItem(
                    text = { Text("习惯 · ${habit.name}", fontSize = 14.sp) },
                    onClick = { expanded = false; vm.associateHabit(habit) },
                )
            }
        }
    }
}

/** 圆形进度环：底环 + 渐变进度弧 */
@Composable
private fun TimerRing(progress: Float, text: String, running: Boolean, label: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(vertical = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(232.dp)) {
            val stroke = 12.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(size.width - stroke, size.height - stroke)
            val topLeft = Offset(inset, inset)
            drawArc(
                color = FocusColors.Line,
                startAngle = -90f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round),
            )
            val sweep = 360f * progress.coerceIn(0f, 1f)
            if (sweep > 0.5f) {
                drawArc(
                    brush = Brush.sweepGradient(
                        listOf(FocusColors.Accent.copy(alpha = 0.45f), FocusColors.Accent),
                    ),
                    startAngle = -90f,
                    sweepAngle = sweep,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(stroke, cap = StrokeCap.Round),
                )
            }
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text,
                fontSize = 42.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (running) FocusColors.Ink else FocusColors.Ink2,
            )
            Spacer(Modifier.height(4.dp))
            Text(label, fontSize = 12.5.sp, color = FocusColors.Muted)
        }
    }
}
