import { useEffect, useState } from 'react'
import { useParams, useNavigate } from 'react-router-dom'
import { getLead, transitionLead, deleteLead, type LeadResponse, type LeadStatus } from '../api/leadsApi'

const TRANSITIONS: Record<LeadStatus, LeadStatus[]> = {
  NEW:            ['CONTACTED', 'CLOSED'],
  CONTACTED:      ['INTERESTED', 'NOT_INTERESTED', 'CLOSED'],
  INTERESTED:     ['CONVERTED', 'CLOSED'],
  CONVERTED:      ['CLOSED'],
  NOT_INTERESTED: ['CLOSED'],
  CLOSED:         [],
}

const STATUS_COLOR: Record<LeadStatus, string> = {
  NEW: '#3b82f6', CONTACTED: '#f59e0b', INTERESTED: '#10b981',
  CONVERTED: '#22c55e', NOT_INTERESTED: '#f97316', CLOSED: '#6b7280',
}

export default function LeadDetailPage() {
  const { id }     = useParams<{ id: string }>()
  const navigate   = useNavigate()
  const [lead, setLead]       = useState<LeadResponse | null>(null)
  const [loading, setLoading] = useState(true)
  const [note, setNote]       = useState('')
  const [error, setError]     = useState('')

  useEffect(() => {
    if (!id) return
    getLead(id)
      .then(setLead)
      .catch(() => setError('Lead not found.'))
      .finally(() => setLoading(false))
  }, [id])

  const handleTransition = async (newStatus: LeadStatus) => {
    if (!lead) return
    try {
      const updated = await transitionLead(lead.id, newStatus, note || undefined)
      setLead(updated)
      setNote('')
    } catch {
      setError('Transition failed.')
    }
  }

  const handleDelete = async () => {
    if (!lead || !confirm('Delete this lead?')) return
    try {
      await deleteLead(lead.id)
      navigate('/leads')
    } catch {
      setError('Delete failed.')
    }
  }

  if (loading) return <p style={styles.msg}>Loading…</p>
  if (error)   return <p style={{ ...styles.msg, color: '#ef4444' }}>{error}</p>
  if (!lead)   return null

  const nextStatuses = TRANSITIONS[lead.status] ?? []

  return (
    <div style={styles.page}>
      <button style={styles.back} onClick={() => navigate('/leads')}>← Back to Leads</button>
      <h2 style={styles.heading}>{lead.name}</h2>

      <div style={styles.grid}>
        {/* Details */}
        <div style={styles.card}>
          <h3 style={styles.cardTitle}>Details</h3>
          <Field label="Phone"    value={lead.phone} />
          <Field label="Email"    value={lead.email} />
          <Field label="Company"  value={lead.company} />
          <Field label="Position" value={lead.positionRequired} />
          <Field label="Source"   value={lead.source} />
          <Field label="Created"  value={new Date(lead.createdAt).toLocaleString()} />
          <div style={{ marginTop: 12 }}>
            <span style={{ ...styles.badge, background: STATUS_COLOR[lead.status] }}>
              {lead.status.replace(/_/g, ' ')}
            </span>
          </div>
        </div>

        {/* Status transition */}
        <div style={styles.card}>
          <h3 style={styles.cardTitle}>Update Status</h3>
          <label style={styles.label}>Note (optional)</label>
          <textarea
            style={styles.textarea}
            value={note}
            onChange={(e) => setNote(e.target.value)}
            rows={3}
            placeholder="Add a note…"
          />
          {nextStatuses.length > 0 ? (
            <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginTop: 12 }}>
              {nextStatuses.map((s) => (
                <button
                  key={s}
                  style={{ ...styles.transBtn, background: STATUS_COLOR[s] }}
                  onClick={() => handleTransition(s)}
                >
                  → {s.replace(/_/g, ' ')}
                </button>
              ))}
            </div>
          ) : (
            <p style={{ color: '#64748b', fontSize: 13, marginTop: 8 }}>No further transitions available.</p>
          )}
        </div>
      </div>

      <button style={styles.deleteBtn} onClick={handleDelete}>Delete Lead</button>
    </div>
  )
}

function Field({ label, value }: { label: string; value?: string }) {
  return (
    <div style={{ marginBottom: 10 }}>
      <span style={{ fontSize: 12, color: '#64748b', fontWeight: 600, textTransform: 'uppercase' }}>
        {label}
      </span>
      <div style={{ fontSize: 14, color: '#1e293b', marginTop: 2 }}>{value || '—'}</div>
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  page: { padding: '32px 40px', flex: 1 },
  back: {
    background: 'none', border: 'none', color: '#3b82f6', cursor: 'pointer',
    fontSize: 14, padding: 0, marginBottom: 16,
  },
  heading: { margin: '0 0 24px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  grid: { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 20, marginBottom: 24 },
  card: { background: '#fff', borderRadius: 10, padding: 24, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  cardTitle: { margin: '0 0 16px', fontSize: 16, fontWeight: 600, color: '#1e293b' },
  badge: {
    display: 'inline-block', padding: '4px 12px', borderRadius: 12,
    color: '#fff', fontSize: 12, fontWeight: 600,
  },
  label: { display: 'block', fontSize: 13, fontWeight: 500, color: '#374151', marginBottom: 4 },
  textarea: {
    width: '100%', padding: '9px 12px', border: '1px solid #d1d5db',
    borderRadius: 6, fontSize: 14, resize: 'vertical', boxSizing: 'border-box',
  },
  transBtn: {
    padding: '8px 16px', border: 'none', borderRadius: 6,
    color: '#fff', fontWeight: 600, cursor: 'pointer', fontSize: 13,
  },
  deleteBtn: {
    padding: '10px 20px', background: '#ef4444', color: '#fff', border: 'none',
    borderRadius: 6, fontSize: 14, cursor: 'pointer',
  },
  msg: { textAlign: 'center', color: '#64748b', padding: 40 },
}
