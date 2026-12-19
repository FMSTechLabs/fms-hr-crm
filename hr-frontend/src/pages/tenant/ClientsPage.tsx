import { Link } from 'react-router-dom'
import { useAccess } from '../../auth/AccessContext'
import { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import { getClients, createClient, getLeads, type ClientResponse, type LeadResponse } from '../../api/tenantApi'

export default function TenantClientsPage() {
  const { user } = useAuth()
  const role = user?.role ?? 'TENANT_VIEWER'
  const { can } = useAccess()
  const canWrite = can('CLIENTS_MANAGE')

  const [clients,  setClients]  = useState<ClientResponse[]>([])
  const [leads,    setLeads]    = useState<LeadResponse[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [showForm, setShowForm] = useState(false)
  const [search,   setSearch]   = useState('')
  const [form,     setForm]     = useState({ firstName: '', lastName: '', email: '', phone: '', leadId: '' })

  const load = () => {
    setLoading(true)
    getClients(role)
      .then(setClients)
      .catch(() => setError('Could not load clients.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])
  useEffect(() => { if (canWrite) getLeads(role).then(setLeads).catch(() => {}) }, [])

  const displayed = clients.filter((c) => {
    const q = search.toLowerCase()
    return !q || `${c.firstName} ${c.lastName ?? ''} ${c.email ?? ''} ${c.phone ?? ''}`.toLowerCase().includes(q)
  })

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createClient({ ...form, leadId: form.leadId || undefined })
      setSuccess('Client created.')
      setTimeout(() => setSuccess(''), 3000)
      setShowForm(false)
      setForm({ firstName: '', lastName: '', email: '', phone: '', leadId: '' })
      load()
    } catch {
      setError('Failed to create client.')
    }
  }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Clients</h2>
        {canWrite && (
          <button style={s.primaryBtn} onClick={() => setShowForm(!showForm)}>
            {showForm ? 'Cancel' : '+ New Client'}
          </button>
        )}
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleSubmit}>
          <h3 style={s.formTitle}>New Client</h3>
          <div style={s.formGrid}>
            {[['firstName', 'First Name *'], ['lastName', 'Last Name'], ['email', 'Email'], ['phone', 'Phone']].map(([key, label]) => (
              <div key={key}>
                <label style={s.label}>{label}</label>
                <input
                  style={s.input}
                  value={(form as Record<string, string>)[key]}
                  onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
                  required={key === 'firstName'}
                />
              </div>
            ))}
            <div>
              <label style={s.label}>Converted from lead (optional)</label>
              <select
                style={s.input}
                value={form.leadId}
                onChange={(e) => {
                  const lead = leads.find((l) => l.id === e.target.value)
                  setForm((f) => lead
                    ? { ...f, leadId: lead.id, firstName: f.firstName || lead.firstName, lastName: f.lastName || (lead.lastName ?? ''),
                        email: f.email || (lead.email ?? ''), phone: f.phone || (lead.phone ?? '') }
                    : { ...f, leadId: '' })
                }}
              >
                <option value="">— none —</option>
                {leads.map((l) => <option key={l.id} value={l.id}>{l.firstName} {l.lastName ?? ''}{l.phone ? ` · ${l.phone}` : ''}</option>)}
              </select>
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 14 }} type="submit">Create Client</button>
        </form>
      )}

      <div style={s.toolbar}>
        <span style={{ fontSize: 13, color: '#64748b' }}>{displayed.length} client{displayed.length !== 1 ? 's' : ''}</span>
        <input style={s.search} placeholder="Search clients…" value={search} onChange={(e) => setSearch(e.target.value)} />
      </div>

      {loading ? <p style={s.msg}>Loading…</p> : displayed.length === 0 ? (
        <div style={s.empty}>No clients found.</div>
      ) : (
        <table style={s.table}>
          <thead>
            <tr>{['Name', 'Email', 'Phone', 'Lead Ref', 'Agent', 'Added'].map((h) => <th key={h} style={s.th}>{h}</th>)}</tr>
          </thead>
          <tbody>
            {displayed.map((c) => (
              <tr key={c.id}>
                <td style={s.td}>
                  <Link to={`/tenant/clients/${c.id}`} style={{ fontWeight: 600, color: '#1e293b' }}>{c.firstName} {c.lastName}</Link>
                  <div style={{ fontSize: 11, color: '#94a3b8' }}>#{c.id}</div>
                </td>
                <td style={s.td}>{c.email ?? '—'}</td>
                <td style={s.td}>{c.phone ?? '—'}</td>
                <td style={s.td}>{c.leadId ? (() => { const l = leads.find((x) => x.id === c.leadId); return l ? `${l.firstName} ${l.lastName ?? ''}` : 'Linked' })() : '—'}</td>
                <td style={s.td}>{c.assignedAgentId ? `#${c.assignedAgentId}` : '—'}</td>
                <td style={s.td}>{new Date(c.createdAt).toLocaleDateString()}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  toolbar:      { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 14 },
  search:       { padding: '8px 14px', border: '1px solid #d1d5db', borderRadius: 8, fontSize: 13, width: 200 },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700, color: '#1e293b' },
  formGrid:     { display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 14 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  table:        { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:           { textAlign: 'left', padding: '10px 14px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:           { padding: '12px 14px', borderTop: '1px solid #f1f5f9', fontSize: 13, color: '#374151' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
