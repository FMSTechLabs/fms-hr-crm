import { Link } from 'react-router-dom'
import { useAccess } from '../../auth/AccessContext'
import { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import {
  getProperties, createProperty, updateProperty,
  type PropertyResponse, type PropertyCategory, type PropertyStatus,
} from '../../api/tenantApi'

const STATUS_COLOR: Record<PropertyStatus, string> = {
  AVAILABLE:   '#22c55e',
  SOLD:        '#64748b',
  RENTED:      '#3b82f6',
  UNDER_OFFER: '#f59e0b',
  OFF_MARKET:  '#94a3b8',
}

const CATEGORIES: PropertyCategory[] = ['RESIDENTIAL', 'COMMERCIAL', 'LAND', 'INDUSTRIAL']
const STATUSES: PropertyStatus[]     = ['AVAILABLE', 'SOLD', 'RENTED', 'UNDER_OFFER', 'OFF_MARKET']

export default function TenantPropertiesPage() {
  const { user } = useAuth()
  const role     = user?.role ?? 'TENANT_VIEWER'
  const { can } = useAccess()
  const canWrite = can('PROPERTIES_MANAGE')

  const [properties, setProperties] = useState<PropertyResponse[]>([])
  const [loading,    setLoading]    = useState(true)
  const [error,      setError]      = useState('')
  const [success,    setSuccess]    = useState('')
  const [showForm,   setShowForm]   = useState(false)
  const [editing,    setEditing]    = useState<PropertyResponse | null>(null)
  const [catFilter,  setCatFilter]  = useState<PropertyCategory | ''>('')
  const [statFilter, setStatFilter] = useState<PropertyStatus | ''>('')
  const [search,     setSearch]     = useState('')
  const [form, setForm] = useState({
    title: '', description: '', category: 'RESIDENTIAL' as PropertyCategory, price: '',
    address: '', city: '', bedrooms: '', bathrooms: '', areaSqFt: '',
  })

  const load = () => {
    setLoading(true)
    getProperties(role)
      .then(setProperties)
      .catch(() => setError('Could not load properties.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])

  const displayed = properties.filter((p) => {
    const matchCat  = !catFilter  || p.category === catFilter
    const matchStat = !statFilter || p.status   === statFilter
    const q = search.toLowerCase()
    const matchSearch = !q || `${p.title} ${p.address ?? ''} ${p.city ?? ''}`.toLowerCase().includes(q)
    return matchCat && matchStat && matchSearch
  })

  const resetForm = () => setForm({ title: '', description: '', category: 'RESIDENTIAL', price: '', address: '', city: '', bedrooms: '', bathrooms: '', areaSqFt: '' })

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    const payload = {
      title: form.title,
      description: form.description || undefined,
      category: form.category,
      price: form.price ? Number(form.price) : undefined,
      address: form.address || undefined,
      city: form.city || undefined,
      bedrooms: form.bedrooms ? Number(form.bedrooms) : undefined,
      bathrooms: form.bathrooms ? Number(form.bathrooms) : undefined,
      areaSqFt: form.areaSqFt ? Number(form.areaSqFt) : undefined,
    }
    try {
      if (editing) {
        await updateProperty(editing.id, payload)
        setSuccess('Property updated.')
      } else {
        await createProperty(payload)
        setSuccess('Property created.')
      }
      setTimeout(() => setSuccess(''), 3000)
      setShowForm(false)
      setEditing(null)
      resetForm()
      load()
    } catch {
      setError('Failed to save property.')
    }
  }

  const startEdit = (p: PropertyResponse) => {
    setEditing(p)
    setForm({
      title: p.title, description: p.description ?? '', category: p.category,
      price: p.price?.toString() ?? '', address: p.address ?? '', city: p.city ?? '',
      bedrooms: p.bedrooms?.toString() ?? '', bathrooms: p.bathrooms?.toString() ?? '',
      areaSqFt: p.areaSqFt?.toString() ?? '',
    })
    setShowForm(true)
  }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Properties</h2>
        {canWrite && (
          <button style={s.primaryBtn} onClick={() => { setShowForm(!showForm); setEditing(null); resetForm() }}>
            {showForm ? 'Cancel' : '+ New Property'}
          </button>
        )}
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleSubmit}>
          <h3 style={s.formTitle}>{editing ? 'Edit Property' : 'New Property'}</h3>
          <div style={s.formGrid}>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={s.label}>Title *</label>
              <input style={s.input} required value={form.title} onChange={(e) => setForm((f) => ({ ...f, title: e.target.value }))} placeholder="e.g. 3BHK Villa in Whitefield" />
            </div>
            <div>
              <label style={s.label}>Category</label>
              <select style={s.input} value={form.category} onChange={(e) => setForm((f) => ({ ...f, category: e.target.value as PropertyCategory }))}>
                {CATEGORIES.map((c) => <option key={c} value={c}>{c}</option>)}
              </select>
            </div>
            <div>
              <label style={s.label}>Price (₹)</label>
              <input style={s.input} type="number" value={form.price} onChange={(e) => setForm((f) => ({ ...f, price: e.target.value }))} />
            </div>
            <div>
              <label style={s.label}>City</label>
              <input style={s.input} value={form.city} onChange={(e) => setForm((f) => ({ ...f, city: e.target.value }))} />
            </div>
            <div>
              <label style={s.label}>Bedrooms</label>
              <input style={s.input} type="number" value={form.bedrooms} onChange={(e) => setForm((f) => ({ ...f, bedrooms: e.target.value }))} />
            </div>
            <div>
              <label style={s.label}>Bathrooms</label>
              <input style={s.input} type="number" value={form.bathrooms} onChange={(e) => setForm((f) => ({ ...f, bathrooms: e.target.value }))} />
            </div>
            <div>
              <label style={s.label}>Area (sq ft)</label>
              <input style={s.input} type="number" value={form.areaSqFt} onChange={(e) => setForm((f) => ({ ...f, areaSqFt: e.target.value }))} />
            </div>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={s.label}>Address</label>
              <input style={s.input} value={form.address} onChange={(e) => setForm((f) => ({ ...f, address: e.target.value }))} />
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 14 }} type="submit">{editing ? 'Save Changes' : 'Create Property'}</button>
        </form>
      )}

      <div style={s.toolbar}>
        <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap' }}>
          {CATEGORIES.map((c) => (
            <button key={c} style={{ ...s.chip, ...(catFilter === c ? s.chipActive : {}) }} onClick={() => setCatFilter(catFilter === c ? '' : c)}>
              {c}
            </button>
          ))}
          <span style={{ borderLeft: '1px solid #e2e8f0', margin: '0 4px' }} />
          {STATUSES.map((st) => (
            <button key={st} style={{ ...s.chip, ...(statFilter === st ? { background: STATUS_COLOR[st], color: '#fff', borderColor: STATUS_COLOR[st] } : {}) }}
              onClick={() => setStatFilter(statFilter === st ? '' : st)}>
              {st.replace('_', ' ')}
            </button>
          ))}
        </div>
        <input style={s.search} placeholder="Search properties…" value={search} onChange={(e) => setSearch(e.target.value)} />
      </div>

      {loading ? <p style={s.msg}>Loading…</p> : displayed.length === 0 ? (
        <div style={s.empty}>No properties found.</div>
      ) : (
        <div style={s.grid}>
          {displayed.map((p) => (
            <div key={p.id} style={s.card}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 8 }}>
                <span style={{ fontSize: 12, fontWeight: 700, color: '#64748b', textTransform: 'uppercase' }}>{p.category}</span>
                <span style={{ fontSize: 12, fontWeight: 600, color: STATUS_COLOR[p.status] }}>● {p.status}</span>
              </div>
              <Link to={`/tenant/properties/${p.id}`} style={{ display: 'block', fontWeight: 700, fontSize: 15, color: '#1e293b', marginBottom: 4 }}>{p.title}</Link>
              {p.city && <div style={{ fontSize: 13, color: '#64748b' }}>{p.city}</div>}
              {p.price && <div style={{ fontSize: 16, fontWeight: 700, color: '#3b82f6', marginTop: 8 }}>₹{p.price.toLocaleString()}</div>}
              <div style={{ fontSize: 12, color: '#94a3b8', marginTop: 6, display: 'flex', gap: 12 }}>
                {p.bedrooms  && <span>{p.bedrooms} bed</span>}
                {p.bathrooms && <span>{p.bathrooms} bath</span>}
                {p.areaSqFt  && <span>{p.areaSqFt} sq ft</span>}
              </div>
              {canWrite && (
                <button style={{ ...s.actionBtn, marginTop: 12 }} onClick={() => startEdit(p)}>Edit</button>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  toolbar:      { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', marginBottom: 20, gap: 12, flexWrap: 'wrap' },
  chip:         { padding: '5px 11px', borderRadius: 20, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', fontSize: 12, fontWeight: 500 },
  chipActive:   { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
  search:       { padding: '8px 14px', border: '1px solid #d1d5db', borderRadius: 8, fontSize: 13, width: 200 },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700 },
  formGrid:     { display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 12 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  grid:         { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: 16 },
  card:         { background: '#fff', borderRadius: 10, padding: '18px 20px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  actionBtn:    { padding: '5px 12px', background: 'none', border: '1px solid #d1d5db', color: '#374151', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
