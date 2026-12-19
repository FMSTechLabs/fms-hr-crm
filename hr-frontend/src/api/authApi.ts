import api, { refreshSession, setAccessToken } from './axios'

export interface UserInfo {
  id: string
  name: string
  email: string
  role: string
  tenantId: string | null
  tenantName: string | null
  userType: 'PLATFORM' | 'TENANT'
  emailVerified: boolean
}

/** One organisation the signed-in person belongs to. */
export interface MembershipInfo {
  tenantId: string
  tenantName: string | null
  role: string
  current: boolean
}

export interface LoginResponse {
  accessToken: string
  refreshToken: string
  expiresIn: number
  mustChangePassword: boolean
  user: UserInfo
  /** Every organisation the user can work in; more than one means they pick one. */
  memberships: MembershipInfo[]
}

/** The user's name for the organisation the session works in. */
export const withTenantName = (user: UserInfo, memberships: MembershipInfo[]): UserInfo => ({
  ...user,
  tenantName: memberships.find((m) => m.current)?.tenantName ?? user.tenantName ?? null,
})

/** Moves to another of the user's organisations: a new session there; the current one ends. */
export const switchTenant = async (tenantId: string): Promise<LoginResponse> => {
  const { data } = await api.post<LoginResponse>('/auth/switch-tenant', { tenantId })
  setAccessToken(data.accessToken)
  localStorage.setItem('refreshToken', data.refreshToken)
  return data
}

/** Login — calls auth service, stores tokens, returns full response. */
export const login = async (username: string, password: string): Promise<LoginResponse> => {
  console.log('[authApi] login() called for user:', username)
  // Clear any stale in-memory token so the backend doesn't reject the request
  setAccessToken(null)
  const { data } = await api.post<LoginResponse>('/auth/login', { username, password })
  console.log('[authApi] login response:', data)
  setAccessToken(data.accessToken)
  if (data.refreshToken) localStorage.setItem('refreshToken', data.refreshToken)
  return data
}

export interface InvitationPreview {
  email: string
  firstName: string | null
  lastName: string | null
  /** The tenant's name; null for platform staff. */
  workspaceName: string | null
  role: string
  expiresAt: string
  /** They already have an account (in another organisation): no password to choose. */
  existingAccount: boolean
}

/** What an invitation link is for. The token is sent in the body, never in a URL. */
export const previewInvitation = async (token: string): Promise<InvitationPreview> => {
  const { data } = await api.post<InvitationPreview>('/auth/invitations/preview', { token })
  return data
}

/** Accepts an invitation: sets the password and records consent to the terms. Sign in afterwards. */
export const acceptInvitation = async (token: string, password: string | null, acceptTerms: boolean): Promise<void> => {
  await api.post('/auth/invitations/accept', { token, password, acceptTerms })
}

/** Logout — revokes the refresh token on the server and clears local tokens. */
export const logout = async (): Promise<void> => {
  const refreshToken = localStorage.getItem('refreshToken')
  if (refreshToken) {
    await api.post('/auth/logout', { refreshToken }).catch(() => {/* best-effort */})
  }
  setAccessToken(null)
  localStorage.removeItem('refreshToken')
}

/**
 * Restore session on page load.
 * Uses the persisted refresh token to obtain a fresh access token.
 * Returns the UserInfo, or null if no valid session exists.
 */
export const restoreSession = async (): Promise<LoginResponse | null> => {
  const refreshToken = localStorage.getItem('refreshToken')
  // Guard against literal "null"/"undefined" strings left by broken code paths
  if (!refreshToken || refreshToken === 'null' || refreshToken === 'undefined') {
    localStorage.removeItem('refreshToken')
    return null
  }
  try {
    return (await refreshSession()) as LoginResponse
  } catch {
    setAccessToken(null)
    localStorage.removeItem('refreshToken')
    return null
  }
}

/** Emails a reset link if the address has an account. The server answers the same either way. */
export const forgotPassword = async (email: string): Promise<void> => {
  await api.post('/auth/password/forgot', { email })
}

/** Sets a new password from a reset link; every session ends. */
export const resetPassword = async (token: string, newPassword: string): Promise<void> => {
  await api.post('/auth/password/reset', { token, newPassword })
}

/** Emails the signed-in user a link to confirm their address. */
export const sendVerificationEmail = async (): Promise<void> => {
  await api.post('/auth/email/verification')
}

/** Confirms an email address from the emailed link. */
export const verifyEmail = async (token: string): Promise<void> => {
  await api.post('/auth/email/verify', { token })
}

export const changePassword = async (currentPassword: string, newPassword: string) => {
  const { data } = await api.post('/auth/change-password', { currentPassword, newPassword })
  return data
}

// ── My sessions and sign-in history ───────────────────────────────────────────

export interface SessionInfo {
  id: string
  createdAt: string
  lastUsedAt: string | null
  expiresAt: string
  ipAddress: string | null
  userAgent: string | null
  current: boolean
}

export interface LoginEvent {
  at: string
  outcome: string
  ipAddress: string | null
  userAgent: string | null
}

export const getSessions = async (): Promise<SessionInfo[]> => {
  const { data } = await api.get<SessionInfo[]>('/auth/sessions')
  return data
}

export const endSession = async (id: string): Promise<void> => {
  await api.delete(`/auth/sessions/${id}`)
}

export const endOtherSessions = async (): Promise<void> => {
  await api.post('/auth/sessions/revoke-others')
}

export const getLoginHistory = async (): Promise<LoginEvent[]> => {
  const { data } = await api.get<LoginEvent[]>('/auth/login-history')
  return data
}
