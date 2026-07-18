import { useEffect, useState } from 'react'
import { getAuditLogs, type AuditLogResponse } from '../../api/platformApi'

const ACTION_COLOR: Record<string, string> = {
  TENANT_CREATED:         '#22c55e',
  TENANT_SUSPENDED:       '#ef4444',
  TENANT_ACTIVATED:       '#22c55e',
  TENANT_DELETED:         '#ef4444',
  TENANT_DEACTIVATED:     '#94a3b8',
  SUBSCRIPTION_UPDATED:   '#3b82f6',
  SUBSCRIPTION_RENEWED:   '#22c55e',
  SUBSCRIPTION_CANCELLED: '#ef4444',
  PASSWORD_RESET:         '#f59e0b',
  USER_UNLOCKED:          '#8b5cf6',
}

export default function AuditPage() {
  const [logs,    setLogs]    = useState<AuditLogResponse[]>([])
  const [total,   setTotal]   = useState(0)
  const [page,    setPage]    = useState(0)
  const [tenantId, setTenantId] = useState('')
  const [action,  setAction]  = useState('')
  const [loading, setLoading] = useState(true)
  const [error,   setError]   = useState('')

  const load = (p: number, tid: string, act: string) => {
    setLoading(true)
    getAuditLogs({
      page: p, size: 30,
      tenantId: tid ? Number(tid) : undefined,
      action: act || undefined,
    })
      .then((res) => { setLogs(res.content); setTotal(res.totalElements) })
      .catch(() => setError('Could not load audit logs.'))
      .finally(() => setLoading(false))
  }

  useEffect(() => { load(page, tenantId, action) }, [page])

  const handleFilter = () => { setPage(0); load(0, tenantId, action) }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Audit Logs</h2>
        <span style={s.count}>{total} events</span>
      </div>

      {error && <div style={s.errorBanner}>{error}</div>}

      {/* Filters */}
      <div style={s.toolbar}>
        <input
          style={s.input}
          placeholder="Tenant ID"
          value={tenantId}
          onChange={(e) => setTenantId(e.target.value)}
          type="number"
        />
        <input
          style={s.input}
          placeholder="Action (e.g. TENANT_CREATED)"
          value={action}
          onChange={(e) => setAction(e.target.value.toUpperCase())}
        />
        <button style={s.primaryBtn} onClick={handleFilter}>Filter</button>
        <button style={s.ghostBtn} onClick={() => { setTenantId(''); setAction(''); setPage(0); load(0, '', '') }}>
          Clear
        </button>
      </div>

      {loading ? (
        <p style={s.msg}>Loading…</p>
      ) : logs.length === 0 ? (
        <div style={s.empty}>No audit events found.</div>
      ) : (
        <>
          <table style={s.table}>
            <thead>
              <tr>
                {['Time', 'Action', 'Actor', 'Tenant', 'Details'].map((h) => (
                  <th key={h} style={s.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {logs.map((log) => (
                <tr key={log.id}>
                  <td style={s.td}>
                    <div style={{ fontSize: 13 }}>{new Date(log.createdAt).toLocaleDateString()}</div>
                    <div style={{ fontSize: 11, color: '#94a3b8' }}>{new Date(log.createdAt).toLocaleTimeString()}</div>
                  </td>
                  <td style={s.td}>
                    <span style={{
                      ...s.badge,
                      background: `${ACTION_COLOR[log.action] ?? '#64748b'}18`,
                      color: ACTION_COLOR[log.action] ?? '#64748b',
                    }}>
                      {log.action.replace(/_/g, ' ')}
                    </span>
                  </td>
                  <td style={s.td}>{log.actorEmail}</td>
                  <td style={s.td}>{log.tenantId ? `#${log.tenantId}` : '—'}</td>
                  <td style={{ ...s.td, maxWidth: 320, overflow: 'hidden', textOverflow: 'ellipsis', whiteSpace: 'nowrap', fontSize: 12, color: '#64748b' }}>
                    {log.details ?? '—'}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          <div style={s.pagination}>
            <button disabled={page === 0} style={s.pageBtn} onClick={() => setPage(page - 1)}>← Prev</button>
            <span style={{ fontSize: 13, color: '#64748b' }}>Page {page + 1} · {total} total</span>
            <button disabled={logs.length < 30} style={s.pageBtn} onClick={() => setPage(page + 1)}>Next →</button>
          </div>
        </>
      )}
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:       { padding: '32px 40px' },
  header:     { display: 'flex', alignItems: 'center', gap: 16, marginBottom: 24 },
  heading:    { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  count:      { fontSize: 13, color: '#64748b', background: '#f1f5f9', padding: '4px 10px', borderRadius: 12, fontWeight: 500 },
  toolbar:    { display: 'flex', gap: 10, marginBottom: 20, alignItems: 'center', flexWrap: 'wrap' },
  input:      { padding: '8px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, minWidth: 160, outline: 'none' },
  primaryBtn: { padding: '8px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  ghostBtn:   { padding: '8px 14px', background: 'none', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, cursor: 'pointer', color: '#64748b' },
  table:      { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:         { textAlign: 'left', padding: '10px 16px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:         { padding: '12px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  badge:      { display: 'inline-block', fontSize: 11, fontWeight: 600, padding: '3px 8px', borderRadius: 4, letterSpacing: 0.4 },
  pagination: { display: 'flex', alignItems: 'center', gap: 16, marginTop: 16, justifyContent: 'center' },
  pageBtn:    { padding: '6px 14px', border: '1px solid #d1d5db', borderRadius: 6, background: '#fff', cursor: 'pointer', fontSize: 13 },
  errorBanner:{ background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 14 },
  empty:      { background: '#fff', borderRadius: 10, padding: '48px 24px', textAlign: 'center', color: '#64748b', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  msg:        { textAlign: 'center', color: '#64748b', padding: 40 },
}
