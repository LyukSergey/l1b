import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

// Dev-сервер Vite на http://localhost:5173.
//
// Заняття 3/2 — ДВА мікросервіси, тож проксі розводить запити між ними:
//   /api/products/search → search-service (:8081), шлях переписується на /api/search?q=...
//   /api/...             → catalog-service (:8080) — товари, деталі, коментарі
//   /images              → catalog-service (:8080)
//
// ВАЖЛИВО: правило пошуку стоїть ПЕРЕД '/api' — проксі бере ПЕРШИЙ збіг за префіксом.
export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      // пошук іде в search-service; UI звертається на /api/products/search?q=...&mode=...,
      // а search-service слухає /api/search?q=... — тож переписуємо шлях (mode ігнорується).
      '/api/products/search': {
        target: 'http://localhost:8081',
        rewrite: (path) => path.replace('/api/products/search', '/api/search'),
      },
      '/api': 'http://localhost:8080',
      '/images': 'http://localhost:8080',
    },
  },
})
