import api from './axios'

// AI Calling Centre API. Secrets never reach the browser: only environment-variable
// names and whether they are set on the server.

export type ProviderType        = 'MOCK' | 'BOLNA' | 'SARVAM' | 'VAPI' | 'RETELL' | 'GNANI'
export type IntegrationStatus   = 'AVAILABLE' | 'PENDING'
export type TelephonyProvider   = 'PROVIDER_NATIVE' | 'EXOTEL' | 'VOBIZ' | 'KNOWLARITY' | 'PLIVO' | 'TWILIO' | 'OTHER'
export type CallerNumberPurpose = 'PROMOTIONAL' | 'SERVICE'
export type BillingRoundingMode = 'UP' | 'NEAREST' | 'EXACT'

export interface ProviderTypeResponse {
  type: ProviderType
  displayName: string
  status: IntegrationStatus
  statusNote: string
  languages: { code: string; name: string }[]
  telephonyModes: string[]
  recordings: boolean
  transcripts: boolean
  providerReportedCost: boolean
  signedWebhooks: boolean
  documentationUrls: string[]
}

export interface VoiceProviderConfig {
  id: string
  name: string
  providerType: ProviderType
  integrationStatus: IntegrationStatus
  telephonyProvider?: TelephonyProvider
  baseUrl?: string
  credentialRef?: string
  credentialConfigured: boolean
  webhookSecretRef?: string
  webhookSecretConfigured: boolean
  providerAgentId?: string
  fromNumber?: string
  callerNumberPurpose?: CallerNumberPurpose
  settings: Record<string, string>
  enabled: boolean
  defaultConfig: boolean
  maxConcurrentCalls: number
  requestsPerSecond: number
  connectTimeoutMs: number
  readTimeoutMs: number
  createdAt: string
  updatedAt?: string
}

export interface VoiceProviderConfigRequest {
  name?: string
  providerType?: ProviderType
  telephonyProvider?: TelephonyProvider
  credentialRef?: string
  webhookSecretRef?: string
  providerAgentId?: string
  fromNumber?: string
  callerNumberPurpose?: CallerNumberPurpose
  enabled?: boolean
  defaultConfig?: boolean
  maxConcurrentCalls?: number
}

export interface ProviderReadiness {
  providerConfigId: string
  providerType: ProviderType
  integrationStatus: IntegrationStatus
  ready: boolean
  issues: string[]
}

export interface VoiceCostConfiguration {
  id: string
  providerConfigId: string
  effectiveFrom: string
  effectiveTo?: string
  currency: string
  aiRatePerMinute: number
  aiBillingIntervalSec: number
  telephonyRatePerInterval: number
  telephonyBillingIntervalSec: number
  roundingMode: BillingRoundingMode
  minimumBillableSec: number
  numberRentalMonthly: number
  additionalChargePerCall: number
  taxPercent: number
}

export type VoiceCostConfigurationRequest = Omit<VoiceCostConfiguration, 'id'>

export interface CostBreakdown {
  durationSeconds: number
  aiBillableSeconds: number
  telephonyBillableSeconds: number
  aiCost: number
  telephonyCost: number
  additionalCharges: number
  subtotal: number
  tax: number
  total: number
  currency: string
}

const BASE = '/api/tenant/voice'

export const getProviderTypes = async () => (await api.get<ProviderTypeResponse[]>(`${BASE}/providers/types`)).data
export const getProviderConfigs = async () => (await api.get<VoiceProviderConfig[]>(`${BASE}/providers`)).data
export const createProviderConfig = async (req: VoiceProviderConfigRequest) =>
  (await api.post<VoiceProviderConfig>(`${BASE}/providers`, req)).data
export const updateProviderConfig = async (id: string, req: VoiceProviderConfigRequest) =>
  (await api.put<VoiceProviderConfig>(`${BASE}/providers/${id}`, req)).data
export const deleteProviderConfig = async (id: string) => { await api.delete(`${BASE}/providers/${id}`) }
export const testProviderConfig = async (id: string) =>
  (await api.post<ProviderReadiness>(`${BASE}/providers/${id}/test`)).data

export const getCostConfigs = async (providerConfigId: string) =>
  (await api.get<VoiceCostConfiguration[]>(`${BASE}/costs`, { params: { providerConfigId } })).data
export const createCostConfig = async (req: VoiceCostConfigurationRequest) =>
  (await api.post<VoiceCostConfiguration>(`${BASE}/costs`, req)).data
export const deleteCostConfig = async (id: string) => { await api.delete(`${BASE}/costs/${id}`) }
export const estimateCost = async (costConfigurationId: string, durationSeconds: number) =>
  (await api.post<CostBreakdown>(`${BASE}/costs/estimate`, { costConfigurationId, durationSeconds })).data

/** Pulls the backend's error message out of an axios error. */
export function apiErrorMessage(err: unknown, fallback: string): string {
  const message = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
  return message || fallback
}
