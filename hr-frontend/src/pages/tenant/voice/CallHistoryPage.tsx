import { useCallback, useEffect, useState } from 'react'
import { useNavigate, useSearchParams } from 'react-router-dom'
import {
  apiErrorMessage, listVoiceCalls, VOICE_CALL_STATUSES,
  type Page, type ProviderType, type VoiceCall, type VoiceCallFilters, type VoiceCallStatus,
} from '../../../api/voiceApi'
import { CallStatusBadge } from '../../../components/voice/callStatus'
import { formatDateTime, formatDuration, formatMoney } from '../../../components/voice/callFormat'

const PROVIDERS: ProviderType[] = ['MOCK', 'BOLNA', 'SARVAM', 'VAPI', 'RETELL', 'GNANI']
const PAGE_SIZE = 20

/** AI Calling Centre → Call History. Admins see every call; agents see calls to their own leads. */
export default function CallHistoryPage() {
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const [filters, setFilters] = useState<VoiceCallFilters>({ status: (params.get('status') ?? '') as VoiceCallStatus | '', providerType: '', from: '', to: '', page: 0, size: PAGE_SIZE, leadId: params.get('leadId') ?? undefined })
  const [data, setData] = useState<Page<VoiceCall> | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  const load = useCallback(() => {
    setLoading(true)
    listVoiceCalls(filters)
      .then((page) => { setData(page); setError('') })
      .catch((e) => setError(apiErrorMessage(e, 'Could not load call history.')))
      .finally(() => setLoading(false))
  }, [filters])

  useEffect(load, [load])

  // Refresh while any call on screen is still running.
  const hasActive = !!data?.content.some((c) => c.active)
  useEffect(() => {
    if (!hasActive) return
    const timer = setInterval(load, 5000)
    return () => clearInterval(timer)
  }, [hasActive, load])

  const set = (patch: Partial<VoiceCallFilters>) => setFilters((f) => ({ ...f, ...patch, page: patch.page ?? 0 }))

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Call History</h2>
        <button style={s.secondaryBtn} onClick={load}>Refresh</button>
      </div>

      <div style={s.toolbar}>
        <select style={s.input} value={filters.status} onChange={(e) => set({ status: e.target.value as VoiceCallStatus | '' })} aria-label="Status">
          <option value="">All statuses</option>
          {VOICE_CALL_STATUSES.map((st) => <option key={st} value={st}>{st.replace('_', ' ')}</option>)}
        </select>
        <select style={s.input} value={filters.providerType} onChange={(e) => set({ providerType: e.target.value as ProviderType | '' })} aria-label="Provider">
          <option value="">All providers</option>
          {PROVIDERS.map((p) => <option key={p} value={p}>{p === 'MOCK' ? 'Sandbox' : p}</option>)}
        </select>
        <label style={s.dateLabel}>From <input type="date" style={s.input} value={filters.from} onChange={(e) => set({ from: e.target.value })} /></label>
        <label style={s.dateLabel}>To <input type="date" style={s.input} value={filters.to} onChange={(e) => set({ to: e.target.value })} /></label>
      </div>

      {error && <div style={s.errorBanner}>{error}</div>}

      {loading && !data ? <p style={s.msg}>Loading…</p> : !data || data.content.length === 0 ? (
        <div style={s.empty}>No AI calls yet. Start one from a lead with the “AI Call” button.</div>
      ) : (
        <>
          <table style={s.table}>
            <thead>
              <tr>{['Lead', 'Number', 'Status', 'AI rating', 'Duration', 'Est. cost', 'Provider', 'Started'].map((h) => <th key={h} style={s.th}>{h}</th>)}</tr>
            </thead>
            <tbody>
              {data.content.map((c) => (
                <tr key={c.id} style={{ cursor: 'pointer' }} onClick={() => navigate(`/tenant/voice/calls/${c.id}`)}>
                  <td style={{ ...s.td, fontWeight: 600 }}>{c.leadName ?? '—'}</td>
                  <td style={s.td}>{c.phoneMasked}</td>
                  <td style={s.td}><CallStatusBadge status={c.status} /></td>
                  <td style={s.td}>{c.outcome ?? '—'}</td>
                  <td style={s.td}>{formatDuration(c.durationSec)}</td>
                  <td style={s.td}>{formatMoney(c.estimatedCost, c.costCurrency)}</td>
                  <td style={s.td}>{c.providerName ?? c.providerType}</td>
                  <td style={s.td}>{formatDateTime(c.createdAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div style={s.pager}>
            <span>{data.totalElements} call{data.totalElements === 1 ? '' : 's'}</span>
            <button style={s.secondaryBtn} disabled={data.number === 0} onClick={() => set({ page: data.number - 1 })}>Previous</button>
            <span>Page {data.number + 1} of {Math.max(data.totalPages, 1)}</span>
            <button style={s.secondaryBtn} disabled={data.number + 1 >= data.totalPages} onClick={() => set({ page: data.number + 1 })}>Next</button>
          </div>
        </>
      )}
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  toolbar:      { display: 'flex', gap: 10, marginBottom: 16, flexWrap: 'wrap', alignItems: 'center' },
  input:        { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, background: '#fff' },
  dateLabel:    { fontSize: 12, color: '#64748b', display: 'flex', gap: 6, alignItems: 'center' },
  secondaryBtn: { padding: '7px 14px', background: '#fff', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, cursor: 'pointer' },
  table:        { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:           { textAlign: 'left', padding: '10px 14px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:           { padding: '12px 14px', borderTop: '1px solid #f1f5f9', fontSize: 13, color: '#374151' },
  pager:        { display: 'flex', gap: 12, alignItems: 'center', justifyContent: 'flex-end', marginTop: 14, fontSize: 13, color: '#64748b' },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
