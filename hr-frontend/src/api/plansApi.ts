import { useEffect, useState } from 'react'
import api from './axios'

/** A plan as platform staff see it. Null prices mean "contact us"; null limits mean unlimited. */
export interface PlanDetails {
  id: string
  code: string
  name: string
  description: string | null
  monthlyPrice: number | null
  annualPrice: number | null
  currency: string
  trialDays: number
  maxUsers: number | null
  maxRecruiters: number | null
  maxViewers: number | null
  maxTeams: number | null
  storageLimitMb: number | null
  aiMinutesPerMonth: number | null
  aiCallsPerMonth: number | null
  supportLevel: 'STANDARD' | 'PRIORITY' | 'DEDICATED'
  selfService: boolean
  highlighted: boolean
  active: boolean
  sortOrder: number
  featureFlags: PlanFeature[]
  features: string[]
}

export type PlanFeature = 'CRM' | 'REPORTS' | 'CUSTOM_ROLES' | 'AI_CALLING' | 'AUDIT_HISTORY' | 'API_ACCESS'
export const PLAN_FEATURES: { id: PlanFeature; label: string }[] = [
  { id: 'CRM', label: 'CRM (leads, clients, properties, deals)' },
  { id: 'REPORTS', label: 'Reports' },
  { id: 'CUSTOM_ROLES', label: 'Custom roles' },
  { id: 'AI_CALLING', label: 'AI calling centre' },
  { id: 'AUDIT_HISTORY', label: 'Audit history' },
  { id: 'API_ACCESS', label: 'API access' },
]

export type PlanRequest = Omit<PlanDetails, 'id'>

export const listPlans = () => api.get<PlanDetails[]>('/api/platform/plans').then(r => r.data)
export const createPlan = (p: PlanRequest) => api.post<PlanDetails>('/api/platform/plans', p).then(r => r.data)
export const updatePlan = (id: string, p: PlanRequest) =>
  api.put<PlanDetails>(`/api/platform/plans/${id}`, p).then(r => r.data)

/** Every plan, for pickers and badges on platform screens. */
export function usePlans() {
  const [plans, setPlans] = useState<PlanDetails[]>([])
  useEffect(() => { listPlans().then(setPlans).catch(() => setPlans([])) }, [])
  return plans
}

const PALETTE = ['#64748b', '#3b82f6', '#7c3aed', '#0d9488', '#d97706', '#db2777']

/** A steady colour for a plan's badge, from its code. */
export function planColor(code: string) {
  let h = 0
  for (const c of code) h = (h * 31 + c.charCodeAt(0)) >>> 0
  return PALETTE[h % PALETTE.length]
}
