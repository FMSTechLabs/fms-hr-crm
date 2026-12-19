import axios from 'axios'

// Access token lives in memory (never in localStorage — XSS protection)
let accessToken: string | null = null

export function setAccessToken(token: string | null) {
  accessToken = token
}

export function getAccessToken() {
  return accessToken
}

/** Sent on window when the server refuses a change because the subscription is read-only. */
export const READ_ONLY_EVENT = 'subscription-read-only'

const api = axios.create({
  // Set per environment in .env.development / .env.preprod / .env.production
  baseURL: import.meta.env.VITE_API_BASE_URL || undefined,
  withCredentials: false,
  headers: { 'Content-Type': 'application/json' },
  timeout: 10000, // 10s — prevents requests from hanging indefinitely
})

const storedRefreshToken = () => {
  const token = localStorage.getItem('refreshToken')
  return token && token !== 'null' && token !== 'undefined' ? token : null
}

let refreshInFlight: Promise<{ accessToken: string; refreshToken: string; user: unknown }> | null = null

/**
 * Swaps the stored refresh token for a new pair. Calls made at the same time share one request: the server uses a
 * refresh token once, and a token that comes back long after it was replaced ends the session (stolen token).
 * If another tab swapped it first, the newer token from storage is used.
 */
export function refreshSession() {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      const token = storedRefreshToken()
      if (!token) throw new Error('No refresh token')
      try {
        const { data } = await api.post('/auth/refresh', { refreshToken: token })
        return data
      } catch (err) {
        const newer = storedRefreshToken()
        if (!newer || newer === token) throw err
        const { data } = await api.post('/auth/refresh', { refreshToken: newer })
        return data
      }
    })()
      .then((data) => {
        setAccessToken(data.accessToken)
        localStorage.setItem('refreshToken', data.refreshToken)
        return data
      })
      .finally(() => { refreshInFlight = null })
  }
  return refreshInFlight
}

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

    const body = err.response?.data as { error?: string; message?: string } | undefined
    if (err.response?.status === 402 && body?.error === 'SUBSCRIPTION_READ_ONLY') {
      window.dispatchEvent(new CustomEvent(READ_ONLY_EVENT, { detail: body.message }))
    }

    if (err.response?.status === 401 && !original._retry && !isAuthCall) {
      original._retry = true
      if (storedRefreshToken()) {
        try {
          const data = await refreshSession()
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
