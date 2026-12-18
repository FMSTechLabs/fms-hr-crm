import { useEffect, useState } from 'react'
import { useAuth } from '../../context/AuthContext'
import {
  getTenants, createTenant, suspendTenant, activateTenant, deactivateTenant, deleteTenant, getPlatformStats,
  type TenantResponse, type TenantStatus, type TenantPlan, type CreateTenantRequest, type PlatformStats,
} from '../../api/platformApi'

const STATUS_COLOR: Record<string, string> = {
  ACTIVE:    '#22c55e',
  SUSPENDED: '#ef4444',
  TRIAL:     '#f59e0b',
  INACTIVE:  '#94a3b8',
  PROVISIONING:        '#3b82f6',
  PROVISIONING_FAILED: '#dc2626',
}

const PLAN_COLOR: Record<string, string> = {
  STARTER:      '#64748b',
  PROFESSIONAL: '#3b82f6',
  ENTERPRISE:   '#7c3aed',
}

const STATUS_FILTERS: Array<TenantStatus | ''> = ['', 'ACTIVE', 'TRIAL', 'SUSPENDED', 'INACTIVE']
const PLANS: TenantPlan[] = ['STARTER', 'PROFESSIONAL', 'ENTERPRISE']

const EMPTY_FORM: CreateTenantRequest = {
  name: '', plan: 'STARTER', adminEmail: '',
  adminFirstName: '', adminLastName: '',
}

export default function PlatformDashboardPage() {
  const { user } = useAuth()

  const [stats,      setStats]      = useState<PlatformStats | null>(null)
  const [tenants,    setTenants]    = useState<TenantResponse[]>([])
  const [total,      setTotal]      = useState(0)
  const [page,       setPage]       = useState(0)
  const [filter,     setFilter]     = useState<TenantStatus | ''>('')
  const [search,     setSearch]     = useState('')
  const [loading,    setLoading]    = useState(true)
  const [showForm,   setShowForm]   = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [error,      setError]      = useState('')
  const [success,    setSuccess]    = useState('')
  const [form,       setForm]       = useState<CreateTenantRequest>(EMPTY_FORM)

  const loadStats = () =>
    getPlatformStats()
      .then(setStats)
      .catch(() => {/* stats optional */})

  const loadTenants = (p: number, s: TenantStatus | '', q: string) => {
    setLoading(true)
    getTenants({ page: p, size: 20, status: s || undefined, search: q || undefined })
      .then((res) => { setTenants(res.content); setTotal(res.totalElements) })
      .catch(() => setError('Could not load tenants. Is the HR CRM app running on port 8080?'))
      .finally(() => setLoading(false))
  }

  useEffect(() => {
    loadStats()
    loadTenants(0, '', '')
  }, [])

  // debounce search
  useEffect(() => {
    const t = setTimeout(() => { setPage(0); loadTenants(0, filter, search) }, 400)
    return () => clearTimeout(t)
  }, [search])

  const reload = () => { loadStats(); loadTenants(page, filter, search) }

  const handleFilterChange = (s: TenantStatus | '') => {
    setFilter(s); setPage(0); loadTenants(0, s, search)
  }

  const handlePageChange = (p: number) => {
    setPage(p); loadTenants(p, filter, search)
  }

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    setSubmitting(true); setError('')
    try {
      await createTenant(form)
      setSuccess(`Tenant "${form.name}" created.`)
      setTimeout(() => setSuccess(''), 4000)
      setForm(EMPTY_FORM); setShowForm(false)
      reload()
    } catch {
      setError('Failed to create tenant.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleAction = async (t: TenantResponse, action: 'activate' | 'suspend' | 'deactivate' | 'delete') => {
    const confirmMessages: Record<string, string> = {
      suspend:    `Suspend "${t.name}"? Their users will lose access immediately.`,
      deactivate: `Deactivate "${t.name}"? This marks them as inactive.`,
      delete:     `Permanently delete "${t.name}"? This cannot be undone.`,
    }
    if (action !== 'activate' && !confirm(confirmMessages[action])) return
    try {
      if (action === 'activate')   await activateTenant(t.id)
      if (action === 'suspend')    await suspendTenant(t.id)
      if (action === 'deactivate') await deactivateTenant(t.id)
      if (action === 'delete')     await deleteTenant(t.id)
      setSuccess(`Tenant "${t.name}" ${action}d.`)
      setTimeout(() => setSuccess(''), 3000)
      reload()
    } catch {
      setError(`Failed to ${action} tenant.`)
    }
  }

  const field = (key: keyof CreateTenantRequest, label: string, opts?: { type?: string; placeholder?: string }) => (
    <div>
      <label style={s.label}>{label} *</label>
      <input
        style={s.input}
        type={opts?.type ?? 'text'}
        required
        placeholder={opts?.placeholder}
        value={form[key] as string}
        onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
      />
    </div>
  )

  return (
    <div style={s.page}>
      {/* ── Header ────────────────────────────────────────────────── */}
      <div style={s.header}>
        <div>
          <h2 style={s.heading}>Platform Home</h2>
          <p style={s.welcome}>Welcome back, {user?.name}</p>
        </div>
        <button style={s.primaryBtn} onClick={() => { setShowForm(!showForm); setError('') }}>
          {showForm ? 'Cancel' : '+ New Tenant'}
        </button>
      </div>

      {/* ── Notifications ─────────────────────────────────────────── */}
      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {/* ── Stats ─────────────────────────────────────────────────── */}
      {stats && (
        <div style={s.statGrid}>
          <StatCard label="Total Tenants"   value={stats.totalTenants}        color="#3b82f6" />
          <StatCard label="Active"          value={stats.activeTenants}       color="#22c55e" />
          <StatCard label="Trial"           value={stats.totalTenants - stats.activeTenants - stats.suspendedTenants} color="#f59e0b" />
          <StatCard label="Suspended"       value={stats.suspendedTenants}    color="#ef4444" />
          <StatCard label="Total Users"     value={stats.totalUsers}          color="#8b5cf6" />
          <StatCard label="New This Month"  value={stats.newTenantsThisMonth} color="#06b6d4" />
        </div>
      )}

      {/* ── Create Tenant Form ────────────────────────────────────── */}
      {showForm && (
        <form style={s.form} onSubmit={handleCreate}>
          <h3 style={s.formTitle}>Create New Tenant</h3>
          <div style={s.formGrid}>
            <div style={s.formCol}>
              <p style={s.colLabel}>Tenant Details</p>
              {field('name', 'Company / Tenant Name', { placeholder: 'e.g. Ground Realtors' })}
              <div>
                <label style={s.label}>Plan *</label>
                <select style={s.input} value={form.plan}
                  onChange={(e) => setForm((f) => ({ ...f, plan: e.target.value as TenantPlan }))}>
                  {PLANS.map((p) => <option key={p} value={p}>{p}</option>)}
                </select>
              </div>
            </div>
            <div style={s.formCol}>
              <p style={s.colLabel}>Admin User</p>
              {field('adminFirstName', 'First Name')}
              {field('adminLastName',  'Last Name')}
              {field('adminEmail',     'Email',              { type: 'email', placeholder: 'admin@company.com' })}
              <p style={s.hint}>The admin gets an email invitation to choose their own password.</p>
            </div>
          </div>
          <div style={{ marginTop: 16 }}>
            <button style={s.primaryBtn} type="submit" disabled={submitting}>
              {submitting ? 'Creating…' : 'Create Tenant'}
            </button>
          </div>
        </form>
      )}

      {/* ── Filters ───────────────────────────────────────────────── */}
      <div style={s.toolbar}>
        <div style={s.chips}>
          {STATUS_FILTERS.map((f) => (
            <button key={f === '' ? 'all' : f}
              style={{ ...s.chip, ...(filter === f ? s.chipActive : {}) }}
              onClick={() => handleFilterChange(f)}>
              {f === '' ? `All (${total})` : f}
            </button>
          ))}
        </div>
        <input
          style={s.search}
          placeholder="Search tenants…"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
      </div>

      {/* ── Tenant Table ──────────────────────────────────────────── */}
      {loading ? (
        <p style={s.msg}>Loading…</p>
      ) : tenants.length === 0 ? (
        <div style={s.empty}>
          <p style={{ margin: 0, fontWeight: 600 }}>No tenants found</p>
          <p style={{ margin: '6px 0 0', fontSize: 13, color: '#94a3b8' }}>
            {search ? 'Try a different search.' : 'Click "+ New Tenant" to get started.'}
          </p>
        </div>
      ) : (
        <>
          <table style={s.table}>
            <thead>
              <tr>
                {['Tenant', 'Plan', 'Status', 'Admin Email', 'Users', 'Created', 'Actions'].map((h) => (
                  <th key={h} style={s.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {tenants.map((t) => (
                <tr key={t.id}>
                  <td style={s.td}>
                    <div style={{ fontWeight: 600, color: '#1e293b' }}>{t.name}</div>
                    <div style={{ fontSize: 11, color: '#94a3b8' }}>#{t.id}</div>
                  </td>
                  <td style={s.td}>
                    <span style={{ ...s.planBadge, color: PLAN_COLOR[t.plan], borderColor: PLAN_COLOR[t.plan] }}>
                      {t.plan}
                    </span>
                  </td>
                  <td style={s.td}>
                    <span style={{ color: STATUS_COLOR[t.status] ?? '#64748b', fontWeight: 600, fontSize: 13 }}>
                      ● {t.status}
                    </span>
                    {t.suspendedAt && (
                      <div style={{ fontSize: 11, color: '#94a3b8', marginTop: 2 }}>
                        since {new Date(t.suspendedAt).toLocaleDateString()}
                      </div>
                    )}
                  </td>
                  <td style={s.td}>{t.adminEmail}</td>
                  <td style={s.td}>{t.userCount}</td>
                  <td style={s.td}>{new Date(t.createdAt).toLocaleDateString()}</td>
                  <td style={{ ...s.td, whiteSpace: 'nowrap' }}>
                    <div style={s.actionGroup}>
                      {t.status !== 'ACTIVE' && (
                        <button style={s.activateBtn} onClick={() => handleAction(t, 'activate')} title="Activate">
                          Activate
                        </button>
                      )}
                      {t.status === 'ACTIVE' && (
                        <button style={s.suspendBtn} onClick={() => handleAction(t, 'suspend')} title="Suspend">
                          Suspend
                        </button>
                      )}
                      {t.status !== 'INACTIVE' && (
                        <button style={s.deactivateBtn} onClick={() => handleAction(t, 'deactivate')} title="Deactivate">
                          Deactivate
                        </button>
                      )}
                      <button style={s.deleteBtn} onClick={() => handleAction(t, 'delete')} title="Delete permanently">
                        Delete
                      </button>
                    </div>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>

          <div style={s.pagination}>
            <button style={s.pageBtn} disabled={page === 0} onClick={() => handlePageChange(page - 1)}>← Prev</button>
            <span style={{ fontSize: 13, color: '#64748b' }}>Page {page + 1} · {total} tenants</span>
            <button style={s.pageBtn} disabled={tenants.length < 20} onClick={() => handlePageChange(page + 1)}>Next →</button>
          </div>
        </>
      )}
    </div>
  )
}

function StatCard({ label, value, color }: { label: string; value: number; color: string }) {
  return (
    <div style={{ ...s.statCard, borderTop: `4px solid ${color}` }}>
      <div style={{ fontSize: 30, fontWeight: 700, color }}>{value}</div>
      <div style={{ fontSize: 12, color: '#64748b', marginTop: 4 }}>{label}</div>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  hint: { fontSize: 12, color: '#64748b', margin: '4px 0 0' },
  page:        { padding: '32px 40px' },
  header:      { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 24 },
  heading:     { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  welcome:     { margin: '4px 0 0', fontSize: 14, color: '#64748b' },
  statGrid:    { display: 'grid', gridTemplateColumns: 'repeat(6, 1fr)', gap: 14, marginBottom: 28 },
  statCard:    { background: '#fff', borderRadius: 10, padding: '18px 20px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  form:        { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:   { margin: '0 0 20px', fontSize: 17, fontWeight: 700, color: '#1e293b' },
  formGrid:    { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 32 },
  formCol:     {},
  colLabel:    { margin: '0 0 14px', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.8 },
  label:       { display: 'block', fontSize: 13, fontWeight: 500, color: '#374151', marginBottom: 4 },
  input:       { width: '100%', padding: '9px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, boxSizing: 'border-box', marginBottom: 12 },
  toolbar:     { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, gap: 16, flexWrap: 'wrap' },
  chips:       { display: 'flex', gap: 6, flexWrap: 'wrap' },
  chip:        { padding: '6px 14px', borderRadius: 20, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', fontSize: 12, fontWeight: 500 },
  chipActive:  { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
  search:      { padding: '8px 14px', border: '1px solid #d1d5db', borderRadius: 8, fontSize: 13, width: 220, outline: 'none' },
  table:       { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:          { textAlign: 'left', padding: '10px 16px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:          { padding: '13px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  planBadge:   { display: 'inline-block', fontSize: 11, fontWeight: 700, padding: '2px 8px', borderRadius: 4, border: '1px solid', letterSpacing: 0.5 },
  actionGroup: { display: 'flex', gap: 5, flexWrap: 'wrap' },
  primaryBtn:  { padding: '10px 20px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 14, fontWeight: 600, cursor: 'pointer' },
  activateBtn: { padding: '4px 9px', background: 'none', border: '1px solid #22c55e', color: '#22c55e', borderRadius: 4, fontSize: 11, fontWeight: 600, cursor: 'pointer' },
  suspendBtn:  { padding: '4px 9px', background: 'none', border: '1px solid #f59e0b', color: '#f59e0b', borderRadius: 4, fontSize: 11, fontWeight: 600, cursor: 'pointer' },
  deactivateBtn:{ padding: '4px 9px', background: 'none', border: '1px solid #94a3b8', color: '#94a3b8', borderRadius: 4, fontSize: 11, fontWeight: 600, cursor: 'pointer' },
  deleteBtn:   { padding: '4px 9px', background: 'none', border: '1px solid #ef4444', color: '#ef4444', borderRadius: 4, fontSize: 11, fontWeight: 600, cursor: 'pointer' },
  pagination:  { display: 'flex', alignItems: 'center', gap: 16, marginTop: 16, justifyContent: 'center' },
  pageBtn:     { padding: '6px 14px', border: '1px solid #d1d5db', borderRadius: 6, background: '#fff', cursor: 'pointer', fontSize: 13 },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 14 },
  errorBanner: { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 14 },
  empty:       { background: '#fff', borderRadius: 10, padding: '48px 24px', textAlign: 'center', color: '#64748b', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  msg:         { textAlign: 'center', color: '#64748b', padding: 40 },
}
