import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { apiError } from '../../../api/accountApi'
import { getVoiceAnalytics, type VoiceAnalytics } from '../../../api/voiceAnalyticsApi'

const words = (k: string) => k.replace(/_/g, ' ').toLowerCase()
const OUTCOME_COLOR: Record<string, string> = {
  HOT: '#dc2626', WARM: '#f59e0b', COLD: '#3b82f6', CALLBACK_REQUESTED: '#8b5cf6',
  APPOINTMENT_REQUESTED: '#16a34a', NOT_INTERESTED: '#64748b',
}

/** AI calling at a glance for a period: connections, what calls found out, calls per day and per campaign. */
export default function VoiceDashboardPage() {
  const [from, setFrom] = useState('')
  const [to, setTo] = useState('')
  const [data, setData] = useState<VoiceAnalytics | null>(null)
  const [error, setError] = useState('')

  useEffect(() => {
    getVoiceAnalytics(from, to).then(d => { setData(d); setError('') }).catch(e => setError(apiError(e, 'Could not load the figures.')))
  }, [from, to])

  const t = data?.totals
  const maxDay = Math.max(1, ...(data?.daily.map(d => d.calls) ?? [1]))
  const maxOutcome = Math.max(1, ...(data?.byOutcome.map(o => o.count) ?? [1]))
  const minutes = (s: number) => `${Math.floor(s / 60)}:${String(s % 60).padStart(2, '0')}`

  return (
    <div style={{ padding: '32px 40px', display: 'grid', gap: 18 }}>
      <div style={{ display: 'flex', gap: 12, alignItems: 'end', flexWrap: 'wrap' }}>
        <h2 style={{ margin: 0, fontSize: 24, color: '#1e293b', flex: 1 }}>AI calling dashboard</h2>
        <label style={label}>From<input type="date" style={input} value={from || data?.from || ''} onChange={e => setFrom(e.target.value)} /></label>
        <label style={label}>To<input type="date" style={input} value={to || data?.to || ''} onChange={e => setTo(e.target.value)} /></label>
      </div>
      {error && <div style={{ color: '#b91c1c', fontSize: 13 }}>{error}</div>}
      {t && data && (
        <>
          <div style={{ display: 'flex', gap: 10, flexWrap: 'wrap' }}>
            <Tile label="Calls" value={t.calls} />
            <Tile label="Answered" value={t.connected} />
            <Tile label="Answer rate" value={`${t.connectRate}%`} />
            <Tile label="Avg talk time" value={minutes(t.avgTalkSeconds)} />
            <Tile label="Talk minutes" value={t.talkMinutes} />
            <Tile label="Hot, callback or visit" value={t.hotOrAppointment} />
            <Tile label="Cost (est.)" value={t.currency ? `${t.currency} ${Number(t.estimatedCost).toFixed(2)}` : '—'} />
          </div>

          <section style={card}>
            <strong style={h}>Calls per day</strong>
            <div style={{ display: 'flex', alignItems: 'end', gap: 2, height: 140 }}>
              {data.daily.map(d => (
                <div key={d.date} title={`${d.date}: ${d.calls} calls, ${d.connected} answered`}
                     style={{ flex: 1, display: 'flex', flexDirection: 'column', justifyContent: 'end', height: '100%' }}>
                  <div style={{ height: `${((d.calls - d.connected) / maxDay) * 100}%`, background: '#c7d2fe' }} />
                  <div style={{ height: `${(d.connected / maxDay) * 100}%`, background: '#4f46e5' }} />
                </div>
              ))}
            </div>
            <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 11, color: '#94a3b8' }}>
              <span>{data.from}</span><span><span style={{ color: '#4f46e5' }}>■</span> answered <span style={{ color: '#c7d2fe' }}>■</span> not answered</span><span>{data.to}</span>
            </div>
          </section>

          <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(320px, 1fr))', gap: 16 }}>
            <section style={card}>
              <strong style={h}>What answered calls found out</strong>
              {data.byOutcome.length === 0 && <span style={muted}>No answered calls in this period.</span>}
              {data.byOutcome.map(o => (
                <div key={o.key} style={{ display: 'grid', gridTemplateColumns: '150px 1fr 40px', gap: 8, alignItems: 'center', fontSize: 13 }}>
                  <span>{words(o.key)}</span>
                  <div style={{ background: '#f1f5f9', borderRadius: 4 }}>
                    <div style={{ width: `${(o.count / maxOutcome) * 100}%`, height: 12, borderRadius: 4, background: OUTCOME_COLOR[o.key] ?? '#94a3b8' }} />
                  </div>
                  <span style={{ textAlign: 'right' }}>{o.count}</span>
                </div>
              ))}
            </section>
            <section style={card}>
              <strong style={h}>How calls ended</strong>
              {data.byStatus.length === 0 && <span style={muted}>No calls in this period.</span>}
              {data.byStatus.map(st => (
                <div key={st.key} style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
                  <Link to={`/tenant/voice/calls?status=${st.key}`} style={{ color: '#3b82f6' }}>{words(st.key)}</Link><span>{st.count}</span>
                </div>
              ))}
            </section>
          </div>

          {data.campaigns.length > 0 && (
            <section style={card}>
              <strong style={h}>Campaigns</strong>
              {data.campaigns.map(c => (
                <div key={c.id} style={{ display: 'flex', justifyContent: 'space-between', fontSize: 13 }}>
                  <Link to={`/tenant/voice/campaigns/${c.id}`} style={{ color: '#3b82f6' }}>{c.name}</Link>
                  <span>{c.connected} answered of {c.calls}</span>
                </div>
              ))}
            </section>
          )}
          <p style={muted}>Days follow your agency's time zone ({data.timezone}). The "AI call results" report under Reports downloads these figures.</p>
        </>
      )}
    </div>
  )
}

function Tile({ label: l, value }: { label: string; value: string | number }) {
  return (
    <div style={{ background: '#fff', borderRadius: 10, padding: '12px 18px', minWidth: 120, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' }}>
      <div style={{ fontSize: 22, fontWeight: 700, color: '#1e293b' }}>{value}</div>
      <div style={{ fontSize: 12, color: '#64748b' }}>{l}</div>
    </div>
  )
}

const card: React.CSSProperties = { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', display: 'grid', gap: 10 }
const h: React.CSSProperties = { fontSize: 14, color: '#1e293b' }
const muted: React.CSSProperties = { margin: 0, fontSize: 13, color: '#64748b' }
const label: React.CSSProperties = { display: 'grid', gap: 4, fontSize: 12, fontWeight: 600, color: '#64748b' }
const input: React.CSSProperties = { padding: '6px 8px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13 }
