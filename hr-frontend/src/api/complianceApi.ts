import api from './axios'

const B = '/api/tenant/voice/compliance'

export type SuppressionReason = 'OPT_OUT' | 'DND' | 'INVALID_NUMBER' | 'MANUAL'

export interface CallingRules {
  windowStart: string; windowEnd: string; callingDays: string[]
  recordingRetentionDays: number | null; transcriptRetentionDays: number | null
  timeZone?: string; saved?: boolean; summary?: string
}
export interface SuppressedNumber {
  id: string; phone: string; reason: SuppressionReason; note: string | null; sourceCallId: string | null; createdAt: string
}

export const getCallingRules = () => api.get<CallingRules>(`${B}/rules`).then(r => r.data)
export const saveCallingRules = (rules: CallingRules) => api.put<CallingRules>(`${B}/rules`, rules).then(r => r.data)
export const getDoNotCall = () => api.get<SuppressedNumber[]>(`${B}/do-not-call`).then(r => r.data)
export const addDoNotCall = (phone: string, reason: SuppressionReason, note: string) =>
  api.post<SuppressedNumber>(`${B}/do-not-call`, { phone, reason, note }).then(r => r.data)
export const removeDoNotCall = (id: string) => api.delete(`${B}/do-not-call/${id}`)
