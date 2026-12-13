import api from './axios'

export type TenantStatus = 'ACTIVE' | 'SUSPENDED' | 'TRIAL' | 'INACTIVE'
export type TenantPlan   = 'STARTER' | 'PROFESSIONAL' | 'ENTERPRISE'

export interface TenantResponse {
  id: string
  name: string
  plan: TenantPlan
  status: TenantStatus
  adminEmail: string
  userCount: number
  maxRecruiters?: number
  maxViewers?: number
  storageLimitMb?: number
  resumeUploadLimit?: number
  subscriptionExpiresAt?: string
  createdAt: string
  suspendedAt?: string
}

export interface CreateTenantRequest {
  name: string
  plan: TenantPlan
  adminEmail: string
  adminFirstName: string
  adminLastName: string
  adminPassword: string
}

export interface PageResponse<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
}

export interface PlatformStats {
  totalTenants: number
  activeTenants: number
  suspendedTenants: number
  totalUsers: number
  totalSubscriptions: number
  newTenantsThisMonth: number
}

export interface AuditLogResponse {
  id: string
  tenantId?: string
  actorEmail: string
  action: string
  details?: string
  createdAt: string
}

export interface UpdateSubscriptionRequest {
  plan: TenantPlan
  maxRecruiters: number
  maxViewers: number
  storageLimitMb: number
  resumeUploadLimit: number
  subscriptionExpiresAt?: string
}

export interface UpdateLicenseRequest {
  maxRecruiters: number
  maxViewers: number
  storageLimitMb: number
  resumeUploadLimit: number
}

// ── Tenants ──────────────────────────────────────────────────────────────────

export const getTenants = async (params?: {
  status?: TenantStatus | ''
  search?: string
  page?: number
  size?: number
}): Promise<PageResponse<TenantResponse>> => {
  const { data } = await api.get<PageResponse<TenantResponse>>('/api/platform/tenants', { params })
  return data
}

export const getTenant = async (id: string): Promise<TenantResponse> => {
  const { data } = await api.get<TenantResponse>(`/api/platform/tenants/${id}`)
  return data
}

export const createTenant = async (request: CreateTenantRequest): Promise<TenantResponse> => {
  const { data } = await api.post<TenantResponse>('/api/platform/tenants', request)
  return data
}

export const updateTenant = async (id: string, request: Partial<CreateTenantRequest>): Promise<TenantResponse> => {
  const { data } = await api.put<TenantResponse>(`/api/platform/tenants/${id}`, request)
  return data
}

export const suspendTenant = async (id: string): Promise<void> => {
  await api.put(`/api/platform/tenants/${id}/suspend`)
}

export const activateTenant = async (id: string): Promise<void> => {
  await api.put(`/api/platform/tenants/${id}/activate`)
}

export const deactivateTenant = async (id: string): Promise<void> => {
  await api.put(`/api/platform/tenants/${id}/deactivate`)
}

export const deleteTenant = async (id: string): Promise<void> => {
  await api.delete(`/api/platform/tenants/${id}`)
}

// ── Stats / Dashboard ─────────────────────────────────────────────────────────

export const getPlatformStats = async (): Promise<PlatformStats> => {
  const { data } = await api.get<PlatformStats>('/api/platform/stats')
  return data
}

// ── Subscriptions ─────────────────────────────────────────────────────────────

export const getSubscriptions = async (): Promise<TenantResponse[]> => {
  // The API is paged; the Subscriptions screen shows the first 100 tenants
  const { data } = await api.get<PageResponse<TenantResponse>>('/api/platform/subscriptions', { params: { size: 100 } })
  return data.content
}

export const updateSubscription = async (id: string, request: UpdateSubscriptionRequest): Promise<TenantResponse> => {
  const { data } = await api.put<TenantResponse>(`/api/platform/tenants/${id}/subscription`, request)
  return data
}

export const renewSubscription = async (id: string, months: number): Promise<TenantResponse> => {
  const { data } = await api.put<TenantResponse>(`/api/platform/tenants/${id}/subscription/renew`, null, { params: { months } })
  return data
}

export const cancelSubscription = async (id: string): Promise<TenantResponse> => {
  const { data } = await api.put<TenantResponse>(`/api/platform/tenants/${id}/subscription/cancel`)
  return data
}

export const updateLicense = async (id: string, request: UpdateLicenseRequest): Promise<TenantResponse> => {
  const { data } = await api.put<TenantResponse>(`/api/platform/tenants/${id}/license`, request)
  return data
}

// ── Audit Logs ─────────────────────────────────────────────────────────────────

export const getAuditLogs = async (params?: {
  tenantId?: string
  action?: string
  page?: number
  size?: number
}): Promise<PageResponse<AuditLogResponse>> => {
  const { data } = await api.get<PageResponse<AuditLogResponse>>('/api/platform/audit', { params })
  return data
}

// ── Support ────────────────────────────────────────────────────────────────────

export const resetUserPassword = async (email: string, newPassword: string): Promise<void> => {
  await api.post('/api/platform/reset-password', { email, newPassword })
}

export const unlockUser = async (email: string): Promise<void> => {
  await api.post('/api/platform/unlock-user', { email })
}
