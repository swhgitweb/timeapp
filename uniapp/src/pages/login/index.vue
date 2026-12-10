<template>
  <view class="page">
    <view class="hero">
      <view class="logo">番</view>
      <text class="title">番茄专注</text>
      <text class="subtitle">
        {{ initialized ? '登录后同步专注记录、常用专注与日历设置' : '首次使用，先创建你的账号' }}
      </text>
    </view>

    <view class="card form">
      <view class="field">
        <text class="label">服务地址</text>
        <input v-model="serverUrl" class="input" placeholder="留空走同源代理；App 填 http://10.0.2.2:8080" />
      </view>
      <view class="test-row">
        <view class="ghost-btn" @tap="testConnection">
          <text>{{ testing ? '测试中…' : '测试连接' }}</text>
        </view>
        <text v-if="testMessage" :class="['test-msg', testOk ? 'ok' : 'bad']">{{ testMessage }}</text>
      </view>

      <view class="field">
        <text class="label">用户名</text>
        <input v-model="username" class="input" placeholder="请输入用户名" />
      </view>
      <view v-if="!initialized" class="field">
        <text class="label">昵称（可选）</text>
        <input v-model="displayName" class="input" placeholder="默认与用户名一致" />
      </view>
      <view class="field">
        <text class="label">密码</text>
        <input v-model="password" class="input" password placeholder="请输入密码" />
      </view>

      <text v-if="error" class="error">{{ error }}</text>

      <button class="primary-btn" :disabled="busy" @tap="submit">
        {{ busy ? '处理中…' : initialized ? '登录' : '创建账号并开始' }}
      </button>
    </view>

    <text class="foot">数据保存在你自己的服务端 · 与 Web 端实时同步</text>
  </view>
</template>

<script setup lang="ts">
import { ref } from 'vue'
import { onLoad } from '@dcloudio/uni-app'
import { health, tokenStatus } from '../../api/auth'
import { getServerBase, setServerBase } from '../../api/http'
import { useAuthStore } from '../../stores/auth'

const auth = useAuthStore()

const serverUrl = ref(getServerBase())
const username = ref('')
const password = ref('')
const displayName = ref('')
const initialized = ref(true)
const busy = ref(false)
const error = ref('')
const testing = ref(false)
const testOk = ref(false)
const testMessage = ref('')

onLoad(async () => {
  // 已有有效令牌直接进主页
  if (auth.token && (await auth.check())) {
    uni.reLaunch({ url: '/pages/focus/index' })
    return
  }
  try {
    const status = await tokenStatus()
    initialized.value = status.initialized
  } catch (e) {
    // 后端未启动时保持登录表单，测试连接会给出提示
  }
})

function applyServer() {
  const normalized = setServerBase(serverUrl.value)
  serverUrl.value = normalized
}

async function testConnection() {
  applyServer()
  testing.value = true
  testMessage.value = ''
  try {
    const res = await health()
    testOk.value = res.status === 'UP'
    testMessage.value = testOk.value ? '可连接，服务正常' : '连接异常'
  } catch (e) {
    testOk.value = false
    testMessage.value = e instanceof Error ? e.message : '连接失败'
  } finally {
    testing.value = false
  }
}

async function submit() {
  if (busy.value) return
  if (!username.value.trim() || !password.value) {
    error.value = '请填写用户名和密码'
    return
  }
  applyServer()
  busy.value = true
  error.value = ''
  try {
    if (initialized.value) {
      await auth.login(username.value.trim(), password.value)
    } else {
      await auth.initializeAndLogin(username.value.trim(), password.value, displayName.value.trim())
    }
    uni.reLaunch({ url: '/pages/focus/index' })
  } catch (e) {
    error.value = e instanceof Error ? e.message : '登录失败'
  } finally {
    busy.value = false
  }
}
</script>

<style scoped>
.page {
  min-height: 100vh;
  padding: 56px 24px 32px;
  background: linear-gradient(180deg, #eef2ff 0%, #ffffff 42%, #ffffff 100%);
  display: flex;
  flex-direction: column;
  align-items: center;
}

.hero {
  display: flex;
  flex-direction: column;
  align-items: center;
  margin-bottom: 26px;
}

.logo {
  width: 52px;
  height: 52px;
  border-radius: 50%;
  background: #4772fa;
  color: #ffffff;
  font-size: 22px;
  font-weight: 600;
  display: flex;
  align-items: center;
  justify-content: center;
}

.title {
  margin-top: 14px;
  font-size: 24px;
  font-weight: 600;
  color: #202124;
}

.subtitle {
  margin-top: 6px;
  font-size: 12.5px;
  color: #9aa0a6;
}

.form {
  width: 100%;
  border-radius: 16px;
  padding: 18px;
  display: flex;
  flex-direction: column;
  gap: 12px;
}

.field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}

.label {
  font-size: 12.5px;
  color: #5f6368;
}

.input {
  height: 42px;
  padding: 0 12px;
  border: 1px solid #ebedf0;
  border-radius: 10px;
  font-size: 14px;
  color: #202124;
  background: #ffffff;
}

.test-row {
  display: flex;
  align-items: center;
  gap: 10px;
  margin-top: -4px;
}

.ghost-btn {
  padding: 7px 14px;
  border: 1px solid #4772fa;
  border-radius: 8px;
  color: #4772fa;
  font-size: 12.5px;
}

.test-msg {
  font-size: 11.5px;
}

.test-msg.ok {
  color: #22a06b;
}

.test-msg.bad {
  color: #e05c5c;
}

.error {
  font-size: 12px;
  color: #e05c5c;
}

.primary-btn {
  margin-top: 4px;
  height: 44px;
  line-height: 44px;
  border-radius: 10px;
  background: #4772fa;
  color: #ffffff;
  font-size: 15px;
  font-weight: 600;
}

.primary-btn[disabled] {
  opacity: 0.6;
}

.foot {
  margin-top: 20px;
  font-size: 11px;
  color: #9aa0a6;
}
</style>