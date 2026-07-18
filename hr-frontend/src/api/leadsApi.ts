import api from './axios'

export type LeadStatus = 'NEW' | 'CONTACTED' | 'INTERESTED' | 'CONVERTED' | 'NOT_INTERESTED' | 'CLOSED'
export type LeadSource = 'WEBSITE' | 'REFERRAL' | 'COLD_CALL' | 'LINKEDIN' | 'JOB_PORTAL' | 'OTHER'

export interface LeadResponse {
  id: string
  name: string
  phone: string
  email?: string
  company?: string
  positionRequired?: string
  status: LeadStatus
  source?: LeadSource
  recruiterId?: string
  tenantId: string
  createdAt: string
  updatedAt: string
}

export interface LeadRequest {
  name: string
  phone: string
  email?: string
  company?: string
  positionRequired?: string
  source?: LeadSource
  recruiterId?: string
}

export interface PageResponse<T> {
  content: T[]
  totalElements: number
  totalPages: number
  number: number
  size: number
}

export interface PipelineStats {
  countByStatus: Record<LeadStatus, number>
}

export const getLeads = async (params?: {
  status?: LeadStatus
  page?: number
  size?: number
}): Promise<PageResponse<LeadResponse>> => {
  const { data } = await api.get<PageResponse<LeadResponse>>('/api/leads', { params })
  return data
}

export const getLead = async (id: string): Promise<LeadResponse> => {
  const { data } = await api.get<LeadResponse>(`/api/leads/${id}`)
  return data
}

export const createLead = async (request: LeadRequest): Promise<LeadResponse> => {
  const { data } = await api.post<LeadResponse>('/api/leads', request)
  return data
}

export const transitionLead = async (
  id: string,
  newStatus: LeadStatus,
  note?: string
): Promise<LeadResponse> => {
  const { data } = await api.post<LeadResponse>(`/api/leads/${id}/transition`, { newStatus, note })
  return data
}

export const assignLead = async (id: string, recruiterId: string): Promise<LeadResponse> => {
  const { data } = await api.post<LeadResponse>(`/api/leads/${id}/assign`, null, {
    params: { recruiterId },
  })
  return data
}

export const deleteLead = async (id: string): Promise<void> => {
  await api.delete(`/api/leads/${id}`)
}

export const getPipelineStats = async (): Promise<PipelineStats> => {
  const { data } = await api.get<PipelineStats>('/api/leads/pipeline/stats')
  return data
}
