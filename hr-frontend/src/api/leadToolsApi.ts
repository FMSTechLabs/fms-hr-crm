import api from './axios'
import { downloadPdf } from './billingApi'
import type { LeadResponse } from './tenantApi'

const B = '/api/tenant/admin/leads'

export type DuplicateRule = 'SKIP' | 'CREATE'
export interface RowProblem { line: number; message: string }
export interface ImportReport { preview: boolean; rows: number; created: number; duplicates: number; failed: number; problems: RowProblem[] }
export interface DuplicateGroup { reason: string; leads: LeadResponse[] }

export const importLeads = (file: File, preview: boolean, duplicates: DuplicateRule, agentId?: string) => {
  const form = new FormData()
  form.append('file', file)
  return api.post<ImportReport>(`${B}/import`, form, {
    params: { preview, duplicates, ...(agentId ? { agentId } : {}) },
  }).then(r => r.data)
}

/** Saves the leads the person may see as a CSV file. */
export const exportLeads = () => downloadPdf(`${B}/export`, `leads-${new Date().toISOString().slice(0, 10)}.csv`)

export const bulkAssignLeads = (leadIds: string[], agentId: string) =>
  api.post<{ assigned: number }>(`${B}/bulk-assign`, { leadIds, agentId }).then(r => r.data.assigned)

export const getDuplicateLeads = () => api.get<DuplicateGroup[]>(`${B}/duplicates`).then(r => r.data)

export const mergeLeads = (keepId: string, otherId: string) =>
  api.post<LeadResponse>(`${B}/${keepId}/merge`, { otherId }).then(r => r.data)
