import api from './axios'
import { isReadOnly, managesTenant } from '../auth/roles'

// ── Enums ─────────────────────────────────────────────────────────────────────

export type LeadStatus         = 'NEW' | 'CONTACTED' | 'QUALIFIED' | 'PROPOSAL' | 'NEGOTIATION' | 'CLOSED_WON' | 'CLOSED_LOST'
export type PropertyCategory   = 'RESIDENTIAL' | 'COMMERCIAL' | 'LAND' | 'INDUSTRIAL'
export type PropertyStatus     = 'AVAILABLE' | 'SOLD' | 'RENTED' | 'UNDER_OFFER' | 'OFF_MARKET'
export type AppointmentStatus  = 'SCHEDULED' | 'COMPLETED' | 'CANCELLED' | 'NO_SHOW'
export type DealStatus         = 'OPEN' | 'UNDER_CONTRACT' | 'CLOSED_WON' | 'CLOSED_LOST'
export type TaskStatus         = 'TODO' | 'IN_PROGRESS' | 'DONE' | 'CANCELLED'
export type TenantUserRole     = 'OWNER' | 'ADMIN' | 'MANAGER' | 'AGENT' | 'FINANCE' | 'VIEWER'
export type UserStatus         = 'INVITED' | 'ACTIVE' | 'SUSPENDED' | 'DEACTIVATED'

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
  id: string
  tenantId: string
  authUserId?: string   // auth-service user id: the value stored in assignedAgentId / assignedToId
  firstName: string
  lastName: string
  email: string
  role: TenantUserRole
  status: UserStatus
  teamId?: string
  createdAt: string
  customRoleId?: string | null
}

export interface TeamResponse {
  id: string
  tenantId: string
  name: string
  description?: string
  leadAgentId?: string
  createdAt: string
}

export interface LeadResponse {
  id: string
  tenantId: string
  firstName: string
  lastName?: string
  email?: string
  phone?: string
  source?: string
  status: LeadStatus
  assignedAgentId?: string
  notes?: string
  createdAt: string
  updatedAt?: string
  interestLevel?: string | null
  aiCallCount: number
  aiLastCallAt?: string | null
  doNotCall: boolean
  aiInsight?: LeadAiInsight | null
}

export interface LeadAiInsight {
  status: 'QUEUED' | 'DONE' | 'FAILED'
  score: number | null; label: 'HOT' | 'WARM' | 'COLD' | null; reason: string | null; nextAction: string | null
  followUpOn: string | null; scoredAt: string | null
}

export interface ClientResponse {
  id: string
  tenantId: string
  firstName: string
  lastName?: string
  email?: string
  phone?: string
  leadId?: string
  assignedAgentId?: string
  createdAt: string
}

export interface PropertyResponse {
  id: string
  tenantId: string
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
  ownerId?: string
  assignedAgentId?: string
  createdAt: string
  updatedAt?: string
}

export interface AppointmentResponse {
  id: string
  tenantId: string
  clientId: string
  propertyId?: string
  agentId: string
  scheduledAt: string
  status: AppointmentStatus
  notes?: string
  createdAt: string
}

export interface NoteResponse {
  id: string
  tenantId: string
  entityType: string
  entityId: string
  content: string
  authorId: string
  createdAt: string
}

export interface TaskResponse {
  id: string
  tenantId: string
  title: string
  description?: string
  status: TaskStatus
  assignedToId?: string
  dueDate?: string
  entityType?: string
  entityId?: string
  createdAt: string
  updatedAt?: string
}

export interface DealResponse {
  id: string
  tenantId: string
  propertyId: string
  clientId: string
  agentId: string
  status: DealStatus
  salePrice?: number
  commission?: number
  closedAt?: string
  createdAt: string
  updatedAt?: string
}

export interface CompanySettingsResponse {
  id: string
  tenantId: string
  companyName?: string
  logoUrl?: string
  timezone: string
  currency: string
  leadSources?: string
  updatedAt?: string
}

export interface OfficeLocationResponse {
  id: string
  tenantId: string
  name: string
  address?: string
  city?: string
  phone?: string
  isHeadquarters: boolean
  createdAt: string
}

// ── Role-aware URL prefixes ───────────────────────────────────────────────────

// Lists: admins see every record in the tenant, agents only their own, viewers read-only.
// Managers and agents use the agent API, which shows their team's or their own records.
const listPrefix = (role: string) =>
  managesTenant(role) ? '/api/tenant/admin'
    : isReadOnly(role) ? '/api/tenant/viewer'
    : '/api/tenant/agent'

// Single records: viewers use the read-only API, admins and agents the agent API.
const detailPrefix = (role: string) =>
  isReadOnly(role) ? '/api/tenant/viewer' : '/api/tenant/agent'

// ── Dashboard ─────────────────────────────────────────────────────────────────

export const getDashboard = async (role: string): Promise<DashboardResponse> => {
  const prefix = managesTenant(role) ? '/api/tenant/admin' : '/api/tenant/viewer'
  const { data } = await api.get<DashboardResponse>(`${prefix}/dashboard`)
  return data
}

// ── Leads ─────────────────────────────────────────────────────────────────────

export const getLeads = async (role: string): Promise<LeadResponse[]> => {
  const prefix = listPrefix(role)
  const { data } = await api.get<LeadResponse[]>(`${prefix}/leads`)
  return data
}

export const getLead = async (id: string, role: string): Promise<LeadResponse> => {
  const prefix = detailPrefix(role)
  const { data } = await api.get<LeadResponse>(`${prefix}/leads/${id}`)
  return data
}

export const createLead = async (request: {
  firstName: string; lastName?: string; email?: string; phone?: string; source?: string; status?: LeadStatus; notes?: string
}): Promise<LeadResponse> => {
  const { data } = await api.post<LeadResponse>('/api/tenant/agent/leads', request)
  return data
}

export const updateLead = async (id: string, request: Partial<{
  firstName: string; lastName: string; email: string; phone: string; source: string; status: LeadStatus; notes: string
  doNotCall: boolean
}>): Promise<LeadResponse> => {
  const { data } = await api.put<LeadResponse>(`/api/tenant/agent/leads/${id}`, request)
  return data
}

export const assignLead = async (leadId: string, agentId: string): Promise<LeadResponse> => {
  const { data } = await api.patch<LeadResponse>(`/api/tenant/admin/leads/${leadId}/assign`, { agentId })
  return data
}

// ── Clients ───────────────────────────────────────────────────────────────────

export const getClients = async (role: string): Promise<ClientResponse[]> => {
  const prefix = listPrefix(role)
  const { data } = await api.get<ClientResponse[]>(`${prefix}/clients`)
  return data
}

export const getClient = async (id: string, role: string): Promise<ClientResponse> => {
  const prefix = detailPrefix(role)
  const { data } = await api.get<ClientResponse>(`${prefix}/clients/${id}`)
  return data
}

export const createClient = async (request: {
  firstName: string; lastName?: string; email?: string; phone?: string; leadId?: string
}): Promise<ClientResponse> => {
  const { data } = await api.post<ClientResponse>('/api/tenant/agent/clients', request)
  return data
}

// ── Properties ────────────────────────────────────────────────────────────────

export const getProperties = async (role: string): Promise<PropertyResponse[]> => {
  const prefix = listPrefix(role)
  const { data } = await api.get<PropertyResponse[]>(`${prefix}/properties`)
  return data
}

export const getProperty = async (id: string, role: string): Promise<PropertyResponse> => {
  const prefix = detailPrefix(role)
  const { data } = await api.get<PropertyResponse>(`${prefix}/properties/${id}`)
  return data
}

export const createProperty = async (request: {
  title: string; description?: string; category: PropertyCategory; price?: number;
  address?: string; city?: string; bedrooms?: number; bathrooms?: number; areaSqFt?: number; ownerId?: string
}): Promise<PropertyResponse> => {
  const { data } = await api.post<PropertyResponse>('/api/tenant/agent/properties', request)
  return data
}

export const updateProperty = async (id: string, request: Partial<{
  title: string; description: string; category: PropertyCategory; status: PropertyStatus;
  price: number; address: string; city: string; bedrooms: number; bathrooms: number;
  areaSqFt: number; ownerId: string; assignedAgentId: string
}>): Promise<PropertyResponse> => {
  const { data } = await api.put<PropertyResponse>(`/api/tenant/agent/properties/${id}`, request)
  return data
}

// ── Appointments ──────────────────────────────────────────────────────────────

export const getAppointments = async (role: string): Promise<AppointmentResponse[]> => {
  const prefix = listPrefix(role)
  const { data } = await api.get<AppointmentResponse[]>(`${prefix}/appointments`)
  return data
}

export const createAppointment = async (request: {
  clientId: string; propertyId?: string; scheduledAt: string; notes?: string
}): Promise<AppointmentResponse> => {
  const { data } = await api.post<AppointmentResponse>('/api/tenant/agent/appointments', request)
  return data
}

export const updateAppointmentStatus = async (id: string, status: AppointmentStatus): Promise<AppointmentResponse> => {
  const { data } = await api.patch<AppointmentResponse>(`/api/tenant/agent/appointments/${id}/status?status=${status}`)
  return data
}

// ── Notes ─────────────────────────────────────────────────────────────────────

export type RecordType = 'LEAD' | 'CLIENT' | 'PROPERTY'

export const getNotes = async (entityType: string, entityId: string, role = ''): Promise<NoteResponse[]> => {
  const { data } = await api.get<NoteResponse[]>(`${detailPrefix(role)}/notes`, { params: { entityType, entityId } })
  return data
}

export interface TimelineEntry {
  kind: 'CREATED' | 'NOTE' | 'TASK' | 'APPOINTMENT' | 'DEAL' | 'CALL' | 'CLIENT'
  at: string | null
  title: string
  detail: string | null
  refId: string
}

/** Everything that happened to a lead, client or property, newest first. */
export const getTimeline = async (entityType: RecordType, entityId: string, role: string): Promise<TimelineEntry[]> => {
  const { data } = await api.get<TimelineEntry[]>(`${detailPrefix(role)}/timeline`, { params: { entityType, entityId } })
  return data
}

export const createNote = async (request: { entityType: string; entityId: string; content: string }): Promise<NoteResponse> => {
  const { data } = await api.post<NoteResponse>('/api/tenant/agent/notes', request)
  return data
}

export const deleteNote = async (id: string): Promise<void> => {
  await api.delete(`/api/tenant/agent/notes/${id}`)
}

// ── Tasks ─────────────────────────────────────────────────────────────────────

export const getTasks = async (role = ''): Promise<TaskResponse[]> => {
  const prefix = managesTenant(role) ? '/api/tenant/admin' : '/api/tenant/agent'
  const { data } = await api.get<TaskResponse[]>(`${prefix}/tasks`)
  return data
}

export const createTask = async (request: {
  title: string; description?: string; assignedToId?: string; dueDate?: string; entityType?: string; entityId?: string
}): Promise<TaskResponse> => {
  const { data } = await api.post<TaskResponse>('/api/tenant/agent/tasks', request)
  return data
}

export const updateTask = async (id: string, request: Partial<{
  title: string; description: string; status: TaskStatus; assignedToId: string; dueDate: string
}>): Promise<TaskResponse> => {
  const { data } = await api.put<TaskResponse>(`/api/tenant/agent/tasks/${id}`, request)
  return data
}

// ── Deals ─────────────────────────────────────────────────────────────────────

export const getDeals = async (role: string): Promise<DealResponse[]> => {
  const prefix = listPrefix(role)
  const { data } = await api.get<DealResponse[]>(`${prefix}/deals`)
  return data
}

export const createDeal = async (request: {
  propertyId: string; clientId: string; salePrice?: number; commission?: number
}): Promise<DealResponse> => {
  const { data } = await api.post<DealResponse>('/api/tenant/agent/deals', request)
  return data
}

export const updateDeal = async (id: string, request: Partial<{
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
  firstName: string; lastName: string; email: string; role: TenantUserRole; teamId?: string
}): Promise<UserResponse> => {
  const { data } = await api.post<UserResponse>('/api/tenant/admin/users', request)
  return data
}

export const updateUser = async (id: string, request: Partial<{
  firstName: string; lastName: string; role: TenantUserRole; status: UserStatus; teamId: string
}>): Promise<UserResponse> => {
  const { data } = await api.put<UserResponse>(`/api/tenant/admin/users/${id}`, request)
  return data
}

export const deleteUser = async (id: string): Promise<void> => {
  await api.delete(`/api/tenant/admin/users/${id}`)
}

/** Emails a new invitation link to a user who has not accepted yet; the old link stops working. */
export const resendInvitation = async (id: string): Promise<void> => {
  await api.post(`/api/tenant/admin/users/${id}/invitation/resend`)
}

/** Withdraws the invitation of a user who has not accepted yet, and removes them. */
export const revokeInvitation = async (id: string): Promise<void> => {
  await api.delete(`/api/tenant/admin/users/${id}/invitation`)
}

// ── Admin: Teams ──────────────────────────────────────────────────────────────

export const getTeams = async (): Promise<TeamResponse[]> => {
  const { data } = await api.get<TeamResponse[]>('/api/tenant/admin/teams')
  return data
}

export const createTeam = async (request: { name: string; description?: string; leadAgentId?: string }): Promise<TeamResponse> => {
  const { data } = await api.post<TeamResponse>('/api/tenant/admin/teams', request)
  return data
}

export const deleteTeam = async (id: string): Promise<void> => {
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

export const deleteOffice = async (id: string): Promise<void> => {
  await api.delete(`/api/tenant/admin/settings/offices/${id}`)
}

// ── Roles and permissions ─────────────────────────────────────────────────────

export type DataScope = 'ALL' | 'TEAM' | 'OWN'

/** What the signed-in user may do; drives which menus and buttons show. The server checks again on every call. */
export interface MyAccess {
  role: string
  permissions: string[]
  dataScope: DataScope
  customRoleId: string | null
}

export const getMyAccess = async (): Promise<MyAccess> => {
  const { data } = await api.get<MyAccess>('/api/tenant/me/access')
  return data
}

export interface BuiltInRole { role: TenantUserRole; loginRole: string; permissions: string[]; dataScope: DataScope }
export interface RoleCatalogue { permissions: string[]; roles: BuiltInRole[] }

export interface CustomRole {
  id: string
  name: string
  description: string | null
  baseRole: TenantUserRole
  permissions: string[]
  dataScope: DataScope
}

export interface CustomRoleRequest {
  name: string
  description?: string
  baseRole: TenantUserRole
  permissions: string[]
  dataScope?: DataScope
}

export const getRoleCatalogue = async (): Promise<RoleCatalogue> => {
  const { data } = await api.get<RoleCatalogue>('/api/tenant/admin/permissions')
  return data
}

export const getCustomRoles = async (): Promise<CustomRole[]> => {
  const { data } = await api.get<CustomRole[]>('/api/tenant/admin/roles')
  return data
}

export const createCustomRole = async (request: CustomRoleRequest): Promise<CustomRole> => {
  const { data } = await api.post<CustomRole>('/api/tenant/admin/roles', request)
  return data
}

export const updateCustomRole = async (id: string, request: CustomRoleRequest): Promise<CustomRole> => {
  const { data } = await api.put<CustomRole>(`/api/tenant/admin/roles/${id}`, request)
  return data
}

export const deleteCustomRole = async (id: string): Promise<void> => {
  await api.delete(`/api/tenant/admin/roles/${id}`)
}

export const assignCustomRole = async (userId: string, customRoleId: string | null): Promise<UserResponse> => {
  const { data } = await api.put<UserResponse>(`/api/tenant/admin/users/${userId}/custom-role`, { customRoleId })
  return data
}
