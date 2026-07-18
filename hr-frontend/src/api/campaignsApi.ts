import api from './axios'
import type { PageResponse } from './leadsApi'

export type CampaignStatus = 'DRAFT' | 'SCHEDULED' | 'RUNNING' | 'PAUSED' | 'COMPLETED' | 'STOPPED'

export interface CampaignResponse {
  id: string
  name: string
  description?: string
  agentCount: number
  targetLeadStatus: string
  windowStart?: string
  windowEnd?: string
  scheduledDate?: string
  status: CampaignStatus
  totalLeads: number
  calledCount: number
  completedCount: number
  failedCount: number
  startedAt?: string
  stoppedAt?: string
  createdAt: string
}

export interface CampaignRequest {
  name: string
  description?: string
  agentCount: number
  targetLeadStatus?: string
  windowStart?: string
  windowEnd?: string
  scheduledDate?: string
}

export const getCampaigns = async (page = 0): Promise<PageResponse<CampaignResponse>> => {
  const { data } = await api.get<PageResponse<CampaignResponse>>('/api/campaigns', {
    params: { page },
  })
  return data
}

export const getCampaignStatus = async (id: string): Promise<CampaignResponse> => {
  const { data } = await api.get<CampaignResponse>(`/api/campaigns/${id}/status`)
  return data
}

export const createCampaign = async (request: CampaignRequest): Promise<CampaignResponse> => {
  const { data } = await api.post<CampaignResponse>('/api/campaigns', request)
  return data
}

export const startCampaign = async (id: string): Promise<CampaignResponse> => {
  const { data } = await api.post<CampaignResponse>(`/api/campaigns/${id}/start`)
  return data
}

export const stopCampaign = async (id: string): Promise<CampaignResponse> => {
  const { data } = await api.post<CampaignResponse>(`/api/campaigns/${id}/stop`)
  return data
}
