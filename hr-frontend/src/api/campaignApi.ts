import api from './axios'
import type { LeadStatus } from './tenantApi'

const B = '/api/tenant/voice/campaigns'

export type CampaignStatus = 'DRAFT' | 'RUNNING' | 'PAUSED' | 'STOPPED' | 'COMPLETED'
export const CAMPAIGN_COLOR: Record<CampaignStatus, string> = {
  DRAFT: '#64748b', RUNNING: '#16a34a', PAUSED: '#d97706', STOPPED: '#b91c1c', COMPLETED: '#3b82f6',
}
export type CampaignLeadStatus = 'PENDING' | 'CALLING' | 'DONE' | 'SKIPPED' | 'EXHAUSTED'

export interface CampaignFilter {
  leadIds?: string[]; statuses?: LeadStatus[]; source?: string; interestLevels?: string[]
  assignedAgentId?: string; neverCalled?: boolean
}
export interface CampaignCounts { total: number; pending: number; calling: number; done: number; skipped: number; exhausted: number }
export interface Campaign {
  id: string; name: string; description: string | null; providerConfigId: string | null; status: CampaignStatus
  maxConcurrentCalls: number; maxAttempts: number; retryAfterMinutes: number; scheduledStartAt: string | null
  startedAt: string | null; finishedAt: string | null; pausedReason: string | null; counts: CampaignCounts; createdAt: string
}
export interface CampaignLead {
  leadId: string; name: string; phone: string | null; status: CampaignLeadStatus; attempts: number
  nextAttemptAt: string | null; lastCallId: string | null; lastOutcome: string | null; skipReason: string | null
}
export interface CampaignPreview { matched: number; callable: number; skipped: { leadId: string; name: string; reason: string }[] }
export interface CreateCampaign {
  name: string; description?: string; providerConfigId?: string | null; maxConcurrentCalls: number; maxAttempts: number
  retryAfterMinutes: number; scheduledStartAt?: string | null; filter: CampaignFilter
}

export const listCampaigns = () => api.get<Campaign[]>(B).then(r => r.data)
export const getCampaign = (id: string) => api.get<Campaign>(`${B}/${id}`).then(r => r.data)
export const getCampaignLeads = (id: string) => api.get<CampaignLead[]>(`${B}/${id}/leads`).then(r => r.data)
export const previewCampaign = (filter: CampaignFilter) => api.post<CampaignPreview>(`${B}/preview`, filter).then(r => r.data)
export const createCampaign = (req: CreateCampaign) => api.post<Campaign>(B, req).then(r => r.data)
export const controlCampaign = (id: string, action: 'start' | 'pause' | 'resume' | 'stop') =>
  api.post<Campaign>(`${B}/${id}/${action}`).then(r => r.data)
