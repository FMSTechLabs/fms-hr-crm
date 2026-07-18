import api from './axios'

// ── Enums ─────────────────────────────────────────────────────────────────────

export type LeadStatus         = 'NEW' | 'CONTACTED' | 'QUALIFIED' | 'PROPOSAL' | 'NEGOTIATION' | 'CLOSED_WON' | 'CLOSED_LOST'
export type PropertyCategory   = 'RESIDENTIAL' | 'COMMERCIAL' | 'LAND' | 'INDUSTRIAL'
export type PropertyStatus     = 'AVAILABLE' | 'SOLD' | 'RENTED' | 'UNDER_OFFER' | 'OFF_MARKET'
export type AppointmentStatus  = 'SCHEDULED' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW'
export type DealStatus         = 'OPEN' | 'UNDER_CONTRACT' | 'CLOSED_WON' | 'CLOSED_LOST'
export type TaskStatus         = 'TODO' | 'IN_PROGRESS' | 'DONE' | 'CANCELLED'
export type TenantUserRole     = 'ADMIN' | 'AGENT' | 'VIEWER'
export type UserStatus         = 'ACTIVE' | 'INACTIVE' | 'SUSPENDED'

// ── Response Types ─────────────────────────────────────────────────────────────

export interface DashboardResponse {
  totalLeads: number
  totalClients: number
  totalProperties: number
  totalDeals: number
  openDeals: number
  closedDeals: number
  totalUsers: number
}

export interface UserResponse {
  id: number
  tenantId: number
  firstName: string
  lastName: string
  email: string
  role: TenantUserRole
  status: UserStatus
  teamId?: number
  createdAt: string
}

export interface TeamResponse {
  id: number
  tenantId: number
  name: string
  description?: string
  leadAgentId?: number
  createdAt: string
}

export interface LeadResponse {
  id: number
  tenantId: number
  firstName: string
  lastName?: string
  email?: string
  phone?: string
  source?: string
  status: LeadStatus
  assignedAgentId?: number
  notes?: string
  createdAt: string
  updatedAt?: string
}

export interface ClientResponse {
  id: number
  tenantId: number
  firstName: string
  lastName?: string
  email?: string
  phone?: string
  leadId?: number
  assignedAgentId?: number
  createdAt: string
}

export interface PropertyResponse {
  id: number
  tenantId: number
  title: string
  description?: string
  category: PropertyCategory
  status: PropertyStatus
  price?: number
  address?: string
  city?: string
  bedrooms?: number
  bathrooms?: number
  areaSqFt?: number
  ownerId?: number
  assignedAgentId?: number
  createdAt: string
  updatedAt?: string
}

export interface AppointmentResponse {
  id: number
  tenantId: number
  clientId: number
  propertyId?: number
  agentId: number
  scheduledAt: string
  status: AppointmentStatus
  notes?: string
  createdAt: string
}

export interface NoteResponse {
  id: number
  tenantId: number
  entityType: string
  entityId: number
  content: string
  authorId: number
  createdAt: string
}

export interface TaskResponse {
  id: number
  tenantId: number
  title: string
  description?: string
  status: TaskStatus
  assignedToId?: number
  dueDate?: string
  entityType?: string
  entityId?: number
  createdAt: string
  updatedAt?: string
}

export interface DealResponse {
  id: number
  tenantId: number
  propertyId: number
  clientId: number
  agentId: number
  status: DealStatus
  salePrice?: number
  commission?: number
  closedAt?: string
  createdAt: string
  updatedAt?: string
}

export interface CompanySettingsResponse {
  id: number
  tenantId: number
  companyName?: string
  logoUrl?: string
  timezone: string
  currency: string
  leadSources?: string
  updatedAt?: string
}

export interface OfficeLocationResponse {
  id: number
  tenantId: number
  name: string
  address?: string
  city?: string
  phone?: string
  isHeadquarters: boolean
  createdAt: string
}

// ── Dashboard ─────────────────────────────────────────────────────────────────

export const getDashboard = async (role: string): Promise<DashboardResponse> => {
  const prefix = role === 'TENANT_ADMIN' ? '/api/tenant/admin' : '/api/tenant/viewer'
  const { data } = await api.get<DashboardResponse>(`${prefix}/dashboard`)
  return data
}

// ── Leads ─────────────────────────────────────────────────────────────────────

export const getLeads = async (role: string): Promise<LeadResponse[]> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<LeadResponse[]>(`${prefix}/leads`)
  return data
}

export const getLead = async (id: number, role: string): Promise<LeadResponse> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<LeadResponse>(`${prefix}/leads/${id}`)
  return data
}

export const createLead = async (request: {
  firstName: string; lastName?: string; email?: string; phone?: string; source?: string; status?: LeadStatus; notes?: string
}): Promise<LeadResponse> => {
  const { data } = await api.post<LeadResponse>('/api/tenant/agent/leads', request)
  return data
}

export const updateLead = async (id: number, request: Partial<{
  firstName: string; lastName: string; email: string; phone: string; source: string; status: LeadStatus; notes: string
}>): Promise<LeadResponse> => {
  const { data } = await api.put<LeadResponse>(`/api/tenant/agent/leads/${id}`, request)
  return data
}

export const assignLead = async (leadId: number, agentId: number): Promise<LeadResponse> => {
  const { data } = await api.patch<LeadResponse>(`/api/tenant/admin/leads/${leadId}/assign`, { agentId })
  return data
}

// ── Clients ───────────────────────────────────────────────────────────────────

export const getClients = async (role: string): Promise<ClientResponse[]> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<ClientResponse[]>(`${prefix}/clients`)
  return data
}

export const getClient = async (id: number, role: string): Promise<ClientResponse> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<ClientResponse>(`${prefix}/clients/${id}`)
  return data
}

export const createClient = async (request: {
  firstName: string; lastName?: string; email?: string; phone?: string; leadId?: number
}): Promise<ClientResponse> => {
  const { data } = await api.post<ClientResponse>('/api/tenant/agent/clients', request)
  return data
}

// ── Properties ────────────────────────────────────────────────────────────────

export const getProperties = async (role: string): Promise<PropertyResponse[]> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<PropertyResponse[]>(`${prefix}/properties`)
  return data
}

export const getProperty = async (id: number, role: string): Promise<PropertyResponse> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<PropertyResponse>(`${prefix}/properties/${id}`)
  return data
}

export const createProperty = async (request: {
  title: string; description?: string; category: PropertyCategory; price?: number;
  address?: string; city?: string; bedrooms?: number; bathrooms?: number; areaSqFt?: number; ownerId?: number
}): Promise<PropertyResponse> => {
  const { data } = await api.post<PropertyResponse>('/api/tenant/agent/properties', request)
  return data
}

export const updateProperty = async (id: number, request: Partial<{
  title: string; description: string; category: PropertyCategory; status: PropertyStatus;
  price: number; address: string; city: string; bedrooms: number; bathrooms: number;
  areaSqFt: number; ownerId: number; assignedAgentId: number
}>): Promise<PropertyResponse> => {
  const { data } = await api.put<PropertyResponse>(`/api/tenant/agent/properties/${id}`, request)
  return data
}

// ── Appointments ──────────────────────────────────────────────────────────────

export const getAppointments = async (role: string): Promise<AppointmentResponse[]> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<AppointmentResponse[]>(`${prefix}/appointments`)
  return data
}

export const createAppointment = async (request: {
  clientId: number; propertyId?: number; scheduledAt: string; notes?: string
}): Promise<AppointmentResponse> => {
  const { data } = await api.post<AppointmentResponse>('/api/tenant/agent/appointments', request)
  return data
}

export const updateAppointmentStatus = async (id: number, status: AppointmentStatus): Promise<AppointmentResponse> => {
  const { data } = await api.patch<AppointmentResponse>(`/api/tenant/agent/appointments/${id}/status?status=${status}`)
  return data
}

// ── Notes ─────────────────────────────────────────────────────────────────────

export const getNotes = async (entityType: string, entityId: number): Promise<NoteResponse[]> => {
  const { data } = await api.get<NoteResponse[]>(`/api/tenant/agent/notes?entityType=${entityType}&entityId=${entityId}`)
  return data
}

export const createNote = async (request: { entityType: string; entityId: number; content: string }): Promise<NoteResponse> => {
  const { data } = await api.post<NoteResponse>('/api/tenant/agent/notes', request)
  return data
}

export const deleteNote = async (id: number): Promise<void> => {
  await api.delete(`/api/tenant/agent/notes/${id}`)
}

// ── Tasks ─────────────────────────────────────────────────────────────────────

export const getTasks = async (): Promise<TaskResponse[]> => {
  const { data } = await api.get<TaskResponse[]>('/api/tenant/agent/tasks')
  return data
}

export const createTask = async (request: {
  title: string; description?: string; assignedToId?: number; dueDate?: string; entityType?: string; entityId?: number
}): Promise<TaskResponse> => {
  const { data } = await api.post<TaskResponse>('/api/tenant/agent/tasks', request)
  return data
}

export const updateTask = async (id: number, request: Partial<{
  title: string; description: string; status: TaskStatus; assignedToId: number; dueDate: string
}>): Promise<TaskResponse> => {
  const { data } = await api.put<TaskResponse>(`/api/tenant/agent/tasks/${id}`, request)
  return data
}

// ── Deals ─────────────────────────────────────────────────────────────────────

export const getDeals = async (role: string): Promise<DealResponse[]> => {
  const prefix = role === 'VIEWER' ? '/api/tenant/viewer' : '/api/tenant/agent'
  const { data } = await api.get<DealResponse[]>(`${prefix}/deals`)
  return data
}

export const createDeal = async (request: {
  propertyId: number; clientId: number; salePrice?: number; commission?: number
}): Promise<DealResponse> => {
  const { data } = await api.post<DealResponse>('/api/tenant/agent/deals', request)
  return data
}

export const updateDeal = async (id: number, request: Partial<{
  status: DealStatus; salePrice: number; commission: number
}>): Promise<DealResponse> => {
  const { data } = await api.put<DealResponse>(`/api/tenant/agent/deals/${id}`, request)
  return data
}

// ── Admin: Users ──────────────────────────────────────────────────────────────

export const getUsers = async (): Promise<UserResponse[]> => {
  const { data } = await api.get<UserResponse[]>('/api/tenant/admin/users')
  return data
}

export const createUser = async (request: {
  firstName: string; lastName: string; email: string; password: string; role: TenantUserRole; teamId?: string
}): Promise<UserResponse> => {
  const { data } = await api.post<UserResponse>('/api/tenant/admin/users', request)
  return data
}

export const updateUser = async (id: number, request: Partial<{
  firstName: string; lastName: string; role: TenantUserRole; status: UserStatus; teamId: number
}>): Promise<UserResponse> => {
  const { data } = await api.put<UserResponse>(`/api/tenant/admin/users/${id}`, request)
  return data
}

export const deleteUser = async (id: number): Promise<void> => {
  await api.delete(`/api/tenant/admin/users/${id}`)
}

// ── Admin: Teams ──────────────────────────────────────────────────────────────

export const getTeams = async (): Promise<TeamResponse[]> => {
  const { data } = await api.get<TeamResponse[]>('/api/tenant/admin/teams')
  return data
}

export const createTeam = async (request: { name: string; description?: string; leadAgentId?: number }): Promise<TeamResponse> => {
  const { data } = await api.post<TeamResponse>('/api/tenant/admin/teams', request)
  return data
}

export const deleteTeam = async (id: number): Promise<void> => {
  await api.delete(`/api/tenant/admin/teams/${id}`)
}

// ── Admin: Settings ───────────────────────────────────────────────────────────

export const getCompanySettings = async (isAdmin = false): Promise<CompanySettingsResponse> => {
  const prefix = isAdmin ? '/api/tenant/admin' : '/api/tenant/viewer'
  const { data } = await api.get<CompanySettingsResponse>(`${prefix}/settings`)
  return data
}

export const updateCompanySettings = async (request: Partial<{
  companyName: string; logoUrl: string; timezone: string; currency: string; leadSources: string
}>): Promise<CompanySettingsResponse> => {
  const { data } = await api.put<CompanySettingsResponse>('/api/tenant/admin/settings', request)
  return data
}

export const getOffices = async (isAdmin = false): Promise<OfficeLocationResponse[]> => {
  const prefix = isAdmin ? '/api/tenant/admin' : '/api/tenant/viewer'
  const { data } = await api.get<OfficeLocationResponse[]>(`${prefix}/settings/offices`)
  return data
}

export const createOffice = async (request: {
  name: string; address?: string; city?: string; phone?: string; isHeadquarters?: boolean
}): Promise<OfficeLocationResponse> => {
  const { data } = await api.post<OfficeLocationResponse>('/api/tenant/admin/settings/offices', request)
  return data
}

export const deleteOffice = async (id: number): Promise<void> => {
  await api.delete(`/api/tenant/admin/settings/offices/${id}`)
}
