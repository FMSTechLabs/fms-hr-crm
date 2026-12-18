import { useEffect, useState } from 'react'
import { apiError } from '../../api/accountApi'
import {
  createPlan, listPlans, PLAN_FEATURES, planColor, updatePlan,
  type PlanDetails, type PlanFeature, type PlanRequest,
} from '../../api/plansApi'

const EMPTY: PlanRequest = {
  code: '', name: '', description: '', monthlyPrice: null, annualPrice: null, currency: 'INR', trialDays: 14,
  maxUsers: null, maxRecruiters: null, maxViewers: null, maxTeams: null, storageLimitMb: null,
  aiMinutesPerMonth: null, aiCallsPerMonth: null, supportLevel: 'STANDARD', selfService: true, highlighted: false,
  active: true, sortOrder: 50, featureFlags: ['CRM'], features: [],
}

const LIMITS: [keyof PlanRequest, string][] = [
  ['maxUsers', 'Users'], ['maxRecruiters', 'Team members'], ['maxViewers', 'Read-only seats'], ['maxTeams', 'Teams'],
  ['storageLimitMb', 'Storage (MB)'], ['aiMinutesPerMonth', 'AI minutes / month'], ['aiCallsPerMonth', 'AI calls / month'],
]

/** Plans, for platform staff: prices, trial, limits and features. Editing a plan does not change existing customers. */
export default function PlansPage() {
  const [plans, setPlans] = useState<PlanDetails[]>([])
  const [editing, setEditing] = useState<{ id: string | null; form: PlanRequest } | null>(null)
  const [error, setError] = useState('')

  const load = () => listPlans().then(setPlans).catch(e => setError(apiError(e, 'Could not load plans.')))
  useEffect(() => { load() }, [])

  const save = async () => {
    if (!editing) return
    setError('')
    try {
      if (editing.id) await updatePlan(editing.id, editing.form)
      else await createPlan(editing.form)
      setEditing(null)
      await load()
    } catch (e) {
      setError(apiError(e, 'Could not save the plan.'))
    }
  }

  return (
    <div style={{ padding: 32, maxWidth: 1100 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 8 }}>
        <h2 style={{ margin: 0, color: '#1e293b' }}>Plans</h2>
        <button style={primary} onClick={() => setEditing({ id: null, form: { ...EMPTY } })}>New plan</button>
      </div>
      <p style={{ color: '#64748b', fontSize: 14, marginTop: 0 }}>
        Changes show on the pricing page at once. Customers already on a plan keep their limits until their plan is changed.
      </p>
      {error && <div style={errorBox}>{error}</div>}
      {editing && <PlanForm value={editing.form} isNew={!editing.id} onChange={form => setEditing({ ...editing, form })}
                            onSave={save} onCancel={() => setEditing(null)} />}
      <div style={{ display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(300px, 1fr))', gap: 14 }}>
        {plans.map(p => (
          <div key={p.id} style={{ ...card, opacity: p.active ? 1 : 0.6, borderTop: `4px solid ${planColor(p.code)}` }}>
            <div style={{ display: 'flex', justifyContent: 'space-between' }}>
              <strong style={{ fontSize: 17 }}>{p.name}</strong>
              <code style={{ fontSize: 12, color: '#64748b' }}>{p.code}</code>
            </div>
            <div style={{ fontSize: 20, fontWeight: 700, margin: '6px 0' }}>
              {p.monthlyPrice == null ? 'Contact us' : `${p.currency} ${p.monthlyPrice.toLocaleString()} / month`}
            </div>
            <div style={muted}>
              {p.active ? 'Offered' : 'Not offered'} · {p.selfService ? 'sold online' : 'sold by us'} · {p.trialDays}-day trial
              {p.highlighted ? ' · highlighted' : ''}
            </div>
            <div style={{ fontSize: 13, marginTop: 8 }}>
              {LIMITS.map(([k, label]) => `${label}: ${(p as unknown as Record<string, number | null>)[k] ?? '∞'}`).join(' · ')}
            </div>
            <div style={{ ...muted, marginTop: 6 }}>Unlocks: {p.featureFlags.join(', ') || 'nothing'}</div>
            <button style={{ ...secondary, marginTop: 10 }}
                    onClick={() => { const { id, ...form } = p; setEditing({ id, form }) }}>Edit</button>
          </div>
        ))}
      </div>
    </div>
  )
}

function PlanForm({ value, isNew, onChange, onSave, onCancel }: {
  value: PlanRequest; isNew: boolean; onChange: (v: PlanRequest) => void; onSave: () => void; onCancel: () => void
}) {
  const num = (v: string) => (v.trim() === '' ? null : Number(v))
  const set = <K extends keyof PlanRequest>(k: K, v: PlanRequest[K]) => onChange({ ...value, [k]: v })
  const toggle = (f: PlanFeature) =>
    set('featureFlags', value.featureFlags.includes(f) ? value.featureFlags.filter(x => x !== f) : [...value.featureFlags, f])
  return (
    <div style={{ ...card, marginBottom: 20, display: 'grid', gap: 12 }}>
      <strong>{isNew ? 'New plan' : `Edit ${value.name}`}</strong>
      <div style={grid}>
        <Field label="Code (never changes)">
          <input style={input} value={value.code} disabled={!isNew} placeholder="GOLD"
                 onChange={e => set('code', e.target.value.toUpperCase().replace(/[^A-Z0-9_]/g, ''))} />
        </Field>
        <Field label="Name"><input style={input} value={value.name} onChange={e => set('name', e.target.value)} /></Field>
        <Field label="Currency"><input style={input} value={value.currency} maxLength={3}
                                       onChange={e => set('currency', e.target.value.toUpperCase())} /></Field>
        <Field label="Monthly price (blank: contact us)">
          <input style={input} type="number" min={0} value={value.monthlyPrice ?? ''} onChange={e => set('monthlyPrice', num(e.target.value))} />
        </Field>
        <Field label="Annual price">
          <input style={input} type="number" min={0} value={value.annualPrice ?? ''} onChange={e => set('annualPrice', num(e.target.value))} />
        </Field>
        <Field label="Trial days">
          <input style={input} type="number" min={0} max={365} value={value.trialDays} onChange={e => set('trialDays', Number(e.target.value))} />
        </Field>
        {LIMITS.map(([k, label]) => (
          <Field key={k} label={`${label} (blank: unlimited)`}>
            <input style={input} type="number" min={0} value={(value[k] as number | null) ?? ''}
                   onChange={e => onChange({ ...value, [k]: num(e.target.value) })} />
          </Field>
        ))}
        <Field label="Support">
          <select style={input} value={value.supportLevel} onChange={e => set('supportLevel', e.target.value as PlanRequest['supportLevel'])}>
            <option value="STANDARD">Standard</option><option value="PRIORITY">Priority</option><option value="DEDICATED">Dedicated</option>
          </select>
        </Field>
        <Field label="Order on pricing page">
          <input style={input} type="number" value={value.sortOrder} onChange={e => set('sortOrder', Number(e.target.value))} />
        </Field>
      </div>
      <Field label="Description">
        <input style={input} value={value.description ?? ''} onChange={e => set('description', e.target.value)} />
      </Field>
      <Field label="Selling points on the pricing page (one per line)">
        <textarea style={{ ...input, minHeight: 80 }} value={value.features.join('\n')}
                  onChange={e => set('features', e.target.value.split('\n').filter(l => l.trim() !== ''))} />
      </Field>
      <div style={{ display: 'flex', gap: 16, flexWrap: 'wrap', fontSize: 14 }}>
        {PLAN_FEATURES.map(f => (
          <label key={f.id}><input type="checkbox" checked={value.featureFlags.includes(f.id)} onChange={() => toggle(f.id)} /> {f.label}</label>
        ))}
      </div>
      <div style={{ display: 'flex', gap: 16, flexWrap: 'wrap', fontSize: 14 }}>
        <label><input type="checkbox" checked={value.active} onChange={e => set('active', e.target.checked)} /> Offered</label>
        <label><input type="checkbox" checked={value.selfService} onChange={e => set('selfService', e.target.checked)} /> Customers can buy it online</label>
        <label><input type="checkbox" checked={value.highlighted} onChange={e => set('highlighted', e.target.checked)} /> Highlight on pricing page</label>
      </div>
      <div style={{ display: 'flex', gap: 8 }}>
        <button style={primary} onClick={onSave}>Save</button>
        <button style={secondary} onClick={onCancel}>Cancel</button>
      </div>
    </div>
  )
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return <label style={{ display: 'grid', gap: 4, fontSize: 12, color: '#475569' }}>{label}{children}</label>
}

const card: React.CSSProperties = { background: '#fff', border: '1px solid #e2e8f0', borderRadius: 10, padding: 16 }
const grid: React.CSSProperties = { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(190px, 1fr))', gap: 10 }
const input: React.CSSProperties = { padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, fontFamily: 'inherit' }
const muted: React.CSSProperties = { fontSize: 13, color: '#64748b' }
const primary: React.CSSProperties = { background: '#2563eb', color: '#fff', border: 'none', borderRadius: 6, padding: '9px 16px', fontWeight: 600, cursor: 'pointer' }
const secondary: React.CSSProperties = { background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, padding: '7px 14px', cursor: 'pointer' }
const errorBox: React.CSSProperties = { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '8px 12px', borderRadius: 6, fontSize: 13, marginBottom: 12 }
