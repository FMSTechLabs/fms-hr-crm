import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import {
  apiErrorMessage, listVoiceCalls, startVoiceCall, terminateVoiceCall, type VoiceCall,
} from '../../api/voiceApi'
import { CallStatusBadge } from './callStatus'
import { formatDateTime, formatDuration } from './callFormat'

interface Props {
  leadId: string
  leadName: string
  phone?: string
  onClose: () => void
}

const POLL_MS = 3000

/** Side panel on the Leads page: start an AI call for one lead and follow it live. */
export default function LeadCallPanel({ leadId, leadName, phone, onClose }: Props) {
  const [calls, setCalls] = useState<VoiceCall[]>([])
  const [loading, setLoading] = useState(true)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  // One key per click intent, so a double click or a retried request never places two calls.
  const pendingKey = useRef<string | null>(null)

  const load = useCallback(() => {
    listVoiceCalls({ leadId, size: 10 })
      .then((page) => setCalls(page.content))
      .catch((e) => setError(apiErrorMessage(e, 'Could not load calls for this lead.')))
      .finally(() => setLoading(false))
  }, [leadId])

  useEffect(load, [load])

  const active = calls.find((c) => c.active)
  const activeId = active?.id
  useEffect(() => {
    if (!activeId) return
    const timer = setInterval(load, POLL_MS)
    return () => clearInterval(timer)
  }, [activeId, load])

  const handleCall = async () => {
    setError('')
    setBusy(true)
    pendingKey.current = pendingKey.current ?? crypto.randomUUID()
    try {
      await startVoiceCall(leadId, pendingKey.current)
      pendingKey.current = null
      load()
    } catch (e) {
      pendingKey.current = null
      setError(apiErrorMessage(e, 'Could not start the call.'))
    } finally {
      setBusy(false)
    }
  }

  const handleStop = async (id: string) => {
    setError('')
    try {
      await terminateVoiceCall(id)
      load()
    } catch (e) {
      setError(apiErrorMessage(e, 'Could not stop the call.'))
    }
  }

  return (
    <div style={s.overlay} onClick={onClose}>
      <aside style={s.panel} onClick={(e) => e.stopPropagation()} aria-label={`AI calls for ${leadName}`}>
        <div style={s.header}>
          <div>
            <div style={s.title}>{leadName}</div>
            <div style={s.sub}>{phone || 'No phone number'}</div>
          </div>
          <button style={s.close} onClick={onClose} aria-label="Close">×</button>
        </div>

        <button style={{ ...s.callBtn, ...(busy || active ? s.disabled : {}) }} disabled={busy || !!active} onClick={handleCall}>
          {busy ? 'Starting…' : active ? 'Call in progress' : '📞 Start AI call'}
        </button>
        <p style={s.hint}>The AI agent calls the lead in the background. Status updates here automatically.</p>

        {error && <div style={s.error}>{error}</div>}

        {active && (
          <div style={s.liveBox}>
            <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
              <CallStatusBadge status={active.status} />
              <span style={s.sub}>{active.providerName}</span>
            </div>
            <div style={{ display: 'flex', gap: 8, marginTop: 10 }}>
              <Link to={`/tenant/voice/calls/${active.id}`} style={s.link}>Open details</Link>
              {(active.status === 'QUEUED' || active.status === 'DIALING') && (
                <button style={s.stopBtn} onClick={() => handleStop(active.id)}>Stop call</button>
              )}
            </div>
          </div>
        )}

        <h4 style={s.section}>Recent AI calls</h4>
        {loading ? <p style={s.sub}>Loading…</p> : calls.length === 0 ? (
          <p style={s.sub}>No AI calls to this lead yet.</p>
        ) : (
          <ul style={s.list}>
            {calls.map((c) => (
              <li key={c.id} style={s.item}>
                <Link to={`/tenant/voice/calls/${c.id}`} style={{ ...s.link, display: 'block' }}>
                  <div style={{ display: 'flex', justifyContent: 'space-between' }}>
                    <CallStatusBadge status={c.status} />
                    <span style={s.sub}>{formatDuration(c.durationSec)}</span>
                  </div>
                  <div style={s.sub}>{formatDateTime(c.createdAt)}{c.outcome ? ` · AI rating: ${c.outcome}` : ''}</div>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </aside>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  overlay:  { position: 'fixed', inset: 0, background: 'rgba(15,23,42,0.25)', display: 'flex', justifyContent: 'flex-end', zIndex: 50 },
  panel:    { width: 380, maxWidth: '100%', height: '100%', background: '#fff', padding: 24, boxShadow: '-4px 0 20px rgba(0,0,0,0.1)', overflowY: 'auto', boxSizing: 'border-box' },
  header:   { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 18 },
  title:    { fontSize: 18, fontWeight: 700, color: '#1e293b' },
  sub:      { fontSize: 12, color: '#64748b', margin: 0 },
  close:    { background: 'none', border: 'none', fontSize: 24, cursor: 'pointer', color: '#64748b', lineHeight: 1 },
  callBtn:  { width: '100%', padding: '11px 16px', background: '#16a34a', color: '#fff', border: 'none', borderRadius: 8, fontSize: 14, fontWeight: 700, cursor: 'pointer' },
  disabled: { background: '#94a3b8', cursor: 'not-allowed' },
  hint:     { fontSize: 12, color: '#64748b', margin: '8px 0 14px' },
  error:    { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '10px 12px', borderRadius: 8, fontSize: 13, marginBottom: 12 },
  liveBox:  { border: '1px solid #c7d2fe', background: '#eef2ff', borderRadius: 8, padding: 12, marginBottom: 16 },
  link:     { color: '#2563eb', textDecoration: 'none', fontSize: 13, fontWeight: 600 },
  stopBtn:  { padding: '3px 10px', background: '#fff', border: '1px solid #fca5a5', color: '#b91c1c', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  section:  { fontSize: 13, fontWeight: 700, color: '#334155', margin: '8px 0 8px' },
  list:     { listStyle: 'none', padding: 0, margin: 0 },
  item:     { borderTop: '1px solid #f1f5f9', padding: '10px 0' },
}
