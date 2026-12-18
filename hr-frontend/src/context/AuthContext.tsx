import { createContext, useContext, useState, useEffect, type ReactNode } from 'react'
import {
  type LoginResponse, type MembershipInfo, type UserInfo,
  login as apiLogin, logout as apiLogout, restoreSession, switchTenant, withTenantName,
} from '../api/authApi'

interface LoginOutcome {
  mustChangePassword: boolean
  userType: 'PLATFORM' | 'TENANT'
  /** The user belongs to more than one organisation and should pick one. */
  choosesOrganisation: boolean
}

interface AuthContextValue {
  user: UserInfo | null
  memberships: MembershipInfo[]
  loading: boolean
  mustChangePassword: boolean
  login: (username: string, password: string) => Promise<LoginOutcome>
  switchOrganisation: (tenantId: string) => Promise<void>
  logout: () => Promise<void>
}

const AuthContext = createContext<AuthContextValue | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<UserInfo | null>(null)
  const [memberships, setMemberships] = useState<MembershipInfo[]>([])
  const [loading, setLoading] = useState(true)
  const [mustChangePassword, setMustChangePassword] = useState(false)

  const signedIn = (res: LoginResponse) => {
    const list = res.memberships ?? []
    setMemberships(list)
    setUser(withTenantName(res.user, list))
  }

  // On mount: try to restore session from the persisted refresh token
  useEffect(() => {
    restoreSession()
      .then((res) => { if (res) signedIn(res); else setUser(null) })
      .catch(() => setUser(null))
      .finally(() => setLoading(false))
  }, [])

  const login = async (username: string, password: string) => {
    const res = await apiLogin(username, password)
    signedIn(res)
    setMustChangePassword(res.mustChangePassword)
    return {
      mustChangePassword: res.mustChangePassword,
      userType: res.user.userType,
      choosesOrganisation: (res.memberships ?? []).length > 1,
    }
  }

  const switchOrganisation = async (tenantId: string) => {
    signedIn(await switchTenant(tenantId))
  }

  const logout = async () => {
    await apiLogout()
    setUser(null)
    setMemberships([])
    setMustChangePassword(false)
  }

  return (
    <AuthContext.Provider value={{ user, memberships, loading, mustChangePassword, login, switchOrganisation, logout }}>
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const ctx = useContext(AuthContext)
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider')
  return ctx
}
