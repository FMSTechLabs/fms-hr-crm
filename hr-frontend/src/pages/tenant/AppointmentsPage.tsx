import AppointmentCalendar from '../../components/appointments/AppointmentCalendar'
import { useAccess } from '../../auth/AccessContext'
import { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import {
  getAppointments, createAppointment, updateAppointmentStatus, getClients, getProperties,
  type AppointmentResponse, type AppointmentStatus, type ClientResponse, type PropertyResponse,
} from '../../api/tenantApi'

const STATUS_COLOR: Record<AppointmentStatus, string> = {
  SCHEDULED:  '#3b82f6',
  COMPLETED:  '#22c55e',
  CANCELLED:  '#ef4444',
  NO_SHOW:    '#f59e0b',
}

const STATUSES: AppointmentStatus[] = ['SCHEDULED', 'COMPLETED', 'CANCELLED', 'NO_SHOW']

export default function TenantAppointmentsPage() {
  const { user } = useAuth()
  const role     = user?.role ?? 'TENANT_VIEWER'
  const { can } = useAccess()
  const canWrite = can('APPOINTMENTS_MANAGE')

  const [appointments, setAppointments] = useState<AppointmentResponse[]>([])
  const [clients,      setClients]      = useState<ClientResponse[]>([])
  const [properties,   setProperties]   = useState<PropertyResponse[]>([])
  const [loading,      setLoading]      = useState(true)
  const [error,        setError]        = useState('')
  const [success,      setSuccess]      = useState('')
  const [showForm,     setShowForm]     = useState(false)
  const [filter,       setFilter]       = useState<AppointmentStatus | ''>('')
  const [view,         setView]         = useState<'list' | 'calendar'>('list')
  const [form, setForm] = useState({ clientId: '', propertyId: '', scheduledAt: '', notes: '' })

  const load = () => {
    setLoading(true)
    getAppointments(role)
      .then(setAppointments)
      .catch(() => setError('Could not load appointments.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])
  useEffect(() => {
    getClients(role).then(setClients).catch(() => {})
    getProperties(role).then(setProperties).catch(() => {})
  }, [])

  const clientName   = (id: string) => { const c = clients.find((x) => x.id === id); return c ? `${c.firstName} ${c.lastName ?? ''}` : '—' }
  const propertyName = (id: string) => properties.find((x) => x.id === id)?.title ?? '—'

  const displayed = appointments.filter((a) => !filter || a.status === filter)

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createAppointment({
        clientId: form.clientId,
        propertyId: form.propertyId || undefined,
        scheduledAt: form.scheduledAt,
        notes: form.notes || undefined,
      })
      setSuccess('Appointment scheduled.')
      setTimeout(() => setSuccess(''), 3000)
      setShowForm(false)
      setForm({ clientId: '', propertyId: '', scheduledAt: '', notes: '' })
      load()
    } catch {
      setError('Failed to create appointment.')
    }
  }

  const handleStatus = async (id: string, status: AppointmentStatus) => {
    try {
      await updateAppointmentStatus(id, status)
      load()
    } catch {
      setError('Failed to update status.')
    }
  }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Appointments</h2>
        <div style={{ display: 'flex', gap: 8 }}>
          <div style={{ display: 'flex', border: '1px solid #d1d5db', borderRadius: 6, overflow: 'hidden' }}>
            {(['list', 'calendar'] as const).map((v) => (
              <button key={v} onClick={() => setView(v)}
                      style={{ padding: '7px 12px', border: 'none', cursor: 'pointer', fontSize: 13, background: view === v ? '#3b82f6' : '#fff', color: view === v ? '#fff' : '#334155' }}>
                {v === 'list' ? 'List' : 'Calendar'}
              </button>
            ))}
          </div>
        {canWrite && (
          <button style={s.primaryBtn} onClick={() => setShowForm(!showForm)}>
            {showForm ? 'Cancel' : '+ Schedule'}
          </button>
        )}
        </div>
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleSubmit}>
          <h3 style={s.formTitle}>Schedule Appointment</h3>
          <div style={s.formGrid}>
            <div>
              <label style={s.label}>Client *</label>
              <select style={s.input} required value={form.clientId} onChange={(e) => setForm((f) => ({ ...f, clientId: e.target.value }))}>
                <option value="">Select a client…</option>
                {clients.map((c) => <option key={c.id} value={c.id}>{c.firstName} {c.lastName ?? ''}</option>)}
              </select>
            </div>
            <div>
              <label style={s.label}>Property (optional)</label>
              <select style={s.input} value={form.propertyId} onChange={(e) => setForm((f) => ({ ...f, propertyId: e.target.value }))}>
                <option value="">— none —</option>
                {properties.map((p) => <option key={p.id} value={p.id}>{p.title}{p.city ? ` · ${p.city}` : ''}</option>)}
              </select>
            </div>
            <div>
              <label style={s.label}>Date & Time *</label>
              <input style={s.input} type="datetime-local" required value={form.scheduledAt} onChange={(e) => setForm((f) => ({ ...f, scheduledAt: e.target.value }))} />
            </div>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={s.label}>Notes</label>
              <textarea style={{ ...s.input, height: 60, resize: 'vertical' }} value={form.notes} onChange={(e) => setForm((f) => ({ ...f, notes: e.target.value }))} />
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 12 }} type="submit">Schedule</button>
        </form>
      )}

      <div style={s.toolbar}>
        <div style={s.chips}>
          <button style={{ ...s.chip, ...(filter === '' ? s.chipActive : {}) }} onClick={() => setFilter('')}>All</button>
          {STATUSES.map((st) => (
            <button key={st} style={{ ...s.chip, ...(filter === st ? { background: STATUS_COLOR[st], color: '#fff', borderColor: STATUS_COLOR[st] } : {}) }}
              onClick={() => setFilter(st)}>
              {st}
            </button>
          ))}
        </div>
      </div>

      {view === 'calendar' && !loading ? (
        <AppointmentCalendar appointments={displayed} colors={STATUS_COLOR} label={(a) => clientName(a.clientId)} />
      ) : loading ? <p style={s.msg}>Loading…</p> : displayed.length === 0 ? (
        <div style={s.empty}>No appointments found.</div>
      ) : (
        <table style={s.table}>
          <thead>
            <tr>{['Scheduled', 'Client', 'Property', 'Agent', 'Status', ...(canWrite ? ['Actions'] : [])].map((h) => <th key={h} style={s.th}>{h}</th>)}</tr>
          </thead>
          <tbody>
            {displayed.map((a) => (
              <tr key={a.id}>
                <td style={s.td}>
                  <div style={{ fontWeight: 600 }}>{new Date(a.scheduledAt).toLocaleDateString()}</div>
                  <div style={{ fontSize: 12, color: '#64748b' }}>{new Date(a.scheduledAt).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' })}</div>
                </td>
                <td style={s.td}>{clientName(a.clientId)}</td>
                <td style={s.td}>{a.propertyId ? propertyName(a.propertyId) : '—'}</td>
                <td style={s.td}>{a.agentId === user?.id ? 'You' : a.agentId?.slice(0, 8)}</td>
                <td style={s.td}>
                  <span style={{ color: STATUS_COLOR[a.status], fontWeight: 600, fontSize: 12 }}>● {a.status}</span>
                </td>
                {canWrite && (
                  <td style={s.td}>
                    <div style={{ display: 'flex', gap: 6 }}>
                      {a.status === 'SCHEDULED' && (
                        <>
                          <button style={s.completeBtn} onClick={() => handleStatus(a.id, 'COMPLETED')}>Complete</button>
                          <button style={s.cancelBtn} onClick={() => handleStatus(a.id, 'CANCELLED')}>Cancel</button>
                          <button style={s.noShowBtn} onClick={() => handleStatus(a.id, 'NO_SHOW')}>No Show</button>
                        </>
                      )}
                    </div>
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
  toolbar:      { marginBottom: 16 },
  chips:        { display: 'flex', gap: 6 },
  chip:         { padding: '5px 12px', borderRadius: 20, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', fontSize: 12, fontWeight: 500 },
  chipActive:   { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700 },
  formGrid:     { display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 12 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  table:        { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:           { textAlign: 'left', padding: '10px 14px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:           { padding: '12px 14px', borderTop: '1px solid #f1f5f9', fontSize: 13, color: '#374151' },
  completeBtn:  { padding: '4px 8px', background: 'none', border: '1px solid #22c55e', color: '#22c55e', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  cancelBtn:    { padding: '4px 8px', background: 'none', border: '1px solid #ef4444', color: '#ef4444', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  noShowBtn:    { padding: '4px 8px', background: 'none', border: '1px solid #f59e0b', color: '#f59e0b', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
