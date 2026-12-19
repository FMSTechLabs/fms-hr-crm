import api from './axios'

export interface VoiceAnalytics {
  from: string; to: string; timezone: string
  totals: {
    calls: number; finished: number; connected: number; connectRate: number; avgTalkSeconds: number
    talkMinutes: number; hotOrAppointment: number; estimatedCost: number; currency: string | null
  }
  byStatus: { key: string; count: number }[]
  byOutcome: { key: string; count: number }[]
  daily: { date: string; calls: number; connected: number }[]
  campaigns: { id: string; name: string; calls: number; connected: number }[]
}

export const getVoiceAnalytics = (from?: string, to?: string) =>
  api.get<VoiceAnalytics>('/api/tenant/voice/calls/analytics', { params: { from: from || undefined, to: to || undefined } }).then(r => r.data)
