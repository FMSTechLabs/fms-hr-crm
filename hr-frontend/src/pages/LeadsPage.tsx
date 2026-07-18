import { useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import { getLeads, createLead, type LeadResponse, type LeadStatus, type LeadRequest } from '../api/leadsApi'

const STATUSES: LeadStatus[] = ['NEW', 'CONTACTED', 'INTERESTED', 'CONVERTED', 'NOT_INTERESTED', 'CLOSED']

const STATUS_COLOR: Record<LeadStatus, string> = {
  NEW: '#3b82f6',
  CONTACTED: '#f59e0b',
  INTERESTED: '#10b981',
  CONVERTED: '#22c55e',
  NOT_INTERESTED: '#f97316',
  CLOSED: '#6b7280',
}

export default function LeadsPage() {
  const [leads, setLeads]       = useState<LeadResponse[]>([])
  const [total, setTotal]       = useState(0)
  const [page, setPage]         = useState(0)
  const [filter, setFilter]     = useState<LeadStatus | ''>('')
  const [loading, setLoading]   = useState(true)
  const [showForm, setShowForm] = useState(false)
  const [error, setError]       = useState('')

  const [form, setForm] = useState<LeadRequest>({ name: '', phone: '' })

  const load = (p: number, s: LeadStatus | '') => {
    setLoading(true)
    getLeads({ page: p, size: 20, status: s || undefined })
      .then((res) => {
        setLeads(res.content)
        setTotal(res.totalElements)
      })
      .catch(() => setError('Could not load leads.'))
      .finally(() => setLoading(false))
  }

  useEffect(() => { load(page, filter) }, [page, filter])

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createLead(form)
      setForm({ name: '', phone: '' })
      setShowForm(false)
      load(0, filter)
    } catch {
      setError('Failed to create lead.')
    }
  }

  return (
    <div style={styles.page}>
      <div style={styles.header}>
        <h2 style={styles.heading}>Leads</h2>
        <button style={styles.primaryBtn} onClick={() => setShowForm(!showForm)}>
          {showForm ? 'Cancel' : '+ New Lead'}
        </button>
      </div>

      {/* Status filter */}
      <div style={styles.filters}>
        <button
          style={{ ...styles.filterBtn, ...(filter === '' ? styles.filterActive : {}) }}
          onClick={() => { setFilter(''); setPage(0) }}
        >All</button>
        {STATUSES.map((s) => (
          <button
            key={s}
            style={{ ...styles.filterBtn, ...(filter === s ? styles.filterActive : {}) }}
            onClick={() => { setFilter(s); setPage(0) }}
          >{s.replace(/_/g, ' ')}</button>
        ))}
      </div>

      {/* Create form */}
      {showForm && (
        <form style={styles.form} onSubmit={handleCreate}>
          <h3 style={{ margin: '0 0 16px', color: '#1e293b' }}>New Lead</h3>
          {[
            { key: 'name',             label: 'Name *',            type: 'text', required: true },
            { key: 'phone',            label: 'Phone *',           type: 'tel',  required: true },
            { key: 'email',            label: 'Email',             type: 'email' },
            { key: 'company',          label: 'Company' },
            { key: 'positionRequired', label: 'Position Required' },
          ].map(({ key, label, type = 'text', required }) => (
            <div key={key} style={{ marginBottom: 12 }}>
              <label style={styles.label}>{label}</label>
              <input
                style={styles.input}
                type={type}
                required={required}
                value={(form as any)[key] ?? ''}
                onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
              />
            </div>
          ))}
          <button style={styles.primaryBtn} type="submit">Create Lead</button>
        </form>
      )}

      {error && <p style={{ color: '#ef4444', marginBottom: 12 }}>{error}</p>}

      {/* Table */}
      {loading ? (
        <p style={styles.msg}>Loading…</p>
      ) : (
        <>
          <table style={styles.table}>
            <thead>
              <tr>
                {['Name', 'Phone', 'Company', 'Position', 'Status', 'Created'].map((h) => (
                  <th key={h} style={styles.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {leads.map((l) => (
                <tr key={l.id} style={styles.row}>
                  <td style={styles.td}>
                    <Link to={`/leads/${l.id}`} style={styles.nameLink}>{l.name}</Link>
                  </td>
                  <td style={styles.td}>{l.phone}</td>
                  <td style={styles.td}>{l.company || '—'}</td>
                  <td style={styles.td}>{l.positionRequired || '—'}</td>
                  <td style={styles.td}>
                    <span style={{ ...styles.badge, background: STATUS_COLOR[l.status] }}>
                      {l.status.replace(/_/g, ' ')}
                    </span>
                  </td>
                  <td style={styles.td}>{new Date(l.createdAt).toLocaleDateString()}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <div style={styles.pagination}>
            <button disabled={page === 0} style={styles.pageBtn} onClick={() => setPage(page - 1)}>← Prev</button>
            <span style={{ fontSize: 13, color: '#64748b' }}>
              Page {page + 1} · {total} leads
            </span>
            <button
              disabled={leads.length < 20}
              style={styles.pageBtn}
              onClick={() => setPage(page + 1)}
            >Next →</button>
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
  filters: { display: 'flex', gap: 8, flexWrap: 'wrap', marginBottom: 20 },
  filterBtn: {
    padding: '6px 14px', borderRadius: 20, border: '1px solid #d1d5db',
    background: '#fff', cursor: 'pointer', fontSize: 13,
  },
  filterActive: { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
  form: {
    background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24,
    boxShadow: '0 1px 6px rgba(0,0,0,0.06)',
  },
  label: { display: 'block', fontSize: 13, fontWeight: 500, color: '#374151', marginBottom: 4 },
  input: {
    width: '100%', padding: '9px 12px', border: '1px solid #d1d5db',
    borderRadius: 6, fontSize: 14, boxSizing: 'border-box',
  },
  primaryBtn: {
    padding: '10px 20px', background: '#3b82f6', color: '#fff', border: 'none',
    borderRadius: 6, fontSize: 14, fontWeight: 600, cursor: 'pointer',
  },
  table: { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10 },
  th: {
    textAlign: 'left', padding: '10px 16px', background: '#f8fafc',
    fontSize: 12, fontWeight: 600, color: '#64748b',
    textTransform: 'uppercase', letterSpacing: 0.5,
  },
  td: { padding: '12px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  row: {},
  nameLink: { color: '#3b82f6', textDecoration: 'none', fontWeight: 500 },
  badge: {
    display: 'inline-block', padding: '2px 10px', borderRadius: 12,
    color: '#fff', fontSize: 12, fontWeight: 600,
  },
  pagination: { display: 'flex', alignItems: 'center', gap: 16, marginTop: 16, justifyContent: 'center' },
  pageBtn: {
    padding: '6px 14px', border: '1px solid #d1d5db', borderRadius: 6,
    background: '#fff', cursor: 'pointer', fontSize: 13,
  },
  msg: { textAlign: 'center', color: '#64748b', padding: 40 },
}
