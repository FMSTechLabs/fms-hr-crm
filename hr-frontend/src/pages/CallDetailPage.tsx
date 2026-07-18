import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { getCall, cancelCall, type CallSessionResponse } from '../api/callsApi'

const STATUS_COLOR: Record<string, string> = {
  INITIATED: '#3b82f6', IN_PROGRESS: '#f59e0b',
  COMPLETED: '#22c55e', FAILED: '#ef4444', CANCELLED: '#6b7280',
}

export default function CallDetailPage() {
  const { id }   = useParams<{ id: string }>()
  const navigate = useNavigate()
  const [call, setCall]       = useState<CallSessionResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError]     = useState('')

  useEffect(() => {
    if (!id) return
    getCall(id)
      .then(setCall)
      .catch(() => setError('Call session not found.'))
      .finally(() => setLoading(false))
  }, [id])

  const handleCancel = async () => {
    if (!call || !confirm('Cancel this call?')) return
    try {
      await cancelCall(call.id)
      navigate('/calls')
    } catch {
      setError('Could not cancel call.')
    }
  }

  if (loading) return <p style={styles.msg}>Loading…</p>
  if (error)   return <p style={{ ...styles.msg, color: '#ef4444' }}>{error}</p>
  if (!call)   return null

  return (
    <div style={styles.page}>
      <button style={styles.back} onClick={() => navigate('/calls')}>← Back to Calls</button>
      <h2 style={styles.heading}>Call Session</h2>

      <div style={styles.card}>
        <div style={{ marginBottom: 16 }}>
          <span style={{ ...styles.badge, background: STATUS_COLOR[call.status] ?? '#64748b' }}>
            {call.status.replace(/_/g, ' ')}
          </span>
        </div>
        <Field label="Session ID"  value={call.id} />
        <Field label="Lead ID"     value={call.leadId} />
        <Field label="Recruiter"   value={call.recruiterId} />
        <Field label="Duration"    value={call.durationSeconds != null ? `${call.durationSeconds}s` : undefined} />
        <Field label="Started"     value={call.startedAt ? new Date(call.startedAt).toLocaleString() : undefined} />
        <Field label="Ended"       value={call.endedAt ? new Date(call.endedAt).toLocaleString() : undefined} />
        <Field label="Created"     value={new Date(call.createdAt).toLocaleString()} />
      </div>

      {call.status === 'IN_PROGRESS' && (
        <button style={styles.dangerBtn} onClick={handleCancel}>Cancel Call</button>
      )}
    </div>
  )
}

function Field({ label, value }: { label: string; value?: string }) {
  return (
    <div style={{ marginBottom: 12 }}>
      <span style={{ fontSize: 12, color: '#64748b', fontWeight: 600, textTransform: 'uppercase' }}>
        {label}
      </span>
      <div style={{ fontSize: 14, color: '#1e293b', marginTop: 2, fontFamily: 'monospace' }}>
        {value || '—'}
      </div>
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  page: { padding: '32px 40px', flex: 1 },
  back: { background: 'none', border: 'none', color: '#3b82f6', cursor: 'pointer', fontSize: 14, padding: 0, marginBottom: 16 },
  heading: { margin: '0 0 24px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  card: { background: '#fff', borderRadius: 10, padding: 24, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', marginBottom: 20, maxWidth: 560 },
  badge: { display: 'inline-block', padding: '4px 12px', borderRadius: 12, color: '#fff', fontSize: 12, fontWeight: 600 },
  dangerBtn: { padding: '10px 20px', background: '#ef4444', color: '#fff', border: 'none', borderRadius: 6, fontSize: 14, cursor: 'pointer' },
  msg: { textAlign: 'center', color: '#64748b', padding: 40 },
}
