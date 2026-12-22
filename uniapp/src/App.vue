<script setup lang="ts">
import { onLaunch, onShow } from '@dcloudio/uni-app'
import { useAuthStore } from './stores/auth'
import { useTimerStore } from './stores/timer'

onLaunch(async () => {
  const auth = useAuthStore()
  const ok = await auth.check()
  if (!ok) {
    uni.reLaunch({ url: '/pages/login/index' })
    return
  }
  // 有登录态：恢复未完成的计时并刷新今日累计
  const timer = useTimerStore()
  timer.restore()
  timer.loadToday()
})

onShow(() => {
  // 回到前台时刷新一次今日累计；计时本身按时间戳重算，无需补偿
  const auth = useAuthStore()
  if (auth.token) useTimerStore().loadToday()
})
</script>

<style>
page {
  --accent: #4772fa;
  --accent-soft: #eef2ff;
  --ink: #202124;
  --ink2: #5f6368;
  --muted: #9aa0a6;
  --line: #ebedf0;
  --bg-soft: #f7f8fa;
  --danger: #e05c5c;
  --success: #22a06b;
  background-color: #f7f8fa;
  color: #202124;
  font-family: -apple-system, BlinkMacSystemFont, 'Helvetica Neue', 'PingFang SC', 'Microsoft YaHei', sans-serif;
}

view,
text,
input,
textarea,
button {
  box-sizing: border-box;
}

.card {
  background: #ffffff;
  border-radius: 14px;
  padding: 16px;
}

.muted {
  color: #9aa0a6;
  font-size: 12px;
}

/* #ifdef H5 */
/* 底部导航：弱化硬边线，用轻阴影与背景形成层次 */
.uni-tabbar-bottom {
  border-top: 1px solid rgba(32, 33, 36, 0.04);
  box-shadow: 0 -4px 16px rgba(32, 33, 36, 0.05);
}

.uni-tabbar__item {
  padding-top: 2px;
}

.uni-tabbar__label {
  margin-top: 2px;
  letter-spacing: 0.2px;
}

.uni-tabbar__icon {
  transition: transform 0.16s ease;
}

.uni-tabbar__item[aria-current='page'] .uni-tabbar__icon {
  transform: translateY(-1px);
}
/* #endif */
</style>