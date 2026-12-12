import { useEffect, useState } from 'react'
import { getTeams, createTeam, deleteTeam, getUsers, type TeamResponse, type UserResponse } from '../../../api/tenantApi'

export default function TeamsPage() {
  const [teams,    setTeams]    = useState<TeamResponse[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [showForm, setShowForm] = useState(false)
  const [form, setForm] = useState({ name: '', description: '', leadAgentId: '' })
  const [users, setUsers] = useState<UserResponse[]>([])

  const load = () => {
    setLoading(true)
    getTeams()
      .then(setTeams)
      .catch(() => setError('Could not load teams.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])
  useEffect(() => { getUsers().then(setUsers).catch(() => {}) }, [])

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createTeam({ name: form.name, description: form.description || undefined, leadAgentId: form.leadAgentId || undefined })
      setSuccess('Team created.')
      setTimeout(() => setSuccess(''), 3000)
      setShowForm(false)
      setForm({ name: '', description: '', leadAgentId: '' })
      load()
    } catch {
      setError('Failed to create team.')
    }
  }

  const handleDelete = async (t: TeamResponse) => {
    if (!confirm(`Delete team "${t.name}"?`)) return
    try {
      await deleteTeam(t.id)
      setSuccess('Team deleted.')
      setTimeout(() => setSuccess(''), 3000)
      load()
    } catch {
      setError('Failed to delete team.')
    }
  }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Teams</h2>
        <button style={s.primaryBtn} onClick={() => setShowForm(!showForm)}>
          {showForm ? 'Cancel' : '+ New Team'}
        </button>
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleCreate}>
          <h3 style={s.formTitle}>New Team</h3>
          <div style={s.formGrid}>
            <div>
              <label style={s.label}>Team Name *</label>
              <input style={s.input} required value={form.name} onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} placeholder="e.g. North Zone Team" />
            </div>
            <div>
              <label style={s.label}>Team Lead</label>
              <select style={s.input} value={form.leadAgentId} onChange={(e) => setForm((f) => ({ ...f, leadAgentId: e.target.value }))}>
                <option value="">— none —</option>
                {users.filter((u) => u.role !== 'VIEWER').map((u) => <option key={u.id} value={u.id}>{u.firstName} {u.lastName}</option>)}
              </select>
            </div>
            <div style={{ gridColumn: '1 / -1' }}>
              <label style={s.label}>Description</label>
              <input style={s.input} value={form.description} onChange={(e) => setForm((f) => ({ ...f, description: e.target.value }))} />
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 14 }} type="submit">Create Team</button>
        </form>
      )}

      {loading ? <p style={s.msg}>Loading…</p> : teams.length === 0 ? (
        <div style={s.empty}>No teams yet. Create one to organise agents.</div>
      ) : (
        <div style={s.grid}>
          {teams.map((t) => (
            <div key={t.id} style={s.card}>
              <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start' }}>
                <div>
                  <div style={{ fontWeight: 700, fontSize: 16, color: '#1e293b' }}>{t.name}</div>
                  {t.description && <div style={{ fontSize: 13, color: '#64748b', marginTop: 4 }}>{t.description}</div>}
                </div>
                <button style={s.deleteBtn} onClick={() => handleDelete(t)}>Remove</button>
              </div>
              <div style={{ marginTop: 12, fontSize: 12, color: '#94a3b8', display: 'flex', gap: 16 }}>
                <span>ID: #{t.id}</span>
                {t.leadAgentId && <span>Team Lead: {(() => { const u = users.find((x) => x.id === t.leadAgentId); return u ? `${u.firstName} ${u.lastName}` : '—' })()}</span>}
                <span>Created: {new Date(t.createdAt).toLocaleDateString()}</span>
              </div>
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
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700 },
  formGrid:     { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 14 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  grid:         { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(280px, 1fr))', gap: 16 },
  card:         { background: '#fff', borderRadius: 10, padding: '18px 20px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  deleteBtn:    { padding: '5px 10px', background: 'none', border: '1px solid #d1d5db', color: '#94a3b8', borderRadius: 4, fontSize: 12, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '48px', textAlign: 'center', color: '#64748b' },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
