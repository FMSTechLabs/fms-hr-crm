import { useCallback, useEffect, useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { apiErrorMessage, getVoiceCall, terminateVoiceCall, type VoiceCallDetail } from '../../../api/voiceApi'
import { CallStatusBadge } from '../../../components/voice/callStatus'
import { formatDateTime, formatDuration, formatMoney } from '../../../components/voice/callFormat'

const EVENT_LABEL: Record<string, string> = {
  STATUS_CHANGED: 'Status', TRANSCRIPT_READY: 'Transcript received', RECORDING_READY: 'Recording received',
}

/** One AI call: status timeline, transcript, recording, AI summary and cost. */
export default function CallDetailsPage() {
  const { callId } = useParams<{ callId: string }>()
  const [detail, setDetail] = useState<VoiceCallDetail | null>(null)
  const [error, setError] = useState('')

  const load = useCallback(() => {
    if (!callId) return
    getVoiceCall(callId)
      .then((d) => { setDetail(d); setError('') })
      .catch((e) => setError(apiErrorMessage(e, 'Could not load this call.')))
  }, [callId])

  useEffect(load, [load])

  const active = !!detail?.call.active
  useEffect(() => {
    if (!active) return
    const timer = setInterval(load, 3000)
    return () => clearInterval(timer)
  }, [active, load])

  const handleStop = async () => {
    if (!callId) return
    try {
      await terminateVoiceCall(callId)
      load()
    } catch (e) {
      setError(apiErrorMessage(e, 'Could not stop the call.'))
    }
  }

  if (error && !detail) return <div style={s.page}><div style={s.errorBanner}>{error}</div></div>
  if (!detail) return <div style={s.page}><p style={s.msg}>Loading…</p></div>

  const c = detail.call
  const playable = detail.recordingUrl && !detail.recordingUrl.includes('sandbox.invalid')

  return (
    <div style={s.page}>
      <Link to="/tenant/voice/calls" style={s.back}>← Call History</Link>
      <div style={s.header}>
        <div>
          <h2 style={s.heading}>AI call to {c.leadName ?? 'lead'}</h2>
          <div style={s.sub}>{c.phoneMasked} · {c.providerName ?? c.providerType}{c.providerType === 'MOCK' ? ' (sandbox, no real call)' : ''}</div>
        </div>
        <div style={{ display: 'flex', gap: 10, alignItems: 'center' }}>
          <CallStatusBadge status={c.status} />
          {(c.status === 'QUEUED' || c.status === 'DIALING') && <button style={s.stopBtn} onClick={handleStop}>Stop call</button>}
        </div>
      </div>

      {error && <div style={s.errorBanner}>{error}</div>}

      <div style={s.facts}>
        <Fact label="AI rating (preliminary)" value={c.outcome ?? '—'} />
        <Fact label="Talk time" value={formatDuration(c.durationSec)} />
        <Fact label="Estimated cost" value={formatMoney(c.estimatedCost, c.costCurrency)} />
        <Fact label="Provider-reported cost" value={formatMoney(c.providerCost, c.costCurrency)} />
        <Fact label="Answered" value={formatDateTime(c.answeredAt)} />
        <Fact label="Ended" value={formatDateTime(c.endedAt)} />
      </div>

      {(c.errorCode || detail.errorDetail) && (
        <div style={s.warnBox}><strong>{c.errorCode ?? 'Problem'}:</strong> {detail.errorDetail ?? 'The call did not complete.'}</div>
      )}

      <div style={s.columns}>
        <section style={s.card}>
          <h3 style={s.cardTitle}>Summary</h3>
          <p style={s.body}>{detail.summary ?? 'No summary yet.'}</p>
          {Object.keys(detail.analysis ?? {}).length > 0 && (
            <>
              <h3 style={s.cardTitle}>What the call found out</h3>
              <dl style={{ margin: 0, display: 'grid', gridTemplateColumns: 'auto 1fr', gap: '4px 12px', fontSize: 13 }}>
                {Object.entries(detail.analysis).filter(([k]) => k !== 'reasoning').map(([k, v]) => (
                  <div key={k} style={{ display: 'contents' }}>
                    <dt style={{ color: '#64748b' }}>{k.replace(/_/g, ' ')}</dt>
                    <dd style={{ margin: 0 }}>{v.replace(/_/g, ' ')}</dd>
                  </div>
                ))}
              </dl>
            </>
          )}
          <h3 style={s.cardTitle}>Recording</h3>
          {playable ? <audio controls src={detail.recordingUrl} style={{ width: '100%' }} />
            : <p style={s.body}>{!detail.transcriptAllowed ? 'Not available for your role.' : detail.recordingUrl ? 'Sandbox calls have no real audio.' : 'No recording yet.'}</p>}
          <h3 style={s.cardTitle}>Timeline</h3>
          <ul style={s.timeline}>
            {detail.events.map((e, i) => (
              <li key={i} style={s.timelineItem}>
                <span style={s.time}>{new Date(e.occurredAt).toLocaleTimeString()}</span>
                <span>{EVENT_LABEL[e.eventType] ?? e.eventType}{e.status ? `: ${e.status.replace('_', ' ').toLowerCase()}` : ''}</span>
                <span style={s.source}>{e.source.toLowerCase()}</span>
              </li>
            ))}
          </ul>
        </section>

        <section style={s.card}>
          <h3 style={s.cardTitle}>Transcript</h3>
          {!detail.transcriptAllowed ? <p style={s.body}>Your role does not include transcripts and recordings.</p>
            : detail.transcript.length === 0 ? <p style={s.body}>{active ? 'Available after the call ends.' : 'No transcript.'}</p> : (
            <div style={{ display: 'flex', flexDirection: 'column', gap: 8 }}>
              {detail.transcript.map((t, i) => (
                <div key={i} style={t.speaker === 'AGENT' ? s.agentLine : s.customerLine}>
                  <div style={s.speaker}>{t.speaker === 'AGENT' ? 'AI agent' : 'Lead'}</div>
                  {t.text}
                </div>
              ))}
            </div>
          )}
        </section>
      </div>
    </div>
  )
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <div style={s.fact}>
      <div style={{ fontSize: 11, color: '#94a3b8', fontWeight: 600, textTransform: 'uppercase', letterSpacing: 0.4 }}>{label}</div>
      <div style={{ fontSize: 14, color: '#1e293b', marginTop: 4, fontWeight: 600 }}>{value}</div>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  back:         { color: '#2563eb', textDecoration: 'none', fontSize: 13 },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', margin: '10px 0 20px' },
  heading:      { margin: 0, fontSize: 22, fontWeight: 700, color: '#1e293b' },
  sub:          { fontSize: 13, color: '#64748b', marginTop: 4 },
  facts:        { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(160px, 1fr))', gap: 12, marginBottom: 16 },
  fact:         { background: '#fff', borderRadius: 8, padding: '12px 14px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  columns:      { display: 'grid', gridTemplateColumns: 'minmax(280px, 1fr) minmax(320px, 1.3fr)', gap: 16 },
  card:         { background: '#fff', borderRadius: 10, padding: 20, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  cardTitle:    { margin: '0 0 8px', fontSize: 14, fontWeight: 700, color: '#334155' },
  body:         { fontSize: 13, color: '#475569', margin: '0 0 16px' },
  timeline:     { listStyle: 'none', padding: 0, margin: 0, fontSize: 13 },
  timelineItem: { display: 'flex', gap: 10, padding: '6px 0', borderTop: '1px solid #f1f5f9', color: '#334155' },
  time:         { color: '#94a3b8', minWidth: 80 },
  source:       { marginLeft: 'auto', fontSize: 11, color: '#94a3b8' },
  agentLine:    { background: '#eff6ff', borderRadius: 8, padding: '8px 12px', fontSize: 13, color: '#1e3a8a', maxWidth: '85%' },
  customerLine: { background: '#f8fafc', borderRadius: 8, padding: '8px 12px', fontSize: 13, color: '#334155', maxWidth: '85%', alignSelf: 'flex-end' },
  speaker:      { fontSize: 11, fontWeight: 700, opacity: 0.7, marginBottom: 2 },
  stopBtn:      { padding: '6px 12px', background: '#fff', border: '1px solid #fca5a5', color: '#b91c1c', borderRadius: 6, fontSize: 13, cursor: 'pointer' },
  warnBox:      { background: '#fffbeb', border: '1px solid #fcd34d', color: '#92400e', padding: '10px 14px', borderRadius: 8, marginBottom: 16, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
