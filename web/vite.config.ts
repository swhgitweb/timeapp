import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'

// 本地开发：5173，/api 代理到本地后端 8080（见文档 9.4）
export default defineConfig({
  plugins: [vue()],
  server: {
    host: true, // 允许同一局域网内的手机访问 http://<电脑IP>:5173
    port: 5173,
    proxy: {
      '/api': 'http://localhost:8080',
      '/calendars': 'http://localhost:8080',
    },
  },
})
