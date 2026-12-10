package com.focus.mobile.ui.stats

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.mobile.data.model.DailyVo
import com.focus.mobile.data.model.UserVo
import com.focus.mobile.ui.common.CardBox
import com.focus.mobile.ui.common.EmptyState
import com.focus.mobile.ui.common.ErrorBox
import com.focus.mobile.ui.common.GhostButton
import com.focus.mobile.ui.common.LoadingBox
import com.focus.mobile.ui.common.PageHeader
import com.focus.mobile.ui.common.SelectChip
import com.focus.mobile.ui.theme.FocusColors
import com.focus.mobile.util.formatDuration

@Composable
fun StatsScreen(
    vm: StatsViewModel,
    user: UserVo,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
) {
    LaunchedEffect(Unit) { vm.load() }

    Column(modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState())) {
        PageHeader("统计", "看清时间去向，调整下一次安排")

        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            StatsRange.entries.forEach { r ->
                SelectChip(r.label, vm.range == r, Modifier.weight(1f)) { vm.chooseRange(r) }
            }
        }

        when {
            vm.loading && vm.summary.totalSec == 0L -> LoadingBox()
            vm.error != null -> ErrorBox(vm.error!!) { vm.load() }
            else -> {
                Spacer(Modifier.height(14.dp))
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("总专注", formatDuration(vm.summary.totalSec), Modifier.weight(1f))
                    MetricCard("番茄数", "${vm.summary.pomodoroCount} 个", Modifier.weight(1f))
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    MetricCard("活跃天数", "${vm.summary.activeDays} 天", Modifier.weight(1f))
                    MetricCard("中断次数", "${vm.summary.abortedCount} 次", Modifier.weight(1f))
                }

                Spacer(Modifier.height(18.dp))
                CardBox(Modifier.padding(horizontal = 20.dp)) {
                    Text("每日专注", style = MaterialTheme.typography.titleSmall, color = FocusColors.Ink2)
                    Spacer(Modifier.height(12.dp))
                    DailyBars(vm.daily)
                }

                Spacer(Modifier.height(18.dp))
                CardBox(Modifier.padding(horizontal = 20.dp)) {
                    Text("按事情分布", style = MaterialTheme.typography.titleSmall, color = FocusColors.Ink2)
                    Spacer(Modifier.height(10.dp))
                    if (vm.byTask.isEmpty()) {
                        EmptyState("这个时间段还没有专注记录")
                    } else {
                        val max = vm.byTask.maxOf { it.totalSec }.coerceAtLeast(1)
                        vm.byTask.take(8).forEach { task ->
                            TaskBar(
                                title = task.taskTitle.ifBlank { "未关联" },
                                seconds = task.totalSec,
                                count = task.pomodoroCount,
                                fraction = task.totalSec.toFloat() / max,
                            )
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                CardBox(Modifier.padding(horizontal = 20.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(RoundedCornerShape(999.dp))
                                .background(FocusColors.AccentSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                (user.displayName.ifBlank { user.username }).take(1),
                                fontSize = 14.sp,
                                color = FocusColors.Accent,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Column(Modifier.weight(1f)) {
                            Text(
                                user.displayName.ifBlank { user.username },
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text("@${user.username}", fontSize = 11.5.sp, color = FocusColors.Muted)
                        }
                        Text(
                            com.focus.mobile.data.Api.baseUrl,
                            fontSize = 10.sp,
                            color = FocusColors.Muted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    GhostButton("退出登录", modifier = Modifier.fillMaxWidth(), onClick = onLogout)
                }
                Spacer(Modifier.height(28.dp))
            }
        }
    }
}

@Composable
private fun MetricCard(label: String, value: String, modifier: Modifier = Modifier) {
    CardBox(modifier, padding = 14) {
        Text(label, fontSize = 11.5.sp, color = FocusColors.Muted)
        Spacer(Modifier.height(6.dp))
        Text(value, fontSize = 19.sp, fontWeight = FontWeight.SemiBold, color = FocusColors.Ink)
    }
}

/** 纯 Compose 柱状图，避免额外图表依赖 */
@Composable
private fun DailyBars(days: List<DailyVo>) {
    if (days.isEmpty()) {
        EmptyState("暂无数据")
        return
    }
    val maxSec = days.maxOf { it.totalSec }.coerceAtLeast(60)
    Row(
        modifier = Modifier.fillMaxWidth().height(140.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        days.forEachIndexed { index, day ->
            val fraction = (day.totalSec.toFloat() / maxSec).coerceIn(0f, 1f)
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                verticalArrangement = Arrangement.Bottom,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth(0.72f)
                        .fillMaxHeight(if (fraction < 0.02f) 0.02f else fraction)
                        .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                        .background(if (day.totalSec > 0) FocusColors.Accent.copy(alpha = 0.85f) else FocusColors.Line),
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    if (days.size <= 10 || index % 5 == 0) dayLabel(day.date) else "",
                    fontSize = 9.sp,
                    color = FocusColors.Muted,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun dayLabel(date: String): String =
    runCatching {
        val d = java.time.LocalDate.parse(date)
        "${d.monthValue}/${d.dayOfMonth}"
    }.getOrDefault("")

@Composable
private fun TaskBar(title: String, seconds: Long, count: Int, fraction: Float) {
    Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                title,
                modifier = Modifier.weight(1f),
                fontSize = 13.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(formatDuration(seconds), fontSize = 12.sp, color = FocusColors.Ink2)
            if (count > 0) {
                Spacer(Modifier.height(0.dp))
                Text("  ·  $count 个", fontSize = 11.sp, color = FocusColors.Muted)
            }
        }
        Spacer(Modifier.height(5.dp))
        Box(
            Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(999.dp))
                .background(FocusColors.BgSoft),
        ) {
            Box(
                Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(999.dp))
                    .background(FocusColors.Accent.copy(alpha = 0.75f)),
            )
        }
    }
}
