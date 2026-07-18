import api from './axios'
import type { PageResponse } from './leadsApi'

export interface RecruiterResponse {
  id: string
  name: string
  email?: string
  phone?: string
  active: boolean
  tenantId: string
  createdAt: string
}

export interface RecruiterRequest {
  name: string
  email?: string
  phone?: string
  loginPassword: string
}

export const getRecruiters = async (page = 0): Promise<PageResponse<RecruiterResponse>> => {
  const { data } = await api.get<PageResponse<RecruiterResponse>>('/api/recruiters', {
    params: { page },
  })
  return data
}

export const createRecruiter = async (request: RecruiterRequest): Promise<RecruiterResponse> => {
  const { data } = await api.post<RecruiterResponse>('/api/recruiters', request)
  return data
}

export const deactivateRecruiter = async (id: string): Promise<void> => {
  await api.post(`/api/recruiters/${id}/deactivate`)
}

export const searchRecruiters = async (name: string): Promise<RecruiterResponse[]> => {
  const { data } = await api.get<RecruiterResponse[]>('/api/recruiters/search', {
    params: { name },
  })
  return data
}
