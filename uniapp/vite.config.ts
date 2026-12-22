import { defineConfig } from 'vite'
import uni from '@dcloudio/vite-plugin-uni'

// H5 开发端口与 web/ 分开；/api 代理到本地后端，避免跨域与 CORS 配置
export default defineConfig({
  plugins: [uni()],
  server: {
    host: true, // 允许同一局域网内的手机访问 http://<电脑IP>:5174
    port: 5174,
    proxy: {
      '/api': { target: 'http://localhost:8080', changeOrigin: true },
    },
  },
})