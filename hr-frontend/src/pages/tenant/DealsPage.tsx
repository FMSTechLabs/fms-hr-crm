import { useAccess } from '../../auth/AccessContext'
import { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import {
  getDeals, createDeal, updateDeal, getClients, getProperties,
  type DealResponse, type DealStatus, type ClientResponse, type PropertyResponse,
} from '../../api/tenantApi'

const STATUS_COLOR: Record<DealStatus, string> = {
  OPEN:           '#3b82f6',
  UNDER_CONTRACT: '#f59e0b',
  CLOSED_WON:     '#22c55e',
  CLOSED_LOST:    '#ef4444',
}

const STATUSES: DealStatus[] = ['OPEN', 'UNDER_CONTRACT', 'CLOSED_WON', 'CLOSED_LOST']

export default function TenantDealsPage() {
  const { user } = useAuth()
  const role     = user?.role ?? 'TENANT_VIEWER'
  const { can } = useAccess()
  const canWrite = can('DEALS_MANAGE')

  const [deals,    setDeals]    = useState<DealResponse[]>([])
  const [clients,  setClients]  = useState<ClientResponse[]>([])
  const [properties, setProperties] = useState<PropertyResponse[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [showForm, setShowForm] = useState(false)
  const [filter,   setFilter]   = useState<DealStatus | ''>('')
  const [form, setForm] = useState({ propertyId: '', clientId: '', salePrice: '', commission: '' })

  const load = () => {
    setLoading(true)
    getDeals(role)
      .then(setDeals)
      .catch(() => setError('Could not load deals.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])
  useEffect(() => {
    getClients(role).then(setClients).catch(() => {})
    getProperties(role).then(setProperties).catch(() => {})
  }, [])

  const clientName   = (id: string) => { const c = clients.find((x) => x.id === id); return c ? `${c.firstName} ${c.lastName ?? ''}` : '—' }
  const propertyName = (id: string) => properties.find((x) => x.id === id)?.title ?? '—'

  const displayed = deals.filter((d) => !filter || d.status === filter)

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createDeal({
        propertyId: form.propertyId,
        clientId: form.clientId,
        salePrice: form.salePrice ? Number(form.salePrice) : undefined,
        commission: form.commission ? Number(form.commission) : undefined,
      })
      setSuccess('Deal created.')
      setTimeout(() => setSuccess(''), 3000)
      setShowForm(false)
      setForm({ propertyId: '', clientId: '', salePrice: '', commission: '' })
      load()
    } catch {
      setError('Failed to create deal.')
    }
  }

  const handleStatusChange = async (id: string, status: DealStatus) => {
    try {
      await updateDeal(id, { status })
      load()
    } catch {
      setError('Failed to update deal.')
    }
  }

  const totalValue = displayed.filter((d) => d.status === 'CLOSED_WON').reduce((sum, d) => sum + (d.salePrice ?? 0), 0)

  return (
    <div style={s.page}>
      <div style={s.header}>
        <div>
          <h2 style={s.heading}>Deals</h2>
          {totalValue > 0 && <p style={s.subtitle}>Closed Won: ₹{totalValue.toLocaleString()}</p>}
        </div>
        {canWrite && (
          <button style={s.primaryBtn} onClick={() => setShowForm(!showForm)}>
            {showForm ? 'Cancel' : '+ New Deal'}
          </button>
        )}
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleCreate}>
          <h3 style={s.formTitle}>New Deal</h3>
          <div style={s.formGrid}>
            <div>
              <label style={s.label}>Property *</label>
              <select style={s.input} required value={form.propertyId} onChange={(e) => setForm((f) => ({ ...f, propertyId: e.target.value }))}>
                <option value="">Select a property…</option>
                {properties.map((p) => <option key={p.id} value={p.id}>{p.title}{p.city ? ` · ${p.city}` : ''}</option>)}
              </select>
            </div>
            <div>
              <label style={s.label}>Client *</label>
              <select style={s.input} required value={form.clientId} onChange={(e) => setForm((f) => ({ ...f, clientId: e.target.value }))}>
                <option value="">Select a client…</option>
                {clients.map((c) => <option key={c.id} value={c.id}>{c.firstName} {c.lastName ?? ''}</option>)}
              </select>
            </div>
            {[['salePrice', 'Sale Price (₹)'], ['commission', 'Commission (₹)']].map(([key, label]) => (
              <div key={key}>
                <label style={s.label}>{label}</label>
                <input
                  style={s.input} type="number" min="0"
                  value={(form as Record<string, string>)[key]}
                  onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
                />
              </div>
            ))}
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 14 }} type="submit">Create Deal</button>
        </form>
      )}

      <div style={s.toolbar}>
        <div style={s.chips}>
          <button style={{ ...s.chip, ...(filter === '' ? s.chipActive : {}) }} onClick={() => setFilter('')}>All ({deals.length})</button>
          {STATUSES.map((st) => (
            <button key={st} style={{ ...s.chip, ...(filter === st ? { background: STATUS_COLOR[st], color: '#fff', borderColor: STATUS_COLOR[st] } : {}) }}
              onClick={() => setFilter(filter === st ? '' : st)}>
              {st.replace('_', ' ')} ({deals.filter((d) => d.status === st).length})
            </button>
          ))}
        </div>
      </div>

      {loading ? <p style={s.msg}>Loading…</p> : displayed.length === 0 ? (
        <div style={s.empty}>No deals found.</div>
      ) : (
        <table style={s.table}>
          <thead>
            <tr>{['Property', 'Client', 'Agent', 'Sale Price', 'Commission', 'Status', 'Closed', ...(canWrite ? ['Update'] : [])].map((h) => <th key={h} style={s.th}>{h}</th>)}</tr>
          </thead>
          <tbody>
            {displayed.map((d) => (
              <tr key={d.id}>
                <td style={s.td}>{propertyName(d.propertyId)}</td>
                <td style={s.td}>{clientName(d.clientId)}</td>
                <td style={s.td}>{d.agentId === user?.id ? 'You' : d.agentId?.slice(0, 8)}</td>
                <td style={s.td}>{d.salePrice ? `₹${d.salePrice.toLocaleString()}` : '—'}</td>
                <td style={s.td}>{d.commission ? `₹${d.commission.toLocaleString()}` : '—'}</td>
                <td style={s.td}>
                  <span style={{ color: STATUS_COLOR[d.status], fontWeight: 600, fontSize: 12 }}>● {d.status.replace('_', ' ')}</span>
                </td>
                <td style={s.td}>{d.closedAt ? new Date(d.closedAt).toLocaleDateString() : '—'}</td>
                {canWrite && (
                  <td style={s.td}>
                    {d.status === 'OPEN' && (
                      <div style={{ display: 'flex', gap: 4 }}>
                        <button style={s.contractBtn} onClick={() => handleStatusChange(d.id, 'UNDER_CONTRACT')}>Contract</button>
                        <button style={s.lostBtn} onClick={() => handleStatusChange(d.id, 'CLOSED_LOST')}>Lost</button>
                      </div>
                    )}
                    {d.status === 'UNDER_CONTRACT' && (
                      <div style={{ display: 'flex', gap: 4 }}>
                        <button style={s.wonBtn} onClick={() => handleStatusChange(d.id, 'CLOSED_WON')}>Won</button>
                        <button style={s.lostBtn} onClick={() => handleStatusChange(d.id, 'CLOSED_LOST')}>Lost</button>
                      </div>
                    )}
                  </td>
                )}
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
  subtitle:     { margin: '4px 0 0', fontSize: 13, color: '#22c55e', fontWeight: 600 },
  toolbar:      { marginBottom: 16 },
  chips:        { display: 'flex', gap: 6, flexWrap: 'wrap' },
  chip:         { padding: '5px 12px', borderRadius: 20, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', fontSize: 12, fontWeight: 500 },
  chipActive:   { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700 },
  formGrid:     { display: 'grid', gridTemplateColumns: 'repeat(4, 1fr)', gap: 14 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  table:        { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:           { textAlign: 'left', padding: '10px 14px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:           { padding: '12px 14px', borderTop: '1px solid #f1f5f9', fontSize: 13, color: '#374151' },
  wonBtn:       { padding: '4px 8px', background: 'none', border: '1px solid #22c55e', color: '#22c55e', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  lostBtn:      { padding: '4px 8px', background: 'none', border: '1px solid #ef4444', color: '#ef4444', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  contractBtn:  { padding: '4px 8px', background: 'none', border: '1px solid #f59e0b', color: '#f59e0b', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
