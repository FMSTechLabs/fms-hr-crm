import axios from 'axios'

// Access token lives in memory (never in localStorage — XSS protection)
let accessToken: string | null = null

export function setAccessToken(token: string | null) {
  accessToken = token
}

export function getAccessToken() {
  return accessToken
}

const api = axios.create({
  // Set per environment in .env.development / .env.preprod / .env.production
  baseURL: import.meta.env.VITE_API_BASE_URL || undefined,
  withCredentials: false,
  headers: { 'Content-Type': 'application/json' },
  timeout: 10000, // 10s — prevents requests from hanging indefinitely
})

// Attach Bearer token to every request
api.interceptors.request.use((config) => {
  console.log('[axios] REQUEST', config.method?.toUpperCase(), config.url)
  if (accessToken) {
    config.headers.Authorization = `Bearer ${accessToken}`
  }
  return config
})

// On 401 — try to silently refresh, then retry the original request once.
// Never auto-refresh for /auth/login or /auth/refresh calls themselves.
api.interceptors.response.use(
  (res) => {
    console.log('[axios] RESPONSE', res.status, res.config.url)
    return res
  },
  async (err) => {
    console.error('[axios] ERROR', err.response?.status, err.config?.url, err.message)

    const original = err.config as typeof err.config & { _retry?: boolean }
    const url = original?.url ?? ''
    const isAuthCall = url.includes('/auth/login') || url.includes('/auth/refresh')

    if (err.response?.status === 401 && !original._retry && !isAuthCall) {
      original._retry = true
      const storedRefresh = localStorage.getItem('refreshToken')
      if (storedRefresh && storedRefresh !== 'null' && storedRefresh !== 'undefined') {
        try {
          // Use api (with timeout) not raw axios
          const { data } = await api.post('/auth/refresh', { refreshToken: storedRefresh })
          setAccessToken(data.accessToken)
          if (data.refreshToken) localStorage.setItem('refreshToken', data.refreshToken)
          original.headers.Authorization = `Bearer ${data.accessToken}`
          return api(original)
        } catch {
          // refresh failed — fall through to redirect
        }
      }
      setAccessToken(null)
      localStorage.removeItem('refreshToken')
      if (window.location.pathname !== '/login') {
        window.location.href = '/login'
      }
    }

    return Promise.reject(err)
  }
)

export default api
