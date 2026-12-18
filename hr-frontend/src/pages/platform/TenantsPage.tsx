import { Fragment, useEffect, useState } from 'react'
import {
  getTenants, createTenant, suspendTenant, activateTenant,
  type TenantResponse, type TenantStatus, type TenantPlan, type CreateTenantRequest,
} from '../../api/platformApi'
import ProvisioningPanel from './ProvisioningPanel'

const STATUS_FILTERS: Array<TenantStatus | ''> = ['', 'ACTIVE', 'TRIAL', 'SUSPENDED', 'INACTIVE', 'PROVISIONING_FAILED']

const STATUS_COLOR: Record<TenantStatus, string> = {
  ACTIVE:    '#22c55e',
  SUSPENDED: '#ef4444',
  TRIAL:     '#f59e0b',
  INACTIVE:  '#64748b',
  PROVISIONING:        '#3b82f6',
  PROVISIONING_FAILED: '#dc2626',
}

const isProvisioning = (s: TenantStatus) => s === 'PROVISIONING' || s === 'PROVISIONING_FAILED'

const PLAN_COLOR: Record<TenantPlan, string> = {
  STARTER:      '#64748b',
  PROFESSIONAL: '#3b82f6',
  ENTERPRISE:   '#7c3aed',
}

const PLANS: TenantPlan[] = ['STARTER', 'PROFESSIONAL', 'ENTERPRISE']

const EMPTY_FORM: CreateTenantRequest = {
  name: '',
  plan: 'STARTER',
  adminEmail: '',
  adminFirstName: '',
  adminLastName: '',
}

export default function TenantsPage() {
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
  const [setupOpen,  setSetupOpen]  = useState<string | null>(null)

  const load = (p: number, s: TenantStatus | '', q: string) => {
    setLoading(true)
    setError('')
    getTenants({ page: p, size: 20, status: s || undefined, search: q || undefined })
      .then((res) => { setTenants(res.content); setTotal(res.totalElements) })
      .catch(() => setError('Could not load tenants — platform service not available.'))
      .finally(() => setLoading(false))
  }

  useEffect(() => { load(page, filter, search) }, [page, filter])

  // Debounce search
  useEffect(() => {
    const t = setTimeout(() => { setPage(0); load(0, filter, search) }, 400)
    return () => clearTimeout(t)
  }, [search])

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    setSubmitting(true)
    setError('')
    try {
      const created = await createTenant(form)
      setForm(EMPTY_FORM)
      setShowForm(false)
      if (created.status === 'PROVISIONING_FAILED') {
        setError(`Tenant "${created.name}" was created, but its setup failed. See why and retry below.`)
        setSetupOpen(created.id)
      } else {
        setSuccess(`Tenant "${form.name}" created successfully.`)
        setTimeout(() => setSuccess(''), 4000)
      }
      load(0, filter, search)
    } catch {
      setError('Failed to create tenant.')
    } finally {
      setSubmitting(false)
    }
  }

  const handleSuspend = async (tenant: TenantResponse) => {
    if (!confirm(`Suspend "${tenant.name}"? Their users will lose access immediately.`)) return
    try {
      await suspendTenant(tenant.id)
      load(page, filter, search)
    } catch {
      setError('Failed to suspend tenant.')
    }
  }

  const handleActivate = async (tenant: TenantResponse) => {
    try {
      await activateTenant(tenant.id)
      load(page, filter, search)
    } catch {
      setError('Failed to activate tenant.')
    }
  }

  const field = (key: keyof CreateTenantRequest, label: string, opts?: { type?: string; required?: boolean; placeholder?: string }) => (
    <div style={{ marginBottom: 14 }}>
      <label style={styles.label}>{label}{opts?.required !== false && ' *'}</label>
      <input
        style={styles.input}
        type={opts?.type ?? 'text'}
        required={opts?.required !== false}
        placeholder={opts?.placeholder}
        value={form[key] as string}
        onChange={(e) => setForm((f) => ({ ...f, [key]: e.target.value }))}
      />
    </div>
  )

  return (
    <div style={styles.page}>
      {/* Header */}
      <div style={styles.header}>
        <h2 style={styles.heading}>Tenant Management</h2>
        <button style={styles.primaryBtn} onClick={() => { setShowForm(!showForm); setError('') }}>
          {showForm ? 'Cancel' : '+ New Tenant'}
        </button>
      </div>

      {/* Notifications */}
      {success && <div style={styles.successBanner}>{success}</div>}
      {error   && <div style={styles.errorBanner}>{error}</div>}

      {/* Create form */}
      {showForm && (
        <form style={styles.form} onSubmit={handleCreate}>
          <h3 style={styles.formTitle}>Create New Tenant</h3>
          <div style={styles.formGrid}>
            <div>
              <p style={styles.formSection}>Tenant Details</p>
              {field('name', 'Company / Tenant Name', { placeholder: 'e.g. Ground Realtors' })}
              <div style={{ marginBottom: 14 }}>
                <label style={styles.label}>Plan *</label>
                <select
                  style={styles.input}
                  value={form.plan}
                  onChange={(e) => setForm((f) => ({ ...f, plan: e.target.value as TenantPlan }))}
                >
                  {PLANS.map((p) => (
                    <option key={p} value={p}>{p}</option>
                  ))}
                </select>
              </div>
            </div>
            <div>
              <p style={styles.formSection}>Admin User</p>
              {field('adminFirstName', 'First Name')}
              {field('adminLastName',  'Last Name')}
              {field('adminEmail',     'Email', { type: 'email', placeholder: 'admin@company.com' })}
              <p style={styles.hint}>The admin gets an email invitation to choose their own password.</p>
            </div>
          </div>
          <div style={{ marginTop: 8 }}>
            <button style={styles.primaryBtn} type="submit" disabled={submitting}>
              {submitting ? 'Creating…' : 'Create Tenant'}
            </button>
          </div>
        </form>
      )}

      {/* Filters */}
      <div style={styles.toolbar}>
        <div style={styles.filters}>
          {STATUS_FILTERS.map((s) => (
            <button
              key={s ?? 'all'}
              style={{ ...styles.filterBtn, ...(filter === s ? styles.filterActive : {}) }}
              onClick={() => { setFilter(s); setPage(0) }}
            >
              {s === '' ? 'All' : s}
            </button>
          ))}
        </div>
        <input
          style={styles.search}
          type="text"
          placeholder="Search tenants…"
          value={search}
          onChange={(e) => setSearch(e.target.value)}
        />
      </div>

      {/* Table */}
      {loading ? (
        <p style={styles.msg}>Loading…</p>
      ) : tenants.length === 0 ? (
        <div style={styles.empty}>
          <p style={{ margin: 0, fontSize: 15, fontWeight: 500 }}>No tenants found</p>
          <p style={{ margin: '6px 0 0', fontSize: 13, color: '#94a3b8' }}>
            {search ? 'Try a different search term.' : 'Create your first tenant to get started.'}
          </p>
        </div>
      ) : (
        <>
          <table style={styles.table}>
            <thead>
              <tr>
                {['Tenant', 'Plan', 'Status', 'Admin', 'Users', 'Created', ''].map((h) => (
                  <th key={h} style={styles.th}>{h}</th>
                ))}
              </tr>
            </thead>
            <tbody>
              {tenants.map((t) => (
                <Fragment key={t.id}>
                <tr>
                  <td style={styles.td}>
                    <div style={{ fontWeight: 600, color: '#1e293b' }}>{t.name}</div>
                    <div style={{ fontSize: 12, color: '#94a3b8' }}>#{t.id}</div>
                  </td>
                  <td style={styles.td}>
                    <span style={{ ...styles.planBadge, color: PLAN_COLOR[t.plan], borderColor: PLAN_COLOR[t.plan] }}>
                      {t.plan}
                    </span>
                  </td>
                  <td style={styles.td}>
                    <span style={{ color: STATUS_COLOR[t.status], fontWeight: 600, fontSize: 13 }}>
                      ● {t.status}
                    </span>
                    {t.suspendedAt && (
                      <div style={{ fontSize: 11, color: '#94a3b8', marginTop: 2 }}>
                        since {new Date(t.suspendedAt).toLocaleDateString()}
                      </div>
                    )}
                  </td>
                  <td style={styles.td}>{t.adminEmail}</td>
                  <td style={styles.td}>{t.userCount}</td>
                  <td style={styles.td}>{new Date(t.createdAt).toLocaleDateString()}</td>
                  <td style={{ ...styles.td, whiteSpace: 'nowrap' }}>
                    {isProvisioning(t.status) ? (
                      <button style={styles.setupBtn} onClick={() => setSetupOpen(setupOpen === t.id ? null : t.id)}>
                        {setupOpen === t.id ? 'Hide setup' : 'Setup'}
                      </button>
                    ) : t.status === 'SUSPENDED' ? (
                      <button style={styles.activateBtn} onClick={() => handleActivate(t)}>
                        Activate
                      </button>
                    ) : (
                      <button style={styles.suspendBtn} onClick={() => handleSuspend(t)}>
                        Suspend
                      </button>
                    )}
                  </td>
                </tr>
                {setupOpen === t.id && (
                  <tr>
                    <td colSpan={7} style={styles.td}>
                      <ProvisioningPanel tenantId={t.id} onChanged={() => load(page, filter, search)} />
                    </td>
                  </tr>
                )}
                </Fragment>
              ))}
            </tbody>
          </table>

          <div style={styles.pagination}>
            <button disabled={page === 0} style={styles.pageBtn} onClick={() => setPage(page - 1)}>
              ← Prev
            </button>
            <span style={{ fontSize: 13, color: '#64748b' }}>
              Page {page + 1} · {total} tenant{total !== 1 ? 's' : ''}
            </span>
            <button disabled={tenants.length < 20} style={styles.pageBtn} onClick={() => setPage(page + 1)}>
              Next →
            </button>
          </div>
        </>
      )}
    </div>
  )
}

const styles: Record<string, React.CSSProperties> = {
  hint: { fontSize: 12, color: '#64748b', margin: '4px 0 0' },
  page:          { padding: '32px 40px' },
  header:        { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 20 },
  heading:       { margin: 0, fontSize: 24, fontWeight: 700, color: '#1e293b' },
  toolbar:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, gap: 16 },
  filters:       { display: 'flex', gap: 8 },
  filterBtn:     { padding: '6px 16px', borderRadius: 20, border: '1px solid #d1d5db', background: '#fff', cursor: 'pointer', fontSize: 13, fontWeight: 500 },
  filterActive:  { background: '#3b82f6', color: '#fff', borderColor: '#3b82f6' },
  search:        { padding: '8px 14px', border: '1px solid #d1d5db', borderRadius: 8, fontSize: 14, width: 220, outline: 'none' },
  form:          { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 24, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:     { margin: '0 0 20px', fontSize: 17, fontWeight: 700, color: '#1e293b' },
  formGrid:      { display: 'grid', gridTemplateColumns: '1fr 1fr', gap: 32 },
  formSection:   { margin: '0 0 12px', fontSize: 12, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.8 },
  label:         { display: 'block', fontSize: 13, fontWeight: 500, color: '#374151', marginBottom: 4 },
  input:         { width: '100%', padding: '9px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, boxSizing: 'border-box' },
  primaryBtn:    { padding: '10px 20px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 14, fontWeight: 600, cursor: 'pointer' },
  suspendBtn:    { padding: '5px 12px', background: 'none', border: '1px solid #ef4444', color: '#ef4444', borderRadius: 4, fontSize: 12, fontWeight: 600, cursor: 'pointer' },
  setupBtn:      { padding: '5px 12px', background: 'none', border: '1px solid #3b82f6', color: '#3b82f6', borderRadius: 4, fontSize: 12, fontWeight: 600, cursor: 'pointer' },
  activateBtn:   { padding: '5px 12px', background: 'none', border: '1px solid #22c55e', color: '#22c55e', borderRadius: 4, fontSize: 12, fontWeight: 600, cursor: 'pointer' },
  table:         { width: '100%', borderCollapse: 'collapse', background: '#fff', borderRadius: 10, overflow: 'hidden', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  th:            { textAlign: 'left', padding: '10px 16px', background: '#f8fafc', fontSize: 11, fontWeight: 700, color: '#64748b', textTransform: 'uppercase', letterSpacing: 0.5 },
  td:            { padding: '13px 16px', borderTop: '1px solid #f1f5f9', fontSize: 14, color: '#374151' },
  planBadge:     { display: 'inline-block', fontSize: 11, fontWeight: 700, padding: '2px 8px', borderRadius: 4, border: '1px solid', letterSpacing: 0.5 },
  pagination:    { display: 'flex', alignItems: 'center', gap: 16, marginTop: 16, justifyContent: 'center' },
  pageBtn:       { padding: '6px 14px', border: '1px solid #d1d5db', borderRadius: 6, background: '#fff', cursor: 'pointer', fontSize: 13 },
  successBanner: { background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 14 },
  errorBanner:   { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 14 },
  empty:         { background: '#fff', borderRadius: 10, padding: '48px 24px', textAlign: 'center', color: '#64748b', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  msg:           { textAlign: 'center', color: '#64748b', padding: 40 },
}
