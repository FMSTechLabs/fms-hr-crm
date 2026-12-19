import { useAccess } from '../../auth/AccessContext'
import { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import LeadCallPanel from '../../components/voice/LeadCallPanel'
import { getLeads, createLead, updateLead, assignLead, getUsers, type LeadResponse, type LeadStatus, type UserResponse } from '../../api/tenantApi'
import { managesTenant } from '../../auth/roles'
import { Link, useNavigate } from 'react-router-dom'
import LeadImportPanel from '../../components/leads/LeadImportPanel'
import { apiError } from '../../api/accountApi'
import { bulkAssignLeads, exportLeads } from '../../api/leadToolsApi'

const STATUS_COLOR: Record<LeadStatus, string> = {
  NEW:         '#64748b',
  CONTACTED:   '#3b82f6',
  QUALIFIED:   '#8b5cf6',
  PROPOSAL:    '#f59e0b',
  NEGOTIATION: '#f97316',
  CLOSED_WON:  '#22c55e',
  CLOSED_LOST: '#ef4444',
}

const STATUSES: LeadStatus[] = ['NEW', 'CONTACTED', 'QUALIFIED', 'PROPOSAL', 'NEGOTIATION', 'CLOSED_WON', 'CLOSED_LOST']

export default function TenantLeadsPage() {
  const { user } = useAuth()
  const role = user?.role ?? 'TENANT_VIEWER'
  const { can } = useAccess()
  const canWrite = can('LEADS_CREATE') || can('LEADS_UPDATE')
  const isAdmin  = managesTenant(role)
  const canAssign = can('LEADS_ASSIGN')
  const canCampaign = can('AI_SETTINGS_MANAGE')
  const canSelect = canAssign || canCampaign
  const navigate = useNavigate()
  const canImport = can('LEADS_CREATE')
  const canExport = can('REPORTS_EXPORT')

  const [leads,     setLeads]     = useState<LeadResponse[]>([])
  const [users,     setUsers]     = useState<UserResponse[]>([])
  const [loading,   setLoading]   = useState(true)
  const [error,     setError]     = useState('')
  const [success,   setSuccess]   = useState('')
  const [showForm,  setShowForm]  = useState(false)
  const [editing,   setEditing]   = useState<LeadResponse | null>(null)
  const [filterStatus, setFilterStatus] = useState<LeadStatus | ''>('')
  const [search,    setSearch]    = useState('')
  const [callLead,  setCallLead]  = useState<LeadResponse | null>(null)
  const [showImport, setShowImport] = useState(false)
  const [selected,  setSelected]  = useState<Set<string>>(new Set())
  const [bulkAgent, setBulkAgent] = useState('')
  const [form,      setForm]      = useState({ firstName: '', lastName: '', email: '', phone: '', source: '', status: 'NEW' as LeadStatus, notes: '' })

  const load = () => {
    setLoading(true)
    getLeads(role)
      .then(setLeads)
      .catch(() => setError('Could not load leads.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])
  useEffect(() => { if (isAdmin || canAssign) getUsers().then(setUsers).catch(() => {}) }, [])
  const colleagues = users.filter((u) => u.authUserId && u.role !== 'VIEWER' && u.status !== 'DEACTIVATED')

  const flash = (message: string) => { setSuccess(message); setTimeout(() => setSuccess(''), 4000) }

  const toggle = (id: string) => setSelected((prev) => {
    const next = new Set(prev)
    if (next.has(id)) next.delete(id); else next.add(id)
    return next
  })

  const handleBulkAssign = async () => {
    if (!bulkAgent || selected.size === 0) return
    try {
      const n = await bulkAssignLeads([...selected], bulkAgent)
      flash(`${n} lead${n === 1 ? '' : 's'} assigned.`)
      setSelected(new Set())
      load()
    } catch (e) {
      setError(apiError(e, 'Could not assign the leads.'))
    }
  }

  const handleExport = () => exportLeads().catch((e) => setError(apiError(e, 'Could not export leads.')))

  // Leads store the agent's auth user id (the userId in their login token)
  const agentName = (id: string) => {
    if (id === user?.id) return 'You'
    const u = users.find((x) => x.authUserId === id)
    return u ? `${u.firstName} ${u.lastName}` : id.slice(0, 8)
  }

  const handleAssign = async (leadId: string, agentId: string) => {
    if (!agentId) return
    try {
      await assignLead(leadId, agentId)
      setSuccess('Lead assigned.')
      setTimeout(() => setSuccess(''), 3000)
      load()
    } catch {
      setError('Failed to assign lead.')
    }
  }

  const displayed = leads.filter((l) => {
    const matchStatus = !filterStatus || l.status === filterStatus
    const q = search.toLowerCase()
    const matchSearch = !q || `${l.firstName} ${l.lastName ?? ''} ${l.email ?? ''} ${l.phone ?? ''}`.toLowerCase().includes(q)
    return matchStatus && matchSearch
  })

  const resetForm = () => setForm({ firstName: '', lastName: '', email: '', phone: '', source: '', status: 'NEW', notes: '' })

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      if (editing) {
        await updateLead(editing.id, form)
        setSuccess('Lead updated.')
      } else {
        await createLead(form)
        setSuccess('Lead created.')
      }
      setTimeout(() => setSuccess(''), 3000)
      setShowForm(false)
      setEditing(null)
      resetForm()
      load()
    } catch {
      setError('Failed to save lead.')
    }
  }

  const startEdit = (l: LeadResponse) => {
    setEditing(l)
    setForm({ firstName: l.firstName, lastName: l.lastName ?? '', email: l.email ?? '', phone: l.phone ?? '', source: l.source ?? '', status: l.status, notes: l.notes ?? '' })
    setShowForm(true)
  }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Leads</h2>
        <div style={{ display: 'flex', gap: 8, alignItems: 'center' }}>
          <Link to="/tenant/leads/duplicates" style={{ ...s.actionBtn, padding: '8px 12px', textDecoration: 'none' }}>Duplicates</Link>
          {canExport && <button style={{ ...s.actionBtn, padding: '8px 12px' }} onClick={handleExport}>Export CSV</button>}
          {canImport && <button style={{ ...s.actionBtn, padding: '8px 12px' }} onClick={() => setShowImport(!showImport)}>Import CSV</button>}
          {canWrite && (
            <button style={s.primaryBtn} onClick={() => { setShowForm(!showForm); setEditing(null); resetForm() }}>
              {showForm ? 'Cancel' : '+ New Lead'}
            </button>
          )}
        </div>
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showImport && (
        <LeadImportPanel colleagues={canAssign ? colleagues.filter((u) => u.authUserId !== user?.id) : []}
                         onImported={(n) => { flash(`${n} lead${n === 1 ? '' : 's'} imported.`); load() }}
                         onClose={() => setShowImport(false)} />
      )}

      {canSelect && selected.size > 0 && (
        <div style={s.bulkBar}>
          <span>{selected.size} selected</span>
          {canAssign && (
            <>
              <select style={{ ...s.input, width: 220 }} value={bulkAgent} onChange={(e) => setBulkAgent(e.target.value)}>
                <option value="">Assign to…</option>
                {colleagues.map((u) => <option key={u.id} value={u.authUserId}>{u.authUserId === user?.id ? 'You' : `${u.firstName} ${u.lastName}`}</option>)}
              </select>
              <button style={s.primaryBtn} disabled={!bulkAgent} onClick={handleBulkAssign}>Assign</button>
            </>
          )}
          {canCampaign && (
            <button style={s.actionBtn} onClick={() => navigate('/tenant/voice/campaigns/new', { state: { leadIds: [...selected] } })}>
              AI campaign
            </button>
          )}
          <button style={s.actionBtn} onClick={() => setSelected(new Set())}>Clear</button>
        </div>
      )}

      {showForm && (
        <form style={s.form} onSubmit={handleSubmit}>
          <h3 style={s.formTitle}>{editing ? 'Edit Lead' : 'New Lead'}</h3>
          <div style={s.formGrid}>
            {[['firstName', 'First Name *'], ['lastName', 'Last Name'], ['email', 'Email'], ['phone', 'Phone'], ['source', 'Source']].map(([key, label]) => (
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
              <label style={s.label}>Status</label>
              <select style={s.input} value={form.status} onChange={(e) => setForm((f) => ({ ...f, status: e.target.value as LeadStatus }))}>
                {STATUSES.map((st) => <option key={st} value={st}>{st}</option>)}
              </select>
            </div>
          </div>
          <div style={{ marginTop: 12 }}>
            <label style={s.label}>Notes</label>
            <textarea style={{ ...s.input, height: 72, resize: 'vertical' }} value={form.notes} onChange={(e) => setForm((f) => ({ ...f, notes: e.target.value }))} />
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 14 }} type="submit">{editing ? 'Save Changes' : 'Create Lead'}</button>
        </form>
      )}

      {/* Filters */}
      <div style={s.toolbar}>
        <div style={s.chips}>
          <button style={{ ...s.chip, ...(filterStatus === '' ? s.chipActive : {}) }} onClick={() => setFilterStatus('')}>All</button>
          {STATUSES.map((st) => (
            <button key={st} style={{ ...s.chip, ...(filterStatus === st ? { background: STATUS_COLOR[st], color: '#fff', borderColor: STATUS_COLOR[st] } : {}) }} onClick={() => setFilterStatus(st)}>
              {st.replace('_', ' ')}
            </button>
          ))}
        </div>
        <input style={s.search} placeholder="Search leads…" value={search} onChange={(e) => setSearch(e.target.value)} />
      </div>

      {loading ? <p style={s.msg}>Loading…</p> : displayed.length === 0 ? (
        <div style={s.empty}>No leads found.</div>
      ) : (
        <table style={s.table}>
          <thead>
            <tr>{canSelect && (
              <th style={{ ...s.th, width: 32 }}>
                <input type="checkbox" aria-label="Select all shown leads"
                       checked={displayed.length > 0 && displayed.every((l) => selected.has(l.id))}
                       onChange={(e) => setSelected(e.target.checked ? new Set(displayed.map((l) => l.id)) : new Set())} />
              </th>
            )}{['Name', 'Contact', 'Source', 'Status', 'Agent', 'Created', ...(canWrite ? [''] : [])].map((h) => <th key={h} style={s.th}>{h}</th>)}</tr>
          </thead>
          <tbody>
            {displayed.map((l) => (
              <tr key={l.id}>
                {canSelect && (
                  <td style={s.td}>
                    <input type="checkbox" aria-label={`Select ${l.firstName}`} checked={selected.has(l.id)} onChange={() => toggle(l.id)} />
                  </td>
                )}
                <td style={s.td}>
                  <Link to={`/tenant/leads/${l.id}`} style={{ fontWeight: 600, color: '#1e293b' }}>{l.firstName} {l.lastName}</Link>
                </td>
                <td style={s.td}>
                  <div>{l.email}</div>
                  <div style={{ fontSize: 12, color: '#64748b' }}>{l.phone}</div>
                </td>
                <td style={s.td}>{l.source ?? '—'}</td>
                <td style={s.td}>
                  <span style={{ color: STATUS_COLOR[l.status], fontWeight: 600, fontSize: 12 }}>● {l.status}</span>
                </td>
                <td style={s.td}>
                  {canAssign ? (
                    <select style={{ ...s.actionBtn, padding: '4px 6px' }} value={l.assignedAgentId ?? ''}
                      onChange={(e) => handleAssign(l.id, e.target.value)}>
                      <option value="">Unassigned</option>
                      {colleagues.map((u) => (
                        <option key={u.id} value={u.authUserId}>{u.authUserId === user?.id ? 'You' : `${u.firstName} ${u.lastName}`}</option>
                      ))}
                    </select>
                  ) : (l.assignedAgentId ? agentName(l.assignedAgentId) : '—')}
                </td>
                <td style={s.td}>{new Date(l.createdAt).toLocaleDateString()}</td>
                {canWrite && (
                  <td style={s.td}>
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button style={s.actionBtn} onClick={() => startEdit(l)}>Edit</button>
                      <button style={s.callBtn} onClick={() => setCallLead(l)} title="Call this lead with the AI agent">📞 AI Call</button>
                    </div>
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {callLead && (
        <LeadCallPanel leadId={callLead.id} leadName={`${callLead.firstName} ${callLead.lastName ?? ''}`.trim()}
                       phone={callLead.phone} onClose={() => setCallLead(null)} />
      )}
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  toolbar:      { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, gap: 12, flexWrap: 'wrap' },
  chips:        { display: 'flex', gap: 6, flexWrap: 'wrap' },
  chip:         { padding: '5px 12px', borderRadius: 20, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', fontSize: 12, fontWeight: 500 },
  chipActive:   { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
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
  callBtn:      { padding: '4px 10px', background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', borderRadius: 4, fontSize: 12, cursor: 'pointer', whiteSpace: 'nowrap' },
  actionBtn:    { padding: '4px 10px', background: 'none', border: '1px solid #d1d5db', color: '#374151', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
  bulkBar:      { display: 'flex', gap: 10, alignItems: 'center', background: '#eff6ff', border: '1px solid #bfdbfe', borderRadius: 8, padding: '10px 14px', marginBottom: 14, fontSize: 13 },
}
