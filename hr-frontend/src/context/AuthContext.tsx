import { createContext, useContext, useState, useEffect, type ReactNode } from 'react'
import { type UserInfo, login as apiLogin, logout as apiLogout, restoreSession } from '../api/authApi'

interface AuthContextValue {
  user: UserInfo | null
  loading: boolean
  mustChangePassword: boolean
  login: (username: string, password: string) => Promise<{ mustChangePassword: boolean; userType: 'PLATFORM' | 'TENANT' }>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserInfo | null>(null)
  const [loading, setLoading] = useState(true)
  const [mustChangePassword, setMustChangePassword] = useState(false)

  // On mount: try to restore session from the persisted refresh token
  useEffect(() => {
    restoreSession()
      .then((u) => setUser(u))
      .catch(() => setUser(null))
      .finally(() => setLoading(false))
  }, [])

  const login = async (username: string, password: string) => {
    const res = await apiLogin(username, password)
    setUser(res.user)
    setMustChangePassword(res.mustChangePassword)
    return { mustChangePassword: res.mustChangePassword, userType: res.user.userType }
  }

  const logout = async () => {
    await apiLogout()
    setUser(null)
    setMustChangePassword(false)
  }

  return (
    <AuthContext.Provider value={{ user, loading, mustChangePassword, login, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
