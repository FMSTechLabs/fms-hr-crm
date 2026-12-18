import api from './axios'

export interface Subscription {
  plan: string
  planName: string
  monthlyPrice: number | null
  currency: string | null
  status: string
  expiresAt: string | null
  maxRecruiters: number | null
  maxViewers: number | null
  storageLimitMb: number | null
  createdAt: string | null
}

export interface AccountOverview {
  subscription: Subscription
  activeUsers: number
  pendingInvitations: number
  teamSeatsUsed: number
  teamSeatsLimit: number | null
  viewerSeatsUsed: number
  viewerSeatsLimit: number | null
  leads: number
  clients: number
  properties: number
  aiCallMinutesThisMonth: number
  storageUsedMb: number | null
  storageLimitMb: number | null
}

export interface NotificationSettings {
  leadAssigned: boolean
  appointmentReminders: boolean
  taskDue: boolean
  dailySummary: boolean
  billingAlerts: boolean
  billingEmail: string | null
}

export type AccountRequestType = 'SUPPORT' | 'DATA_EXPORT' | 'CANCELLATION'

export interface AccountRequest {
  id: string
  type: AccountRequestType
  status: 'OPEN' | 'IN_PROGRESS' | 'RESOLVED' | 'WITHDRAWN'
  subject: string
  message: string | null
  requestedBy: string
  resolutionNote: string | null
  createdAt: string
  resolvedAt: string | null
}

export interface AuditEntry { actor: string; action: string; details: string; at: string }

const BASE = '/api/tenant/account'

export const getAccountOverview = () => api.get<AccountOverview>(`${BASE}/overview`).then(r => r.data)
export const getNotificationSettings = () =>
  api.get<NotificationSettings>(`${BASE}/notification-settings`).then(r => r.data)
export const saveNotificationSettings = (s: NotificationSettings) =>
  api.put<NotificationSettings>(`${BASE}/notification-settings`, s).then(r => r.data)
export const getAccountRequests = () => api.get<AccountRequest[]>(`${BASE}/requests`).then(r => r.data)
export const createAccountRequest = (type: AccountRequestType, subject?: string, message?: string) =>
  api.post<AccountRequest>(`${BASE}/requests`, { type, subject, message }).then(r => r.data)
export const withdrawAccountRequest = (id: string) =>
  api.post<AccountRequest>(`${BASE}/requests/${id}/withdraw`).then(r => r.data)
export const getAuditHistory = (page = 0, size = 50) =>
  api.get<AuditEntry[]>(`${BASE}/audit`, { params: { page, size } }).then(r => r.data)

/** Platform staff: customers' requests. */
export interface PlatformAccountRequest extends AccountRequest {
  tenantId: string
  tenantName: string
  handledBy: string | null
}
export const getPlatformRequests = (openOnly: boolean) =>
  api.get<{ content: PlatformAccountRequest[] }>('/api/platform/account-requests', { params: { openOnly, size: 100 } })
    .then(r => r.data.content)
export const handlePlatformRequest = (id: string, status: 'IN_PROGRESS' | 'RESOLVED', resolutionNote?: string) =>
  api.put<PlatformAccountRequest>(`/api/platform/account-requests/${id}`, { status, resolutionNote }).then(r => r.data)

export const REQUEST_LABEL: Record<AccountRequestType, string> = {
  SUPPORT: 'Support', DATA_EXPORT: 'Data export', CANCELLATION: 'Close account',
}

/** "USER_ROLE_CHANGED" → "User role changed". */
export const readableAction = (action: string) =>
  action.charAt(0) + action.slice(1).toLowerCase().replace(/_/g, ' ')

export function apiError(err: unknown, fallback: string) {
  const r = (err as { response?: { data?: { message?: string; error?: string } } })?.response
  return r?.data?.message ?? r?.data?.error ?? fallback
}
