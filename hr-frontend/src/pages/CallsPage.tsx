import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getCalls, initiateCall, cancelCall, type CallSessionResponse } from '../api/callsApi'

const DEFAULT_TENANT    = '00000000-0000-0000-0000-000000000001'
const DEFAULT_RECRUITER = '00000000-0000-0000-0000-000000000001'

const STATUS_COLOR: Record<string, string> = {
  INITIATED: '#3b82f6', IN_PROGRESS: '#f59e0b',
  COMPLETED: '#22c55e', FAILED: '#ef4444', CANCELLED: '#6b7280',
}

export default function CallsPage() {
  const [calls, setCalls]   = useState<CallSessionResponse[]>([])
  const [total, setTotal]   = useState(0)
  const [page, setPage]     = useState(0)
  const [loading, setLoading] = useState(true)
  const [error, setError]   = useState('')
  const [leadId, setLeadId] = useState('')

  const load = (p: number) => {
    setLoading(true)
    getCalls({ tenantId: DEFAULT_TENANT, page: p })
      .then((res) => { setCalls(res.content); setTotal(res.totalElements) })
      .catch(() => setError('Could not load calls — is hr-calling-service running?'))
      .finally(() => setLoading(false))
  }

  useEffect(() => { load(page) }, [page])

  const handleInitiate = async () => {
    if (!leadId.trim()) { setError('Enter a Lead ID.'); return }
    setError('')
    try {
      await initiateCall({ recruiterId: DEFAULT_RECRUITER, leadId: leadId.trim(), tenantId: DEFAULT_TENANT })
      setLeadId('')
      load(0)
    } catch {
      setError('Call initiation failed.')
    }
  }

  const handleCancel = async (id: string) => {
    try {
      await cancelCall(id)
      load(page)
    } catch {
      setError('Could not cancel call.')
    }
  }

  return (
    <div style={styles.page}>
      <h2 style={styles.heading}>Calls</h2>

      {/* Quick call */}
      <div style={styles.quickCall}>
        <input
          style={styles.input}
          placeholder="Lead ID (UUID)"
          value={leadId}
          onChange={(e) => setLeadId(e.target.value)}
        />
        <button style={styles.primaryBtn} onClick={handleInitiate}>Call</button>
      </div>

      {error && <p style={{ color: '#ef4444', marginBottom: 12 }}>{error}</p>}

      {loading ? (
        <p style={styles.msg}>Loading…</p>
      ) : (
        <>
          <table style={styles.table}>
            <thead>
              <tr>
                {['Lead ID', 'Status', 'Duration', 'Started', ''].map((h) => (
                  <th key={h} style={styles.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {calls.map((c) => (
                <tr key={c.id}>
                  <td style={styles.td}>
                    <Link to={`/calls/${c.id}`} style={{ color: '#3b82f6', textDecoration: 'none' }}>
                      {c.leadId.slice(0, 8)}…
                    </Link>
                  </td>
                  <td style={styles.td}>
                    <span style={{ ...styles.badge, background: STATUS_COLOR[c.status] ?? '#64748b' }}>
                      {c.status.replace(/_/g, ' ')}
                    </span>
                  </td>
                  <td style={styles.td}>{c.durationSeconds != null ? `${c.durationSeconds}s` : '—'}</td>
                  <td style={styles.td}>{c.startedAt ? new Date(c.startedAt).toLocaleString() : '—'}</td>
                  <td style={styles.td}>
                    {c.status === 'IN_PROGRESS' && (
                      <button style={styles.dangerBtn} onClick={() => handleCancel(c.id)}>Cancel</button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <div style={styles.pagination}>
            <button disabled={page === 0} style={styles.pageBtn} onClick={() => setPage(page - 1)}>← Prev</button>
            <span style={{ fontSize: 13, color: '#64748b' }}>Page {page + 1} · {total} calls</span>
            <button disabled={calls.length < 20} style={styles.pageBtn} onClick={() => setPage(page + 1)}>Next →</button>
          </div>
        </>
      )}
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  page: { padding: '32px 40px', flex: 1 },
  heading: { margin: '0 0 20px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  quickCall: { display: 'flex', gap: 8, marginBottom: 20 },
  input: { padding: '10px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, width: 320 },
  primaryBtn: { padding: '10px 20px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 14, fontWeight: 600, cursor: 'pointer' },
  dangerBtn: { padding: '5px 12px', background: '#ef4444', color: '#fff', border: 'none', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  badge: { display: 'inline-block', padding: '2px 10px', borderRadius: 12, color: '#fff', fontSize: 12, fontWeight: 600 },
  table: { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10 },
  th: { textAlign: 'left', padding: '10px 16px', background: '#f8fafc', fontSize: 12, fontWeight: 600, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td: { padding: '12px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  pagination: { display: 'flex', alignItems: 'center', gap: 16, marginTop: 16, justifyContent: 'center' },
  pageBtn: { padding: '6px 14px', border: '1px solid #d1d5db', borderRadius: 6, background: '#fff', cursor: 'pointer', fontSize: 13 },
  msg: { textAlign: 'center', color: '#64748b', padding: 40 },
}
