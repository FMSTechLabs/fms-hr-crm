import { useEffect, useState } from 'react'
import {
  getSubscriptions, updateSubscription, renewSubscription, cancelSubscription,
  type TenantResponse, type TenantPlan, type UpdateSubscriptionRequest,
} from '../../api/platformApi'

const PLAN_COLOR: Record<TenantPlan, string> = {
  STARTER:      '#64748b',
  PROFESSIONAL: '#3b82f6',
  ENTERPRISE:   '#7c3aed',
}
const PLANS: TenantPlan[] = ['STARTER', 'PROFESSIONAL', 'ENTERPRISE']

const PLAN_DEFAULTS: Record<TenantPlan, Omit<UpdateSubscriptionRequest, 'plan' | 'subscriptionExpiresAt'>> = {
  STARTER:      { maxRecruiters: 5,   maxViewers: 10,  storageLimitMb: 5120,   resumeUploadLimit: 500  },
  PROFESSIONAL: { maxRecruiters: 25,  maxViewers: 50,  storageLimitMb: 20480,  resumeUploadLimit: 2000 },
  ENTERPRISE:   { maxRecruiters: 100, maxViewers: 200, storageLimitMb: 102400, resumeUploadLimit: 10000 },
}

export default function SubscriptionsPage() {
  const [tenants,  setTenants]  = useState<TenantResponse[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [editing,  setEditing]  = useState<number | null>(null)
  const [form,     setForm]     = useState<UpdateSubscriptionRequest>({
    plan: 'STARTER', maxRecruiters: 5, maxViewers: 10, storageLimitMb: 5120, resumeUploadLimit: 500,
  })
  const [months,   setMonths]   = useState<Record<number, number>>({})

  const load = () => {
    setLoading(true)
    getSubscriptions()
      .then(setTenants)
      .catch(() => setError('Could not load subscriptions.'))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])

  const startEdit = (t: TenantResponse) => {
    setEditing(t.id)
    setForm({
      plan: t.plan,
      maxRecruiters: t.maxRecruiters ?? PLAN_DEFAULTS[t.plan].maxRecruiters,
      maxViewers: t.maxViewers ?? PLAN_DEFAULTS[t.plan].maxViewers,
      storageLimitMb: t.storageLimitMb ?? PLAN_DEFAULTS[t.plan].storageLimitMb,
      resumeUploadLimit: t.resumeUploadLimit ?? PLAN_DEFAULTS[t.plan].resumeUploadLimit,
      subscriptionExpiresAt: t.subscriptionExpiresAt,
    })
  }

  const handleSave = async (id: number) => {
    try {
      await updateSubscription(id, form)
      setSuccess('Subscription updated.')
      setTimeout(() => setSuccess(''), 3000)
      setEditing(null)
      load()
    } catch {
      setError('Failed to update subscription.')
    }
  }

  const handleRenew = async (id: number) => {
    const m = months[id] ?? 12
    try {
      await renewSubscription(id, m)
      setSuccess(`Renewed for ${m} month(s).`)
      setTimeout(() => setSuccess(''), 3000)
      load()
    } catch {
      setError('Failed to renew.')
    }
  }

  const handleCancel = async (t: TenantResponse) => {
    if (!confirm(`Cancel subscription for "${t.name}"?`)) return
    try {
      await cancelSubscription(t.id)
      setSuccess('Subscription cancelled.')
      setTimeout(() => setSuccess(''), 3000)
      load()
    } catch {
      setError('Failed to cancel subscription.')
    }
  }

  return (
    <div style={s.page}>
      <h2 style={s.heading}>Subscriptions</h2>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {loading ? <p style={s.msg}>Loading…</p> : (
        <div style={{ display: 'flex', flexDirection: 'column', gap: 16 }}>
          {tenants.map((t) => (
            <div key={t.id} style={s.card}>
              <div style={s.cardHeader}>
                <div>
                  <span style={s.tenantName}>{t.name}</span>
                  <span style={{ ...s.planBadge, color: PLAN_COLOR[t.plan], borderColor: PLAN_COLOR[t.plan] }}>{t.plan}</span>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  {editing !== t.id ? (
                    <>
                      <div style={{ display: 'flex', alignItems: 'center', gap: 6 }}>
                        <input
                          type="number"
                          min={1} max={36}
                          style={{ ...s.smallInput, width: 56 }}
                          value={months[t.id] ?? 12}
                          onChange={(e) => setMonths((m) => ({ ...m, [t.id]: Number(e.target.value) }))}
                          title="Months to renew"
                        />
                        <button style={s.renewBtn} onClick={() => handleRenew(t.id)}>Renew</button>
                      </div>
                      <button style={s.editBtn} onClick={() => startEdit(t)}>Edit Plan</button>
                      <button style={s.cancelBtn} onClick={() => handleCancel(t)}>Cancel</button>
                    </>
                  ) : (
                    <>
                      <button style={s.saveBtn} onClick={() => handleSave(t.id)}>Save</button>
                      <button style={s.ghostBtn} onClick={() => setEditing(null)}>Cancel</button>
                    </>
                  )}
                </div>
              </div>

              {editing === t.id ? (
                <div style={s.editGrid}>
                  <div>
                    <label style={s.label}>Plan</label>
                    <select
                      style={s.select}
                      value={form.plan}
                      onChange={(e) => {
                        const p = e.target.value as TenantPlan
                        setForm({ ...form, plan: p, ...PLAN_DEFAULTS[p] })
                      }}
                    >
                      {PLANS.map((p) => <option key={p} value={p}>{p}</option>)}
                    </select>
                  </div>
                  {[
                    ['Max Recruiters', 'maxRecruiters'],
                    ['Max Viewers',    'maxViewers'],
                    ['Storage (MB)',   'storageLimitMb'],
                    ['Resume Uploads', 'resumeUploadLimit'],
                  ].map(([label, key]) => (
                    <div key={key}>
                      <label style={s.label}>{label}</label>
                      <input
                        type="number"
                        style={s.smallInput}
                        value={(form as Record<string, unknown>)[key] as number}
                        onChange={(e) => setForm({ ...form, [key]: Number(e.target.value) })}
                      />
                    </div>
                  ))}
                  <div>
                    <label style={s.label}>Expires At</label>
                    <input
                      type="date"
                      style={s.smallInput}
                      value={form.subscriptionExpiresAt?.slice(0, 10) ?? ''}
                      onChange={(e) => setForm({ ...form, subscriptionExpiresAt: e.target.value })}
                    />
                  </div>
                </div>
              ) : (
                <div style={s.statsRow}>
                  <Stat label="Recruiters" value={`${t.maxRecruiters ?? '—'}`} />
                  <Stat label="Viewers"    value={`${t.maxViewers ?? '—'}`} />
                  <Stat label="Storage"    value={t.storageLimitMb ? `${(t.storageLimitMb / 1024).toFixed(0)} GB` : '—'} />
                  <Stat label="Resumes"    value={`${t.resumeUploadLimit ?? '—'}`} />
                  <Stat label="Expires"    value={t.subscriptionExpiresAt ? new Date(t.subscriptionExpiresAt).toLocaleDateString() : 'Never'} />
                  <Stat label="Users"      value={`${t.userCount}`} />
                </div>
              )}
            </div>
          ))}
          {tenants.length === 0 && <div style={s.empty}>No subscriptions found.</div>}
        </div>
      )}
    </div>
  )
}

function Stat({ label, value }: { label: string; value: string }) {
  return (
    <div style={{ textAlign: 'center' }}>
      <div style={{ fontSize: 16, fontWeight: 700, color: '#1e293b' }}>{value}</div>
      <div style={{ fontSize: 11, color: '#94a3b8', marginTop: 2 }}>{label}</div>
    </div>
  )
}

const s: Record<string, React.CSSProperties> = {
  page:        { padding: '32px 40px' },
  heading:     { margin: '0 0 24px', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  card:        { background: '#fff', borderRadius: 10, padding: '20px 24px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  cardHeader:  { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16 },
  tenantName:  { fontWeight: 700, fontSize: 16, color: '#1e293b', marginRight: 10 },
  planBadge:   { display: 'inline-block', fontSize: 11, fontWeight: 700, padding: '2px 8px', borderRadius: 4, border: '1px solid', letterSpacing: 0.5 },
  statsRow:    { display: 'flex', gap: 32, flexWrap: 'wrap' },
  editGrid:    { display: 'flex', gap: 16, flexWrap: 'wrap', alignItems: 'flex-end' },
  label:       { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  select:      { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13 },
  smallInput:  { padding: '7px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, width: 100 },
  renewBtn:    { padding: '6px 12px', background: '#22c55e', color: '#fff', border: 'none', borderRadius: 5, fontSize: 12, fontWeight: 600, cursor: 'pointer' },
  editBtn:     { padding: '6px 12px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 5, fontSize: 12, fontWeight: 600, cursor: 'pointer' },
  cancelBtn:   { padding: '6px 12px', background: 'none', border: '1px solid #ef4444', color: '#ef4444', borderRadius: 5, fontSize: 12, cursor: 'pointer' },
  saveBtn:     { padding: '6px 14px', background: '#22c55e', color: '#fff', border: 'none', borderRadius: 5, fontSize: 12, fontWeight: 600, cursor: 'pointer' },
  ghostBtn:    { padding: '6px 12px', background: 'none', border: '1px solid #d1d5db', borderRadius: 5, fontSize: 12, cursor: 'pointer', color: '#64748b' },
  successBanner: { background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 14 },
  errorBanner:   { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 16, fontSize: 14 },
  empty:         { background: '#fff', borderRadius: 10, padding: '48px 24px', textAlign: 'center', color: '#64748b' },
  msg:           { textAlign: 'center', color: '#64748b', padding: 40 },
}
