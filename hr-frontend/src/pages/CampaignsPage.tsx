import { useEffect, useState } from 'react'
import {
  getCampaigns,
  createCampaign,
  startCampaign,
  stopCampaign,
  type CampaignResponse,
  type CampaignRequest,
} from '../api/campaignsApi'

const STATUS_COLOR: Record<string, string> = {
  DRAFT: '#64748b', SCHEDULED: '#8b5cf6', RUNNING: '#f59e0b',
  PAUSED: '#f97316', COMPLETED: '#22c55e', STOPPED: '#ef4444',
}

export default function CampaignsPage() {
  const [campaigns, setCampaigns] = useState<CampaignResponse[]>([])
  const [total, setTotal]         = useState(0)
  const [page, setPage]           = useState(0)
  const [loading, setLoading]     = useState(true)
  const [showForm, setShowForm]   = useState(false)
  const [error, setError]         = useState('')
  const [form, setForm]           = useState<CampaignRequest>({ name: '', agentCount: 1 })

  const load = (p: number) => {
    setLoading(true)
    getCampaigns(p)
      .then((res) => { setCampaigns(res.content); setTotal(res.totalElements) })
      .catch(() => setError('Could not load campaigns — is hr-calling-service running?'))
      .finally(() => setLoading(false))
  }

  useEffect(() => { load(page) }, [page])

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createCampaign(form)
      setForm({ name: '', agentCount: 1 })
      setShowForm(false)
      load(0)
    } catch {
      setError('Failed to create campaign.')
    }
  }

  const handleStart = async (id: string) => {
    try { await startCampaign(id); load(page) }
    catch { setError('Could not start campaign.') }
  }

  const handleStop = async (id: string) => {
    try { await stopCampaign(id); load(page) }
    catch { setError('Could not stop campaign.') }
  }

  return (
    <div style={styles.page}>
      <div style={styles.header}>
        <h2 style={styles.heading}>Campaigns</h2>
        <button style={styles.primaryBtn} onClick={() => setShowForm(!showForm)}>
          {showForm ? 'Cancel' : '+ New Campaign'}
        </button>
      </div>

      {showForm && (
        <form style={styles.form} onSubmit={handleCreate}>
          <h3 style={{ margin: '0 0 16px', color: '#1e293b' }}>New Campaign</h3>
          <div style={{ marginBottom: 12 }}>
            <label style={styles.label}>Name *</label>
            <input style={styles.input} required value={form.name}
              onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} />
          </div>
          <div style={{ marginBottom: 12 }}>
            <label style={styles.label}>Description</label>
            <input style={styles.input} value={form.description ?? ''}
              onChange={(e) => setForm((f) => ({ ...f, description: e.target.value }))} />
          </div>
          <div style={{ marginBottom: 12 }}>
            <label style={styles.label}>Parallel Agents (1–10)</label>
            <input style={styles.input} type="number" min={1} max={10} value={form.agentCount}
              onChange={(e) => setForm((f) => ({ ...f, agentCount: +e.target.value }))} />
          </div>
          <div style={{ marginBottom: 12 }}>
            <label style={styles.label}>Target Lead Status</label>
            <select style={styles.input} value={form.targetLeadStatus ?? 'NEW'}
              onChange={(e) => setForm((f) => ({ ...f, targetLeadStatus: e.target.value }))}>
              {['NEW', 'CONTACTED', 'INTERESTED'].map((s) => (
                <option key={s} value={s}>{s}</option>
              ))}
            </select>
          </div>
          <button style={styles.primaryBtn} type="submit">Create Campaign</button>
        </form>
      )}

      {error && <p style={{ color: '#ef4444', marginBottom: 12 }}>{error}</p>}

      {loading ? (
        <p style={styles.msg}>Loading…</p>
      ) : (
        <>
          <table style={styles.table}>
            <thead>
              <tr>
                {['Name', 'Status', 'Agents', 'Called', 'Completed', 'Created', ''].map((h) => (
                  <th key={h} style={styles.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {campaigns.map((c) => (
                <tr key={c.id}>
                  <td style={styles.td}>{c.name}</td>
                  <td style={styles.td}>
                    <span style={{ ...styles.badge, background: STATUS_COLOR[c.status] ?? '#64748b' }}>
                      {c.status}
                    </span>
                  </td>
                  <td style={styles.td}>{c.agentCount}</td>
                  <td style={styles.td}>{c.calledCount} / {c.totalLeads}</td>
                  <td style={styles.td}>{c.completedCount}</td>
                  <td style={styles.td}>{new Date(c.createdAt).toLocaleDateString()}</td>
                  <td style={styles.td}>
                    {(c.status === 'DRAFT' || c.status === 'SCHEDULED') && (
                      <button style={styles.successBtn} onClick={() => handleStart(c.id)}>Start</button>
                    )}
                    {c.status === 'RUNNING' && (
                      <button style={styles.dangerBtn} onClick={() => handleStop(c.id)}>Stop</button>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          <div style={styles.pagination}>
            <button disabled={page === 0} style={styles.pageBtn} onClick={() => setPage(page - 1)}>← Prev</button>
            <span style={{ fontSize: 13, color: '#64748b' }}>Page {page + 1} · {total} campaigns</span>
            <button disabled={campaigns.length < 20} style={styles.pageBtn} onClick={() => setPage(page + 1)}>Next →</button>
          </div>
        </>
      )}
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  page: { padding: '32px 40px', flex: 1 },
  header: { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading: { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  form: { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  label: { display: 'block', fontSize: 13, fontWeight: 500, color: '#374151', marginBottom: 4 },
  input: { width: '100%', padding: '9px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, boxSizing: 'border-box' },
  primaryBtn: { padding: '10px 20px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 14, fontWeight: 600, cursor: 'pointer' },
  successBtn: { padding: '5px 12px', background: '#22c55e', color: '#fff', border: 'none', borderRadius: 4, fontSize: 12, cursor: 'pointer', marginRight: 6 },
  dangerBtn: { padding: '5px 12px', background: '#ef4444', color: '#fff', border: 'none', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  badge: { display: 'inline-block', padding: '2px 10px', borderRadius: 12, color: '#fff', fontSize: 12, fontWeight: 600 },
  table: { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10 },
  th: { textAlign: 'left', padding: '10px 16px', background: '#f8fafc', fontSize: 12, fontWeight: 600, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td: { padding: '12px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  pagination: { display: 'flex', alignItems: 'center', gap: 16, marginTop: 16, justifyContent: 'center' },
  pageBtn: { padding: '6px 14px', border: '1px solid #d1d5db', borderRadius: 6, background: '#fff', cursor: 'pointer', fontSize: 13 },
  msg: { textAlign: 'center', color: '#64748b', padding: 40 },
}
