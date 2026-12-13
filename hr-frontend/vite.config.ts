import { defineConfig, loadEnv } from 'vite'
import react from '@vitejs/plugin-react'

export default defineConfig(({ mode }) => {
  const gateway = loadEnv(mode, process.cwd(), 'VITE_').VITE_GATEWAY_URL || 'http://localhost:8080'
  return {
    plugins: [react()],
    server: {
      port: 5173,
      proxy: {
        // All API and auth traffic → hr-gateway (VITE_GATEWAY_URL, default 8080).
        // /login is a React route, so it must NOT be proxied.
        '/auth': {
          target: gateway,
          changeOrigin: true,
          configure: (proxy) => {
            proxy.on('proxyReq', (_, req) => console.log('[vite-proxy] /auth →', req.method, req.url))
            proxy.on('proxyRes', (res, req) => console.log('[vite-proxy] /auth ←', res.statusCode, req.url))
            proxy.on('error', (err, req) => console.error('[vite-proxy] /auth ERROR', req.url, err.message))
          },
        },
        '/api': {
          target: gateway,
          changeOrigin: true,
          configure: (proxy) => {
            proxy.on('proxyReq', (_, req) => console.log('[vite-proxy] /api →', req.method, req.url))
            proxy.on('proxyRes', (res, req) => console.log('[vite-proxy] /api ←', res.statusCode, req.url))
            proxy.on('error', (err, req) => console.error('[vite-proxy] /api ERROR', req.url, err.message))
          },
        },
      },
    },
  }
})
