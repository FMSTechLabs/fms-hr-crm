import { useEffect, useMemo, useState } from 'react'
import {
  createCustomRole, deleteCustomRole, getCustomRoles, getRoleCatalogue, updateCustomRole,
  type CustomRole, type DataScope, type RoleCatalogue, type TenantUserRole,
} from '../../../api/tenantApi'

const ROLE_LABEL: Record<TenantUserRole, string> = {
  OWNER: 'Owner', ADMIN: 'Admin', MANAGER: 'Sales manager', AGENT: 'Sales agent', FINANCE: 'Finance', VIEWER: 'Viewer',
}

const SCOPE_LABEL: Record<DataScope, string> = {
  ALL: 'All records', TEAM: "Their team's records", OWN: 'Only their own records',
}
const SCOPES: DataScope[] = ['ALL', 'TEAM', 'OWN']

/** "LEADS_VIEW" → group "Leads", action "View". */
const group = (p: string) => p.slice(0, p.lastIndexOf('_'))
const action = (p: string) => p.slice(p.lastIndexOf('_') + 1).toLowerCase()
const words = (w: string) => (w.charAt(0) + w.slice(1).toLowerCase().replace(/_/g, ' ')).replace(/^Ai /, 'AI ')

const errorOf = (err: unknown, fallback: string) =>
  (err as { response?: { data?: { error?: string } } })?.response?.data?.error ?? fallback

interface Draft { id: string | null; name: string; description: string; baseRole: TenantUserRole; permissions: string[]; dataScope: DataScope }

/** Built-in roles, and the tenant's own roles that narrow one of them. Assign a role from the Users page. */
export default function RolesPage() {
  const [catalogue, setCatalogue] = useState<RoleCatalogue | null>(null)
  const [roles,     setRoles]     = useState<CustomRole[]>([])
  const [draft,     setDraft]     = useState<Draft | null>(null)
  const [error,     setError]     = useState('')
  const [notice,    setNotice]    = useState('')

  const load = () => {
    getRoleCatalogue().then(setCatalogue).catch(() => setError('Could not load the permission list.'))
    getCustomRoles().then(setRoles).catch(() => setError('Could not load the roles.'))
  }
  useEffect(load, [])

  const builtIn = (role: TenantUserRole) => catalogue?.roles.find((r) => r.role === role)
  const allowed = useMemo(() => (draft ? builtIn(draft.baseRole)?.permissions ?? [] : []),
    // eslint-disable-next-line react-hooks/exhaustive-deps
    [draft?.baseRole, catalogue])
  const narrowestFor = (role: TenantUserRole) => SCOPES.indexOf(builtIn(role)?.dataScope ?? 'ALL')

  const startNew = () => setDraft({ id: null, name: '', description: '', baseRole: 'AGENT',
    permissions: builtIn('AGENT')?.permissions ?? [], dataScope: builtIn('AGENT')?.dataScope ?? 'OWN' })

  const edit = (r: CustomRole) => setDraft({ id: r.id, name: r.name, description: r.description ?? '',
    baseRole: r.baseRole, permissions: r.permissions, dataScope: r.dataScope })

  const setBase = (baseRole: TenantUserRole) => setDraft((d) => d && ({
    ...d, baseRole, permissions: builtIn(baseRole)?.permissions ?? [], dataScope: builtIn(baseRole)?.dataScope ?? 'ALL',
  }))

  const toggle = (p: string) => setDraft((d) => d && ({
    ...d, permissions: d.permissions.includes(p) ? d.permissions.filter((x) => x !== p) : [...d.permissions, p],
  }))

  const save = async (e: React.FormEvent) => {
    e.preventDefault()
    if (!draft) return
    setError('')
    const request = { name: draft.name, description: draft.description || undefined, baseRole: draft.baseRole,
      permissions: draft.permissions, dataScope: draft.dataScope }
    try {
      if (draft.id) await updateCustomRole(draft.id, request)
      else await createCustomRole(request)
      setNotice(draft.id ? 'Role saved. People with it get the change within a minute.' : 'Role created. Assign it from the Users page.')
      setDraft(null)
      load()
    } catch (err) {
      setError(errorOf(err, 'Could not save the role.'))
    }
  }

  const remove = async (r: CustomRole) => {
    if (!confirm(`Delete the role "${r.name}"?`)) return
    try {
      await deleteCustomRole(r.id)
      setNotice('Role deleted.')
      load()
    } catch (err) {
      setError(errorOf(err, 'Could not delete the role.'))
    }
  }

  // permissions of the base role, grouped by area for the checkboxes
  const groups = allowed.reduce<Record<string, string[]>>((acc, p) => {
    (acc[group(p)] ??= []).push(p)
    return acc
  }, {})

  return (
    <div style={s.page}>
      <div style={s.header}>
        <h2 style={s.heading}>Roles</h2>
        {!draft && <button style={s.primaryBtn} onClick={startNew}>+ New role</button>}
      </div>
      <p style={s.hint}>
        A custom role starts from a built-in role and can only take permissions away or narrow which records people see.
      </p>
      {notice && <div style={s.successBanner}>{notice}</div>}
      {error  && <div style={s.errorBanner}>{error}</div>}

      {draft && (
        <form onSubmit={save} style={s.form}>
          <h3 style={s.formTitle}>{draft.id ? `Edit ${draft.name}` : 'New role'}</h3>
          <div style={s.formGrid}>
            <div>
              <label style={s.label}>Name</label>
              <input style={s.input} required maxLength={100} value={draft.name}
                     onChange={(e) => setDraft({ ...draft, name: e.target.value })} />
            </div>
            <div>
              <label style={s.label}>Based on</label>
              <select style={s.input} value={draft.baseRole} onChange={(e) => setBase(e.target.value as TenantUserRole)}>
                {(Object.keys(ROLE_LABEL) as TenantUserRole[]).filter((r) => r !== 'OWNER').map((r) => (
                  <option key={r} value={r}>{ROLE_LABEL[r]}</option>
                ))}
              </select>
            </div>
            <div>
              <label style={s.label}>Description</label>
              <input style={s.input} maxLength={500} value={draft.description}
                     onChange={(e) => setDraft({ ...draft, description: e.target.value })} />
            </div>
            <div>
              <label style={s.label}>Records they see</label>
              <select style={s.input} value={draft.dataScope}
                      onChange={(e) => setDraft({ ...draft, dataScope: e.target.value as DataScope })}>
                {SCOPES.filter((x) => SCOPES.indexOf(x) >= narrowestFor(draft.baseRole)).map((x) => (
                  <option key={x} value={x}>{SCOPE_LABEL[x]}</option>
                ))}
              </select>
            </div>
          </div>
          <div style={s.permGrid}>
            {Object.entries(groups).map(([area, perms]) => (
              <div key={area} style={s.permGroup}>
                <div style={s.permArea}>{words(area)}</div>
                {perms.map((p) => (
                  <label key={p} style={s.check}>
                    <input type="checkbox" checked={draft.permissions.includes(p)} onChange={() => toggle(p)} />
                    {action(p)}
                  </label>
                ))}
              </div>
            ))}
          </div>
          <div style={{ display: 'flex', gap: 10, marginTop: 16 }}>
            <button type="submit" style={s.primaryBtn}>Save</button>
            <button type="button" style={s.secondaryBtn} onClick={() => setDraft(null)}>Cancel</button>
          </div>
        </form>
      )}

      <h3 style={s.sectionTitle}>Your roles</h3>
      {roles.length === 0 && <div style={s.empty}>No custom roles yet.</div>}
      <div style={s.grid}>
        {roles.map((r) => (
          <div key={r.id} style={s.card}>
            <div style={s.cardTitle}>{r.name}</div>
            <div style={s.muted}>Based on {ROLE_LABEL[r.baseRole]} · {SCOPE_LABEL[r.dataScope]}</div>
            {r.description && <div style={s.desc}>{r.description}</div>}
            <div style={s.muted}>{r.permissions.length} permissions</div>
            <div style={{ display: 'flex', gap: 8, marginTop: 10 }}>
              <button style={s.secondaryBtn} onClick={() => edit(r)}>Edit</button>
              <button style={s.deleteBtn} onClick={() => remove(r)}>Delete</button>
            </div>
          </div>
        ))}
      </div>

      <h3 style={s.sectionTitle}>Built-in roles</h3>
      <div style={s.grid}>
        {catalogue?.roles.map((r) => (
          <div key={r.role} style={s.card}>
            <div style={s.cardTitle}>{ROLE_LABEL[r.role]}</div>
            <div style={s.muted}>{SCOPE_LABEL[r.dataScope]} · {r.permissions.length} permissions</div>
          </div>
        ))}
      </div>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px' },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 },
  heading:      { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  hint:         { margin: '0 0 20px', fontSize: 13, color: '#64748b' },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700 },
  formGrid:     { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 14 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box' },
  permGrid:     { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(170px, 1fr))', gap: 12, marginTop: 18 },
  permGroup:    { border: '1px solid #e2e8f0', borderRadius: 8, padding: '10px 12px' },
  permArea:     { fontSize: 12, fontWeight: 700, color: '#334155', marginBottom: 6 },
  check:        { display: 'flex', gap: 6, alignItems: 'center', fontSize: 13, color: '#334155', padding: '2px 0' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  secondaryBtn: { padding: '6px 12px', background: '#fff', border: '1px solid #d1d5db', color: '#334155', borderRadius: 6, fontSize: 12, cursor: 'pointer' },
  deleteBtn:    { padding: '6px 12px', background: 'none', border: '1px solid #fca5a5', color: '#b91c1c', borderRadius: 6, fontSize: 12, cursor: 'pointer' },
  sectionTitle: { margin: '24px 0 12px', fontSize: 15, fontWeight: 700, color: '#334155' },
  grid:         { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: 16 },
  card:         { background: '#fff', borderRadius: 10, padding: '16px 18px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  cardTitle:    { fontWeight: 700, color: '#1e293b', marginBottom: 4 },
  desc:         { fontSize: 13, color: '#334155', margin: '6px 0' },
  muted:        { fontSize: 12, color: '#64748b' },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '24px', textAlign: 'center', color: '#64748b', fontSize: 13 },
}
