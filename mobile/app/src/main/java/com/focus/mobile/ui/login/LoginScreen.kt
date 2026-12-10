package com.focus.mobile.ui.login

import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.focus.mobile.data.Api
import com.focus.mobile.data.Repo
import com.focus.mobile.data.model.UserVo
import com.focus.mobile.data.toUserMessage
import com.focus.mobile.ui.common.GhostButton
import com.focus.mobile.ui.common.PrimaryButton
import com.focus.mobile.ui.theme.FocusColors
import kotlinx.coroutines.launch

@Composable
fun LoginScreen(onLoggedIn: (UserVo) -> Unit) {
    val scope = rememberCoroutineScope()
    var serverUrl by remember { mutableStateOf(Api.baseUrl) }
    var username by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var displayName by remember { mutableStateOf("") }
    var initialized by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    var testOk by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) {
        runCatching { Repo.authStatus() }.onSuccess { initialized = it.initialized }
    }

    fun testConnection() {
        Api.updateBaseUrl(serverUrl)
        serverUrl = Api.baseUrl
        testing = true
        testMessage = null
        scope.launch {
            val ok = Repo.health()
            testing = false
            testOk = ok
            testMessage = if (ok) "可连接，服务正常" else "连接失败：请检查地址、网络与后端是否启动"
        }
    }

    fun submit() {
        if (username.isBlank() || password.isBlank()) {
            error = "请填写用户名和密码"
            return
        }
        Api.updateBaseUrl(serverUrl)
        serverUrl = Api.baseUrl
        busy = true
        error = null
        scope.launch {
            try {
                val user = if (initialized) {
                    Repo.login(username.trim(), password, "Asia/Shanghai")
                } else {
                    Repo.initialize(username.trim(), password, displayName.ifBlank { username.trim() }, "Asia/Shanghai")
                }
                busy = false
                onLoggedIn(user)
            } catch (e: Exception) {
                busy = false
                error = e.toUserMessage()
            }
        }
    }

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(FocusColors.AccentSoft, Color.White, Color.White),
                ),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(72.dp))

            Box(
                modifier = Modifier.size(52.dp).clip(CircleShape).background(FocusColors.Accent),
                contentAlignment = Alignment.Center,
            ) {
                Text("番", color = Color.White, fontSize = 22.sp, fontWeight = FontWeight.SemiBold)
            }
            Spacer(Modifier.height(14.dp))
            Text("番茄专注", fontSize = 24.sp, fontWeight = FontWeight.SemiBold, color = FocusColors.Ink)
            Spacer(Modifier.height(6.dp))
            Text(
                if (initialized) "登录后同步专注记录、常用专注与日历设置" else "首次使用，先创建你的账号",
                fontSize = 12.5.sp,
                color = FocusColors.Muted,
            )
            Spacer(Modifier.height(26.dp))

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color.White)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = serverUrl,
                    onValueChange = { serverUrl = it; error = null; testMessage = null },
                    label = { Text("服务地址") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
                    supportingText = {
                        Text("模拟器默认 10.0.2.2，真机请填电脑局域网 IP", fontSize = 10.5.sp, color = FocusColors.Muted)
                    },
                    colors = loginFieldColors(),
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GhostButton(
                        text = if (testing) "测试中…" else "测试连接",
                        modifier = Modifier.width(104.dp),
                        enabled = !testing,
                        onClick = { testConnection() },
                    )
                    Spacer(Modifier.width(10.dp))
                    testMessage?.let { msg ->
                        Text(
                            msg,
                            fontSize = 11.5.sp,
                            color = if (testOk) FocusColors.Success else FocusColors.Danger,
                        )
                    }
                }
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it; error = null },
                    label = { Text("用户名") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    colors = loginFieldColors(),
                )
                if (!initialized) {
                    OutlinedTextField(
                        value = displayName,
                        onValueChange = { displayName = it },
                        label = { Text("昵称（可选）") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = loginFieldColors(),
                    )
                }
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    label = { Text("密码") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    colors = loginFieldColors(),
                )
                if (error != null) {
                    Text(error!!, fontSize = 12.sp, color = FocusColors.Danger)
                }
                Spacer(Modifier.height(2.dp))
                PrimaryButton(
                    text = when {
                        busy -> "处理中…"
                        initialized -> "登录"
                        else -> "创建账号并开始"
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy,
                    onClick = { submit() },
                )
            }

            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("数据保存在你自己的服务端", fontSize = 11.sp, color = FocusColors.Muted)
                Spacer(Modifier.width(6.dp))
                Text("·", fontSize = 11.sp, color = FocusColors.Muted)
                Spacer(Modifier.width(6.dp))
                Text("与 Web 端实时同步", fontSize = 11.sp, color = FocusColors.Muted)
            }
            Spacer(Modifier.height(40.dp))
        }
    }
}

@Composable
private fun loginFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = FocusColors.Accent,
    unfocusedBorderColor = FocusColors.Line,
    focusedLabelColor = FocusColors.Accent,
    cursorColor = FocusColors.Accent,
)
