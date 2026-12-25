import { fileURLToPath } from 'node:url'
import tailwindcss from '@tailwindcss/vite'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const backend = process.env.BACKEND_URL ?? 'http://127.0.0.1:8080'
// Spring이 OAuth 콜백을 만들 때 브라우저에서 접속한 호스트와 포트를 사용한다.
const oauthProxy = { target: backend, changeOrigin: false }

export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: { '@': fileURLToPath(new URL('./src', import.meta.url)) },
  },
  server: {
    proxy: {
      '/api': backend,
      '/oauth2/authorization': oauthProxy,
      '/login/oauth2/code': oauthProxy,
      '/actuator/health': backend,
    },
  },
})
