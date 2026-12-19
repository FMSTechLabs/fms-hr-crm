import api from './axios'

/** A plan on the pricing page. A null price means "contact us"; a null limit means unlimited. */
export interface Plan {
  code: string
  name: string
  description: string
  monthlyPrice: number | null
  annualPrice: number | null
  trialDays: number
  currency: string
  maxRecruiters: number | null
  maxViewers: number | null
  storageLimitMb: number | null
  selfService: boolean
  highlighted: boolean
  features: string[]
}

export interface RegistrationRequest {
  registrationKey: string
  companyName: string
  firstName: string
  lastName: string
  email: string
  phone: string
  country: string
  timezone: string
  currency: string
  plan: Plan['code']
  acceptTerms: boolean
  website: string        // honeypot: always empty for people
}

/** SETTING_UP, READY (activation email sent) or DELAYED (our team finishes it and emails the customer). */
export interface RegistrationResponse {
  status: 'SETTING_UP' | 'READY' | 'DELAYED'
  companyName: string
  email: string
  trialDays: number
}

export const getPlans = () => api.get<Plan[]>('/api/public/plans').then(r => r.data)

export const register = (request: RegistrationRequest) =>
  api.post<RegistrationResponse>('/api/public/register', request, { timeout: 60000 }).then(r => r.data)

export const getRegistration = (key: string) =>
  api.get<RegistrationResponse>(`/api/public/registrations/${encodeURIComponent(key)}`).then(r => r.data)

/** The server's message from a failed call, whichever module answered. */
export function apiMessage(err: unknown, fallback: string) {
  const data = (err as { response?: { status?: number; data?: { message?: string; error?: string } } })?.response
  if (data?.status === 429) return 'Too many attempts from this network. Please wait a while and try again.'
  return data?.data?.message ?? data?.data?.error ?? fallback
}

export function formatPrice(plan: Plan) {
  if (plan.monthlyPrice == null) return 'Contact us'
  return new Intl.NumberFormat(undefined, { style: 'currency', currency: plan.currency, maximumFractionDigits: 0 })
    .format(plan.monthlyPrice)
}

export function formatLimit(value: number | null, unit = '') {
  return value == null ? 'Unlimited' : `${value.toLocaleString()}${unit}`
}
