import api from './axios'
import type { LeadResponse } from './tenantApi'

const B = '/api/tenant/agent/leads'

export const aiInsightAvailable = () => api.get<{ available: boolean }>(`${B}/ai-insight/available`).then(r => r.data.available)
export const requestAiInsight = (leadId: string) => api.post<LeadResponse>(`${B}/${leadId}/ai-insight`).then(r => r.data)
