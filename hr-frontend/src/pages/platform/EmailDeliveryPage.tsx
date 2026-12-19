import { useEffect, useState } from 'react'
import { apiError } from '../../api/accountApi'
import { getDeliveries, getDeliveryCounts, retryDelivery, type Delivery, type DeliveryStatus } from '../../api/notificationsApi'

const LABEL: Record<DeliveryStatus, string> = { PENDING: 'Waiting', SENDING: 'Sending', SENT: 'Sent', DEAD: 'Failed' }
const COLOR: Record<DeliveryStatus, string> = { PENDING: '#b45309', SENDING: '#1d4ed8', SENT: '#15803d', DEAD: '#b91c1c' }

/** Outgoing emails for support staff: what was sent, what waits for a retry, and what failed for good. */
export default function EmailDeliveryPage() {
  const [filter, setFilter] = useState<DeliveryStatus | undefined>()
  const [rows, setRows] = useState<Delivery[]>([])
  const [counts, setCounts] = useState<Partial<Record<DeliveryStatus, number>>>({})
  const [error, setError] = useState('')

  const load = () => {
    setError('')
    getDeliveries(filter).then(p => setRows(p.content)).catch(e => setError(apiError(e, 'Could not load emails.')))
    getDeliveryCounts().then(setCounts).catch(() => setCounts({}))
  }
  useEffect(load, [filter]) // eslint-disable-line react-hooks/exhaustive-deps

  const retry = async (id: string) => {
    try { await retryDelivery(id); load() } catch (e) { setError(apiError(e, 'Could not retry.')) }
  }

  return (
    <div style={{ padding: 32, maxWidth: 1100 }}>
      <h2 style={{ margin: '0 0 6px', color: '#1e293b' }}>Email delivery</h2>
      <p style={{ margin: '0 0 16px', fontSize: 13, color: '#64748b' }}>
        Emails are sent by a background worker and tried again after a failure (1 minute, 5 minutes, 30 minutes, 2 hours,
        6 hours). Contents are deleted once sent.
      </p>
      <div style={{ display: 'flex', gap: 8, marginBottom: 16, flexWrap: 'wrap' }}>
        <button style={chip(filter === undefined)} onClick={() => setFilter(undefined)}>All</button>
        {(Object.keys(LABEL) as DeliveryStatus[]).map(s => (
          <button key={s} style={chip(filter === s)} onClick={() => setFilter(s)}>{LABEL[s]} ({counts[s] ?? 0})</button>
        ))}
      </div>
      {error && <div style={{ color: '#b91c1c', marginBottom: 12 }}>{error}</div>}
      <table style={{ width: '100%', borderCollapse: 'collapse', background: '#fff', fontSize: 14 }}>
        <thead><tr style={{ textAlign: 'left', color: '#64748b' }}>
          <th style={cell}>To</th><th style={cell}>Subject</th><th style={cell}>Status</th><th style={cell}>Tries</th>
          <th style={cell}>Queued</th><th style={cell}></th>
        </tr></thead>
        <tbody>
          {rows.length === 0 && <tr><td style={cell} colSpan={6}>No emails.</td></tr>}
          {rows.map(r => (
            <tr key={r.id} style={{ borderTop: '1px solid #f1f5f9', verticalAlign: 'top' }}>
              <td style={cell}>{r.recipient}</td>
              <td style={cell}>{r.subject}{r.lastError && <div style={{ fontSize: 12, color: '#b91c1c' }}>{r.lastError}</div>}</td>
              <td style={{ ...cell, color: COLOR[r.status], fontWeight: 600 }}>{LABEL[r.status]}
                {r.nextAttemptAt && <div style={{ fontSize: 12, color: '#64748b', fontWeight: 400 }}>next {new Date(r.nextAttemptAt).toLocaleString()}</div>}
              </td>
              <td style={cell}>{r.attempts}</td>
              <td style={cell}>{new Date(r.createdAt).toLocaleString()}</td>
              <td style={cell}>{r.status === 'DEAD' && <button style={chip(false)} onClick={() => retry(r.id)}>Send again</button>}</td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  )
}

const cell: React.CSSProperties = { padding: '10px 12px' }
const chip = (on: boolean): React.CSSProperties => ({
  background: on ? '#1d4ed8' : '#fff', color: on ? '#fff' : '#334155', border: '1px solid ' + (on ? '#1d4ed8' : '#cbd5e1'),
  borderRadius: 6, padding: '5px 12px', cursor: 'pointer', fontSize: 13,
})
