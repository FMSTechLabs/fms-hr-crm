import { useEffect, useState } from 'react'
import {
  apiError, getPlatformRequests, handlePlatformRequest, REQUEST_LABEL, type PlatformAccountRequest,
} from '../../api/accountApi'

/** Customers' support, data export and cancellation requests, for the platform team. */
export default function RequestsPage() {
  const [openOnly, setOpenOnly] = useState(true)
  const [requests, setRequests] = useState<PlatformAccountRequest[]>([])
  const [notes, setNotes] = useState<Record<string, string>>({})
  const [error, setError] = useState('')

  const load = (open = openOnly) =>
    getPlatformRequests(open).then(setRequests).catch(e => setError(apiError(e, 'Could not load requests.')))
  useEffect(() => { load(openOnly) }, [openOnly]) // eslint-disable-line react-hooks/exhaustive-deps

  const move = async (r: PlatformAccountRequest, status: 'IN_PROGRESS' | 'RESOLVED') => {
    setError('')
    try {
      await handlePlatformRequest(r.id, status, notes[r.id] || undefined)
      await load()
    } catch (e) {
      setError(apiError(e, 'Could not update the request.'))
    }
  }

  return (
    <div style={{ padding: 32, maxWidth: 1100 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 }}>
        <h2 style={{ margin: 0, color: '#1e293b' }}>Customer requests</h2>
        <label style={{ fontSize: 14 }}>
          <input type="checkbox" checked={openOnly} onChange={e => setOpenOnly(e.target.checked)} /> Open only
        </label>
      </div>
      {error && <div style={{ color: '#b91c1c', marginBottom: 12 }}>{error}</div>}
      {requests.length === 0 && <p style={{ color: '#64748b' }}>No requests.</p>}
      {requests.map(r => (
        <div key={r.id} style={{ background: '#fff', border: '1px solid #e2e8f0', borderRadius: 10, padding: 16, marginBottom: 12 }}>
          <div style={{ display: 'flex', justifyContent: 'space-between', gap: 12, flexWrap: 'wrap' }}>
            <div>
              <strong>{REQUEST_LABEL[r.type]}</strong> · {r.subject}
              <div style={{ fontSize: 13, color: '#64748b' }}>
                {r.tenantName} · {r.requestedBy} · {new Date(r.createdAt).toLocaleString()} · {r.status.replace('_', ' ').toLowerCase()}
              </div>
            </div>
          </div>
          {r.message && <p style={{ fontSize: 14, whiteSpace: 'pre-wrap' }}>{r.message}</p>}
          {r.resolutionNote && <p style={{ fontSize: 13, color: '#334155' }}>Reply: {r.resolutionNote}</p>}
          {(r.status === 'OPEN' || r.status === 'IN_PROGRESS') && (
            <div style={{ display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 8 }}>
              <input style={{ flex: 1, minWidth: 220, padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6 }}
                     placeholder="Reply the customer sees (optional)" value={notes[r.id] ?? ''}
                     onChange={e => setNotes({ ...notes, [r.id]: e.target.value })} />
              {r.status === 'OPEN' && <button style={btn} onClick={() => move(r, 'IN_PROGRESS')}>Start</button>}
              <button style={{ ...btn, background: '#16a34a', color: '#fff', border: 'none' }} onClick={() => move(r, 'RESOLVED')}>Resolve</button>
            </div>
          )}
        </div>
      ))}
    </div>
  )
}

const btn: React.CSSProperties = { padding: '8px 14px', borderRadius: 6, border: '1px solid #cbd5e1', background: '#fff', cursor: 'pointer' }
