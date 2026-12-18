import { useAuth } from '../../../context/AuthContext'
import { useAccess } from '../../../auth/AccessContext'
import { useEffect, useState } from 'react'
import { getUsers, createUser, updateUser, deleteUser, getTeams, resendInvitation, revokeInvitation, getCustomRoles, assignCustomRole, type CustomRole, type UserResponse, type TeamResponse, type TenantUserRole, type UserStatus } from '../../../api/tenantApi'

const ROLE_COLOR: Record<TenantUserRole, string> = {
  OWNER:   '#be185d',
  ADMIN:   '#7c3aed',
  MANAGER: '#0891b2',
  AGENT:   '#3b82f6',
  FINANCE: '#ca8a04',
  VIEWER:  '#64748b',
}

const STATUS_COLOR: Record<UserStatus, string> = {
  INVITED:   '#f59e0b',
  ACTIVE:    '#22c55e',
  DEACTIVATED: '#94a3b8',
  SUSPENDED: '#ef4444',
}

const ROLES: TenantUserRole[] = ['OWNER', 'ADMIN', 'MANAGER', 'AGENT', 'FINANCE', 'VIEWER']

const ROLE_LABEL: Record<TenantUserRole, string> = {
  OWNER: 'Owner', ADMIN: 'Admin', MANAGER: 'Sales manager', AGENT: 'Sales agent', FINANCE: 'Finance', VIEWER: 'Viewer',
}

export default function UsersPage() {
  const { user: me } = useAuth()
  const { can } = useAccess()
  // only an owner may make someone an owner, or change an owner
  const isOwner = me?.role === 'TENANT_OWNER'
  const assignable = ROLES.filter((r) => r !== 'OWNER' || isOwner)
  const [customRoles, setCustomRoles] = useState<CustomRole[]>([])
  const [users,    setUsers]    = useState<UserResponse[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [showForm, setShowForm] = useState(false)
  const [teams,    setTeams]    = useState<TeamResponse[]>([])
  const [form, setForm] = useState({ firstName: '', lastName: '', email: '', role: 'AGENT' as TenantUserRole, teamId: '' })

  const load = () => {
    setLoading(true)
    getUsers()
      .then(setUsers)
      .catch(() => setError('Could not load users.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])
  useEffect(() => { getTeams().then(setTeams).catch(() => {}) }, [])
  const managesRoles = can('ROLES_MANAGE')
  useEffect(() => { if (managesRoles) getCustomRoles().then(setCustomRoles).catch(() => {}) }, [managesRoles])
  // nobody changes their own role or status here
  const isMe = (u: UserResponse) => !!me && u.authUserId === me.id

  const changeRole = async (u: UserResponse, role: TenantUserRole) => {
    if (!confirm(`Make ${u.email} ${ROLE_LABEL[role]}? They are signed out and sign in again with the new role.`)) return
    try {
      await updateUser(u.id, { role })
      load()
    } catch (err: unknown) {
      setError(serverMessage(err) ?? 'Failed to change the role.')
    }
  }

  const changeCustomRole = async (u: UserResponse, customRoleId: string) => {
    try {
      await assignCustomRole(u.id, customRoleId || null)
      load()
    } catch (err: unknown) {
      setError(serverMessage(err) ?? 'Failed to change the role.')
    }
  }

  const teamName = (id: string) => teams.find((t) => t.id === id)?.name ?? '—'

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createUser({ ...form, teamId: form.teamId || undefined })
      setSuccess(`Invitation sent to ${form.email}. They choose their own password from the email.`)
      setTimeout(() => setSuccess(''), 5000)
      setShowForm(false)
      setForm({ firstName: '', lastName: '', email: '', role: 'AGENT', teamId: '' })
      load()
    } catch (err: unknown) {
      // e.g. the licence limit message from the server
      const msg = (err as { response?: { data?: { message?: string } } })?.response?.data?.message
      setError(msg ?? 'Failed to create user.')
    }
  }

  const serverMessage = (err: unknown) =>
    (err as { response?: { data?: { message?: string } } })?.response?.data?.message

  const setStatus = async (u: UserResponse, newStatus: UserStatus) => {
    if (newStatus === 'DEACTIVATED'
        && !confirm(`Deactivate ${u.email}? They can no longer sign in; their records stay and you can reactivate them later.`)) return
    try {
      await updateUser(u.id, { status: newStatus })
      load()
    } catch (err: unknown) {
      // e.g. the organisation's only active admin
      setError(serverMessage(err) ?? 'Failed to update user.')
    }
  }

  const handleResend = async (u: UserResponse) => {
    try {
      await resendInvitation(u.id)
      setSuccess(`A new invitation link was sent to ${u.email}.`)
      setTimeout(() => setSuccess(''), 4000)
    } catch (err: unknown) {
      setError(serverMessage(err) ?? 'Failed to resend the invitation.')
    }
  }

  const handleRevoke = async (u: UserResponse) => {
    if (!confirm(`Withdraw the invitation of ${u.email}?`)) return
    try {
      await revokeInvitation(u.id)
      setSuccess('Invitation withdrawn.')
      setTimeout(() => setSuccess(''), 3000)
      load()
    } catch (err: unknown) {
      setError(serverMessage(err) ?? 'Failed to withdraw the invitation.')
    }
  }

  const handleDelete = async (u: UserResponse) => {
    if (!confirm(`Delete ${u.email} for good? They can never sign in with this account again. `
        + 'Their records stay. To keep the option of bringing them back, deactivate them instead.')) return
    try {
      await deleteUser(u.id)
      setSuccess('User deleted.')
      setTimeout(() => setSuccess(''), 3000)
      load()
    } catch (err: unknown) {
      setError(serverMessage(err) ?? 'Failed to delete user.')
    }
  }

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Users</h2>
        {can('USERS_CREATE') && (
          <button style={s.primaryBtn} onClick={() => setShowForm(!showForm)}>
            {showForm ? 'Cancel' : '+ Invite User'}
          </button>
        )}
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleCreate}>
          <h3 style={s.formTitle}>Invite User</h3>
          <p style={s.hint}>We email them a link to choose their own password. The link works once and expires in 48 hours.</p>
          <div style={s.formGrid}>
            {[['firstName', 'First Name *', 'text'], ['lastName', 'Last Name *', 'text'], ['email', 'Email *', 'email']].map(([key, label, type]) => (
              <div key={key}>
                <label style={s.label}>{label}</label>
                <input
                  style={s.input}
                  required
                  value={(form as Record<string, string>)[key]}
                  onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
                  type={type}
                />
              </div>
            ))}
            <div>
              <label style={s.label}>Role</label>
              <select style={s.input} value={form.role} onChange={(e) => setForm((f) => ({ ...f, role: e.target.value as TenantUserRole }))}>
                {assignable.map((r) => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}
              </select>
            </div>
            <div>
              <label style={s.label}>Team (optional)</label>
              <select style={s.input} value={form.teamId} onChange={(e) => setForm((f) => ({ ...f, teamId: e.target.value }))}>
                <option value="">— none —</option>
                {teams.map((t) => <option key={t.id} value={t.id}>{t.name}</option>)}
              </select>
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 14 }} type="submit">Send Invitation</button>
        </form>
      )}

      {loading ? <p style={s.msg}>Loading…</p> : (
        <table style={s.table}>
          <thead>
            <tr>{['Name', 'Email', 'Role', 'Status', 'Team', 'Actions'].map((h) => <th key={h} style={s.th}>{h}</th>)}</tr>
          </thead>
          <tbody>
            {users.map((u) => (
              <tr key={u.id}>
                <td style={s.td}>
                  <div style={{ fontWeight: 600 }}>{u.firstName} {u.lastName}</div>
                  <div style={{ fontSize: 11, color: '#94a3b8' }}>#{u.id}</div>
                </td>
                <td style={s.td}>{u.email}</td>
                <td style={s.td}>
                  {can('USERS_UPDATE') && !isMe(u) && u.status !== 'INVITED' && (u.role !== 'OWNER' || isOwner) ? (
                    <select style={{ ...s.roleSelect, color: ROLE_COLOR[u.role], borderColor: ROLE_COLOR[u.role] }}
                            value={u.role} onChange={(e) => changeRole(u, e.target.value as TenantUserRole)}>
                      {assignable.map((r) => <option key={r} value={r}>{ROLE_LABEL[r]}</option>)}
                    </select>
                  ) : (
                    <span style={{ ...s.badge, color: ROLE_COLOR[u.role], borderColor: ROLE_COLOR[u.role] }}>{ROLE_LABEL[u.role]}</span>
                  )}
                  {!isMe(u) && customRoles.some((r) => r.baseRole === u.role) && (
                    <select style={{ ...s.roleSelect, marginTop: 6, display: 'block' }} value={u.customRoleId ?? ''}
                            onChange={(e) => changeCustomRole(u, e.target.value)}>
                      <option value="">Standard {ROLE_LABEL[u.role].toLowerCase()}</option>
                      {customRoles.filter((r) => r.baseRole === u.role).map((r) => (
                        <option key={r.id} value={r.id}>{r.name}</option>
                      ))}
                    </select>
                  )}
                </td>
                <td style={s.td}>
                  <span style={{ color: STATUS_COLOR[u.status], fontWeight: 600, fontSize: 12 }}>● {u.status}</span>
                </td>
                <td style={s.td}>{u.teamId ? teamName(u.teamId) : '—'}</td>
                <td style={s.td}>
                  {!can('USERS_UPDATE') || isMe(u) ? <span style={{ color: '#94a3b8' }}>{isMe(u) ? 'You' : '—'}</span> : u.status === 'INVITED' ? (
                    <div style={{ display: 'flex', gap: 6 }}>
                      <button style={s.activateBtn} onClick={() => handleResend(u)}>Resend</button>
                      <button style={s.deleteBtn} onClick={() => handleRevoke(u)}>Withdraw</button>
                    </div>
                  ) : (
                    <div style={{ display: 'flex', gap: 6 }}>
                      {u.status === 'ACTIVE' ? (
                        <>
                          <button style={s.suspendBtn} onClick={() => setStatus(u, 'SUSPENDED')}>Suspend</button>
                          <button style={s.suspendBtn} onClick={() => setStatus(u, 'DEACTIVATED')}>Deactivate</button>
                        </>
                      ) : (
                        <button style={s.activateBtn} onClick={() => setStatus(u, 'ACTIVE')}>Reactivate</button>
                      )}
                      {can('USERS_DELETE') && <button style={s.deleteBtn} onClick={() => handleDelete(u)}>Delete</button>}
                    </div>
                  )}
                </td>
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
  roleSelect:   { padding: '3px 6px', border: '1px solid #d1d5db', borderRadius: 4, fontSize: 12, fontWeight: 600, background: '#fff' },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 6px', fontSize: 16, fontWeight: 700 },
  hint:         { margin: '0 0 16px', fontSize: 12, color: '#64748b' },
  formGrid:     { display: 'grid', gridTemplateColumns: 'repeat(3, 1fr)', gap: 14 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  table:        { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:           { textAlign: 'left', padding: '10px 14px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:           { padding: '12px 14px', borderTop: '1px solid #f1f5f9', fontSize: 13, color: '#374151' },
  badge:        { display: 'inline-block', fontSize: 11, fontWeight: 700, padding: '2px 8px', borderRadius: 4, border: '1px solid', letterSpacing: 0.5 },
  suspendBtn:   { padding: '4px 10px', background: 'none', border: '1px solid #ef4444', color: '#ef4444', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  activateBtn:  { padding: '4px 10px', background: 'none', border: '1px solid #22c55e', color: '#22c55e', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  deleteBtn:    { padding: '4px 10px', background: 'none', border: '1px solid #d1d5db', color: '#94a3b8', borderRadius: 4, fontSize: 11, cursor: 'pointer' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  msg:          { textAlign: 'center', color: '#64748b', padding: 40 },
}
