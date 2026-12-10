package com.focus.mobile.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.FormatListBulleted
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.focus.mobile.data.AuthBus
import com.focus.mobile.data.model.UserVo
import com.focus.mobile.ui.calendar.CalendarScreen
import com.focus.mobile.ui.calendar.CalendarViewModel
import com.focus.mobile.ui.focus.FocusScreen
import com.focus.mobile.ui.focus.FocusViewModel
import com.focus.mobile.ui.focus.Phase
import com.focus.mobile.ui.login.LoginScreen
import com.focus.mobile.ui.records.RecordsScreen
import com.focus.mobile.ui.records.RecordsViewModel
import com.focus.mobile.ui.stats.StatsScreen
import com.focus.mobile.ui.stats.StatsViewModel
import com.focus.mobile.ui.theme.FocusColors

private data class Tab(val route: String, val label: String, val icon: ImageVector)

private val TABS = listOf(
    Tab("focus", "专注", Icons.Filled.Timer),
    Tab("calendar", "日历", Icons.Filled.CalendarMonth),
    Tab("records", "记录", Icons.Filled.FormatListBulleted),
    Tab("stats", "统计", Icons.Filled.BarChart),
)

@Composable
fun AppRoot() {
    val appVm: AppViewModel = viewModel()
    // 专注 VM 提升到根级，切换 Tab / 页面重组时计时不中断
    val focusVm: FocusViewModel = viewModel()

    LaunchedEffect(Unit) {
        AuthBus.onExpired = { appVm.forceLogout() }
        appVm.check()
    }

    when (val boot = appVm.boot) {
        is BootState.Loading -> SplashScreen()
        is BootState.Login -> LoginScreen(onLoggedIn = { appVm.onLoggedIn(it) })
        is BootState.Ready -> MainShell(
            user = boot.user,
            focusVm = focusVm,
            onLogout = { appVm.logout() },
        )
    }
}

@Composable
private fun SplashScreen() {
    Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Box(
                modifier = Modifier.size(52.dp).background(FocusColors.Accent, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Text("番", color = Color.White, fontSize = 22.sp)
            }
            androidx.compose.foundation.layout.Spacer(Modifier.size(16.dp))
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                strokeWidth = 2.dp,
                color = FocusColors.Accent,
            )
        }
    }
}

@Composable
private fun MainShell(user: UserVo, focusVm: FocusViewModel, onLogout: () -> Unit) {
    val nav = rememberNavController()
    val backStack by nav.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: "focus"
    val running = focusVm.phase != Phase.Idle

    Scaffold(
        containerColor = Color.White,
        bottomBar = {
            NavigationBar(containerColor = Color.White, tonalElevation = 0.dp) {
                TABS.forEach { tab ->
                    val selected = currentRoute == tab.route
                    NavigationBarItem(
                        selected = selected,
                        onClick = {
                            if (!selected) {
                                nav.navigate(tab.route) {
                                    popUpTo(nav.graph.findStartDestination().id) { saveState = true }
                                    launchSingleTop = true
                                    restoreState = true
                                }
                            }
                        },
                        icon = {
                            if (tab.route == "focus" && running) {
                                BadgedBox(badge = { Badge(containerColor = FocusColors.Accent) {} }) {
                                    Icon(tab.icon, contentDescription = tab.label)
                                }
                            } else {
                                Icon(tab.icon, contentDescription = tab.label)
                            }
                        },
                        label = { Text(tab.label, fontSize = 10.5.sp) },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = FocusColors.Accent,
                            selectedTextColor = FocusColors.Accent,
                            unselectedIconColor = FocusColors.Muted,
                            unselectedTextColor = FocusColors.Muted,
                            indicatorColor = FocusColors.AccentSoft,
                        ),
                    )
                }
            }
        },
    ) { padding ->
        NavHost(
            navController = nav,
            startDestination = "focus",
            modifier = Modifier.padding(padding),
        ) {
            composable("focus") {
                LaunchedEffect(Unit) { focusVm.loadOptions() }
                FocusScreen(focusVm)
            }
            composable("calendar") {
                val vm: CalendarViewModel = viewModel()
                CalendarScreen(vm)
            }
            composable("records") {
                val vm: RecordsViewModel = viewModel()
                RecordsScreen(vm)
            }
            composable("stats") {
                val vm: StatsViewModel = viewModel()
                StatsScreen(vm, user = user, onLogout = onLogout)
            }
        }
    }
}
