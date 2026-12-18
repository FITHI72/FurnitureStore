import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Фронтенд обращается к /py/api/... или /java/api/... — Vite перенаправляет запросы
// на Python-сервер (порт 8000) или Java-сервер (порт 8080).
const proxy = {
  '/py': { target: 'http://localhost:8000', rewrite: (path) => path.replace(/^\/py/, '') },
  '/java': { target: 'http://localhost:8080', rewrite: (path) => path.replace(/^\/java/, '') },
}

export default defineConfig({
  plugins: [react()],
  server: { port: 5173, proxy },
  preview: { port: 5173, proxy },
})
