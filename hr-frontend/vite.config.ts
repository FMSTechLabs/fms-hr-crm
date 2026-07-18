import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig({
  plugins: [react()],
  server: {
    port: 5173,
    proxy: {
      // All API and auth traffic → hr-gateway (8080)
      '/auth': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        configure: (proxy) => {
          proxy.on('proxyReq', (_, req) => console.log('[vite-proxy] /auth →', req.method, req.url))
          proxy.on('proxyRes', (res, req) => console.log('[vite-proxy] /auth ←', res.statusCode, req.url))
          proxy.on('error', (err, req) => console.error('[vite-proxy] /auth ERROR', req.url, err.message))
        },
      },
      '/api': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        configure: (proxy) => {
          proxy.on('proxyReq', (_, req) => console.log('[vite-proxy] /api →', req.method, req.url))
          proxy.on('proxyRes', (res, req) => console.log('[vite-proxy] /api ←', res.statusCode, req.url))
          proxy.on('error', (err, req) => console.error('[vite-proxy] /api ERROR', req.url, err.message))
        },
      },
      '/login': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        configure: (proxy) => {
          proxy.on('proxyReq', (_, req) => console.log('[vite-proxy] /login →', req.method, req.url))
          proxy.on('proxyRes', (res, req) => console.log('[vite-proxy] /login ←', res.statusCode, req.url))
          proxy.on('error', (err, req) => console.error('[vite-proxy] /login ERROR', req.url, err.message))
        },
      },
      '/logout': {
        target: 'http://localhost:8080',
        changeOrigin: true,
        configure: (proxy) => {
          proxy.on('proxyReq', (_, req) => console.log('[vite-proxy] /logout →', req.method, req.url))
          proxy.on('proxyRes', (res, req) => console.log('[vite-proxy] /logout ←', res.statusCode, req.url))
          proxy.on('error', (err, req) => console.error('[vite-proxy] /logout ERROR', req.url, err.message))
        },
      },
    },
  },
})
