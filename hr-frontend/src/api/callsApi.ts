import api from './axios'
import type { PageResponse } from './leadsApi'

export type CallStatus = 'INITIATED' | 'IN_PROGRESS' | 'COMPLETED' | 'FAILED' | 'CANCELLED'

export interface CallSessionResponse {
  id: string
  recruiterId: string
  leadId: string
  tenantId: string
  status: CallStatus
  durationSeconds?: number
  startedAt?: string
  endedAt?: string
  createdAt: string
}

export interface InitiateCallRequest {
  recruiterId: string
  leadId: string
  tenantId: string
  recruiterPhone?: string
}

export const getCalls = async (params: {
  tenantId: string
  recruiterId?: string
  leadId?: string
  page?: number
}): Promise<PageResponse<CallSessionResponse>> => {
  const { data } = await api.get<PageResponse<CallSessionResponse>>('/api/calls', { params })
  return data
}

export const getCall = async (id: string): Promise<CallSessionResponse> => {
  const { data } = await api.get<CallSessionResponse>(`/api/calls/${id}`)
  return data
}

export const initiateCall = async (request: InitiateCallRequest): Promise<CallSessionResponse> => {
  const { data } = await api.post<CallSessionResponse>('/api/calls', request)
  return data
}

export const cancelCall = async (id: string): Promise<void> => {
  await api.post(`/api/calls/${id}/cancel`)
}

export const getBrowserToken = async (
  recruiterId: string,
  tenantId: string
): Promise<{ token: string }> => {
  const { data } = await api.get('/api/calls/token', { params: { recruiterId, tenantId } })
  return data
}
