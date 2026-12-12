import { useEffect, useState } from 'react'
import {
  apiErrorMessage, createCostConfig, createProviderConfig, deleteCostConfig, deleteProviderConfig, estimateCost,
  getCostConfigs, getProviderConfigs, getProviderTypes, testProviderConfig, updateProviderConfig,
  type BillingRoundingMode, type CallerNumberPurpose, type CostBreakdown, type ProviderReadiness,
  type ProviderType, type ProviderTypeResponse, type TelephonyProvider, type VoiceCostConfiguration,
  type VoiceProviderConfig,
} from '../../../api/voiceApi'

const TELEPHONY: { value: TelephonyProvider; label: string }[] = [
  { value: 'PROVIDER_NATIVE', label: 'Provider’s own numbers' },
  { value: 'EXOTEL', label: 'Exotel' },
  { value: 'VOBIZ', label: 'Vobiz' },
  { value: 'KNOWLARITY', label: 'Knowlarity' },
  { value: 'PLIVO', label: 'Plivo' },
  { value: 'TWILIO', label: 'Twilio' },
  { value: 'OTHER', label: 'Other' },
]

const EMPTY_FORM = {
  name: '', providerType: 'MOCK' as ProviderType, telephonyProvider: '' as TelephonyProvider | '',
  credentialRef: '', webhookSecretRef: '', providerAgentId: '', fromNumber: '',
  callerNumberPurpose: '' as CallerNumberPurpose | '', maxConcurrentCalls: '5', enabled: true, defaultConfig: false,
}

export default function ProvidersPage() {
  const [types,    setTypes]    = useState<ProviderTypeResponse[]>([])
  const [configs,  setConfigs]  = useState<VoiceProviderConfig[]>([])
  const [loading,  setLoading]  = useState(true)
  const [error,    setError]    = useState('')
  const [success,  setSuccess]  = useState('')
  const [showForm, setShowForm] = useState(false)
  const [saving,   setSaving]   = useState(false)
  const [form,     setForm]     = useState(EMPTY_FORM)
  const [readiness, setReadiness] = useState<Record<string, ProviderReadiness>>({})
  const [pricingOpen, setPricingOpen] = useState<string | null>(null)

  const flash = (msg: string) => { setSuccess(msg); setError(''); setTimeout(() => setSuccess(''), 3000) }

  const load = () => {
    setLoading(true)
    Promise.all([getProviderTypes(), getProviderConfigs()])
      .then(([t, c]) => { setTypes(t); setConfigs(c) })
      .catch((e) => setError(apiErrorMessage(e, 'Could not load provider settings.')))
      .finally(() => setLoading(false))
  }

  useEffect(load, [])

  const typeInfo = (t: ProviderType) => types.find((x) => x.type === t)

  const handleCreate = async (e: React.FormEvent) => {
    e.preventDefault()
    setSaving(true)
    try {
      await createProviderConfig({
        name: form.name,
        providerType: form.providerType,
        telephonyProvider: form.telephonyProvider || undefined,
        credentialRef: form.credentialRef || undefined,
        webhookSecretRef: form.webhookSecretRef || undefined,
        providerAgentId: form.providerAgentId || undefined,
        fromNumber: form.fromNumber || undefined,
        callerNumberPurpose: form.callerNumberPurpose || undefined,
        maxConcurrentCalls: Number(form.maxConcurrentCalls) || undefined,
        enabled: form.enabled,
        defaultConfig: form.defaultConfig,
      })
      flash('Provider added.')
      setShowForm(false)
      setForm(EMPTY_FORM)
      load()
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to add provider.'))
    } finally {
      setSaving(false)
    }
  }

  const patch = async (c: VoiceProviderConfig, change: { enabled?: boolean; defaultConfig?: boolean }, msg: string) => {
    try {
      await updateProviderConfig(c.id, change)
      flash(msg)
      load()
    } catch (err) {
      setError(apiErrorMessage(err, 'Update failed.'))
    }
  }

  const handleDelete = async (c: VoiceProviderConfig) => {
    if (!confirm(`Remove provider "${c.name}"? Its pricing will be removed too.`)) return
    try {
      await deleteProviderConfig(c.id)
      flash('Provider removed.')
      load()
    } catch (err) {
      setError(apiErrorMessage(err, 'Failed to remove provider.'))
    }
  }

  const handleTest = async (c: VoiceProviderConfig) => {
    try {
      const r = await testProviderConfig(c.id)
      setReadiness((prev) => ({ ...prev, [c.id]: r }))
    } catch (err) {
      setError(apiErrorMessage(err, 'Check failed.'))
    }
  }

  const selectedType = typeInfo(form.providerType)

  return (
    <div style={s.page}>
      <div style={s.header}>
        <div>
          <div style={s.eyebrow}>AI Calling Centre</div>
          <h2 style={s.heading}>Providers &amp; Pricing</h2>
        </div>
        <button style={s.primaryBtn} onClick={() => setShowForm(!showForm)}>
          {showForm ? 'Cancel' : '+ Add Provider'}
        </button>
      </div>

      <div style={s.infoBanner}>
        <strong>Sandbox mode:</strong> calls go to a simulated provider and no real phone calls are made.
        API keys are never entered here. Add them as server environment variables starting with <code>VOICE_</code>,
        then type the variable name below.
      </div>

      {success && <div style={s.successBanner}>{success}</div>}
      {error   && <div style={s.errorBanner}>{error}</div>}

      {showForm && (
        <form style={s.form} onSubmit={handleCreate}>
          <h3 style={s.formTitle}>New provider account</h3>
          <div style={s.formGrid}>
            <Field label="Name *">
              <input style={s.input} required maxLength={120} value={form.name}
                     onChange={(e) => setForm((f) => ({ ...f, name: e.target.value }))} placeholder="e.g. Bolna – Hindi sales line" />
            </Field>
            <Field label="Provider *">
              <select style={s.input} value={form.providerType}
                      onChange={(e) => setForm((f) => ({ ...f, providerType: e.target.value as ProviderType }))}>
                {types.map((t) => (
                  <option key={t.type} value={t.type}>
                    {t.displayName}{t.status === 'PENDING' ? ' (integration pending)' : ''}
                  </option>
                ))}
              </select>
            </Field>
            {selectedType?.status === 'PENDING' && (
              <div style={{ gridColumn: '1 / -1', ...s.warnNote }}>{selectedType.statusNote}</div>
            )}
            <Field label="Telephony">
              <select style={s.input} value={form.telephonyProvider}
                      onChange={(e) => setForm((f) => ({ ...f, telephonyProvider: e.target.value as TelephonyProvider | '' }))}>
                <option value="">Not set</option>
                {TELEPHONY.map((t) => <option key={t.value} value={t.value}>{t.label}</option>)}
              </select>
            </Field>
            <Field label="Caller number (E.164)">
              <input style={s.input} value={form.fromNumber} placeholder="+91XXXXXXXXXX"
                     onChange={(e) => setForm((f) => ({ ...f, fromNumber: e.target.value }))} />
            </Field>
            <Field label="Caller number is registered for">
              <select style={s.input} value={form.callerNumberPurpose}
                      onChange={(e) => setForm((f) => ({ ...f, callerNumberPurpose: e.target.value as CallerNumberPurpose | '' }))}>
                <option value="">Not set</option>
                <option value="SERVICE">Service / follow-up calls (1600 series)</option>
                <option value="PROMOTIONAL">Promotional calls (140 series)</option>
              </select>
            </Field>
            <Field label="Provider agent / assistant ID">
              <input style={s.input} value={form.providerAgentId}
                     onChange={(e) => setForm((f) => ({ ...f, providerAgentId: e.target.value }))} />
            </Field>
            <Field label="API key variable name">
              <input style={s.input} value={form.credentialRef} placeholder="VOICE_BOLNA_API_KEY"
                     onChange={(e) => setForm((f) => ({ ...f, credentialRef: e.target.value.toUpperCase() }))} />
            </Field>
            <Field label="Webhook secret variable name">
              <input style={s.input} value={form.webhookSecretRef} placeholder="VOICE_BOLNA_WEBHOOK_SECRET"
                     onChange={(e) => setForm((f) => ({ ...f, webhookSecretRef: e.target.value.toUpperCase() }))} />
            </Field>
            <Field label="Max calls at the same time">
              <input style={s.input} type="number" min={1} max={500} value={form.maxConcurrentCalls}
                     onChange={(e) => setForm((f) => ({ ...f, maxConcurrentCalls: e.target.value }))} />
            </Field>
            <div style={{ display: 'flex', gap: 20, alignItems: 'center', paddingTop: 18 }}>
              <label style={s.check}>
                <input type="checkbox" checked={form.enabled} onChange={(e) => setForm((f) => ({ ...f, enabled: e.target.checked }))} /> Enabled
              </label>
              <label style={s.check}>
                <input type="checkbox" checked={form.defaultConfig} onChange={(e) => setForm((f) => ({ ...f, defaultConfig: e.target.checked }))} /> Use by default
              </label>
            </div>
          </div>
          <button style={{ ...s.primaryBtn, marginTop: 14 }} type="submit" disabled={saving}>
            {saving ? 'Saving…' : 'Add Provider'}
          </button>
        </form>
      )}

      <h3 style={s.sectionTitle}>Your provider accounts</h3>
      {loading ? <p style={s.msg}>Loading…</p> : configs.length === 0 ? (
        <div style={s.empty}>No providers yet. Add the <strong>Sandbox (mock)</strong> provider to try the calling centre without real calls.</div>
      ) : (
        <div style={s.list}>
          {configs.map((c) => {
            const r = readiness[c.id]
            return (
              <div key={c.id} style={s.card}>
                <div style={s.cardHead}>
                  <div>
                    <div style={s.cardTitle}>{c.name}</div>
                    <div style={s.cardSub}>{typeInfo(c.providerType)?.displayName ?? c.providerType}</div>
                  </div>
                  <div style={{ display: 'flex', gap: 6, flexWrap: 'wrap', justifyContent: 'flex-end' }}>
                    {c.defaultConfig && <Badge color="blue">Default</Badge>}
                    <Badge color={c.enabled ? 'green' : 'gray'}>{c.enabled ? 'Enabled' : 'Disabled'}</Badge>
                    <Badge color={c.integrationStatus === 'AVAILABLE' ? 'green' : 'amber'}>
                      {c.integrationStatus === 'AVAILABLE' ? 'Integration ready' : 'Integration pending'}
                    </Badge>
                  </div>
                </div>

                <div style={s.facts}>
                  <Fact label="Telephony" value={TELEPHONY.find((t) => t.value === c.telephonyProvider)?.label ?? 'Not set'} />
                  <Fact label="Caller number" value={c.fromNumber ?? 'Not set'} />
                  <Fact label="Registered for" value={c.callerNumberPurpose === 'SERVICE' ? 'Service (1600)' : c.callerNumberPurpose === 'PROMOTIONAL' ? 'Promotional (140)' : 'Not set'} />
                  <Fact label="API key" value={c.credentialRef ? `${c.credentialRef} ${c.credentialConfigured ? '✓ set' : '✗ not set on server'}` : 'Not set'} />
                  <Fact label="Webhook secret" value={c.webhookSecretRef ? `${c.webhookSecretRef} ${c.webhookSecretConfigured ? '✓ set' : '✗ not set on server'}` : 'Not set'} />
                  <Fact label="Max concurrent calls" value={String(c.maxConcurrentCalls)} />
                  {c.providerType !== 'MOCK' && <Fact label="Provider agent id" value={c.providerAgentId ?? 'Not set'} />}
                </div>
                {c.providerType !== 'MOCK' && c.webhookUrl && (
                  <div style={{ marginTop: 10, fontSize: 12, color: '#475569' }}>
                    <strong>Webhook URL</strong> (paste into the provider's agent settings):{' '}
                    <code style={{ background: '#f1f5f9', padding: '2px 6px', borderRadius: 4, wordBreak: 'break-all' }}>{c.webhookUrl}</code>
                  </div>
                )}

                {r && (
                  <div style={r.ready ? s.readyBox : s.notReadyBox}>
                    {r.ready ? 'Ready to place calls.' : (
                      <>
                        <strong>Not ready yet:</strong>
                        <ul style={{ margin: '6px 0 0', paddingLeft: 18 }}>{r.issues.map((i) => <li key={i}>{i}</li>)}</ul>
                      </>
                    )}
                  </div>
                )}

                <div style={s.actions}>
                  <button style={s.secondaryBtn} onClick={() => handleTest(c)}>Check setup</button>
                  <button style={s.secondaryBtn} onClick={() => patch(c, { enabled: !c.enabled }, c.enabled ? 'Provider disabled.' : 'Provider enabled.')}>
                    {c.enabled ? 'Disable' : 'Enable'}
                  </button>
                  {!c.defaultConfig && (
                    <button style={s.secondaryBtn} onClick={() => patch(c, { defaultConfig: true }, 'Default provider changed.')}>Make default</button>
                  )}
                  <button style={s.secondaryBtn} onClick={() => setPricingOpen(pricingOpen === c.id ? null : c.id)}>
                    {pricingOpen === c.id ? 'Hide pricing' : 'Pricing'}
                  </button>
                  <button style={s.deleteBtn} onClick={() => handleDelete(c)}>Remove</button>
                </div>

                {pricingOpen === c.id && <PricingPanel providerConfigId={c.id} onError={setError} onSuccess={flash} />}
              </div>
            )
          })}
        </div>
      )}

      <h3 style={s.sectionTitle}>Supported providers</h3>
      <div style={s.tableWrap}>
        <table style={s.table}>
          <thead>
            <tr>
              <th style={s.th}>Provider</th>
              <th style={s.th}>Status</th>
              <th style={s.th}>Notes</th>
              <th style={s.th}>Docs</th>
            </tr>
          </thead>
          <tbody>
            {types.map((t) => (
              <tr key={t.type}>
                <td style={s.td}><strong>{t.displayName}</strong></td>
                <td style={s.td}><Badge color={t.status === 'AVAILABLE' ? 'green' : 'amber'}>{t.status === 'AVAILABLE' ? 'Ready' : 'Pending'}</Badge></td>
                <td style={{ ...s.td, color: '#475569' }}>{t.statusNote}</td>
                <td style={s.td}>
                  {t.documentationUrls.slice(0, 1).map((u) => (
                    <a key={u} href={u} target="_blank" rel="noreferrer noopener" style={s.link}>Official docs</a>
                  ))}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  )
}

const EMPTY_PRICE = {
  effectiveFrom: new Date().toISOString().slice(0, 10), currency: 'INR',
  aiRatePerMinute: '', aiBillingIntervalSec: '60', telephonyRatePerInterval: '', telephonyBillingIntervalSec: '60',
  roundingMode: 'UP' as BillingRoundingMode, minimumBillableSec: '0', additionalChargePerCall: '0', taxPercent: '18',
}

function PricingPanel({ providerConfigId, onError, onSuccess }: {
  providerConfigId: string
  onError: (msg: string) => void
  onSuccess: (msg: string) => void
}) {
  const [rows,     setRows]     = useState<VoiceCostConfiguration[]>([])
  const [loading,  setLoading]  = useState(true)
  const [form,     setForm]     = useState(EMPTY_PRICE)
  const [seconds,  setSeconds]  = useState('30')
  const [estimate, setEstimate] = useState<CostBreakdown | null>(null)

  const load = () => {
    setLoading(true)
    getCostConfigs(providerConfigId)
      .then(setRows)
      .catch((e) => onError(apiErrorMessage(e, 'Could not load pricing.')))
      .finally(() => setLoading(false))
  }

  useEffect(load, [providerConfigId])

  const handleAdd = async (e: React.FormEvent) => {
    e.preventDefault()
    try {
      await createCostConfig({
        providerConfigId,
        effectiveFrom: form.effectiveFrom,
        currency: form.currency.toUpperCase(),
        aiRatePerMinute: Number(form.aiRatePerMinute),
        aiBillingIntervalSec: Number(form.aiBillingIntervalSec),
        telephonyRatePerInterval: Number(form.telephonyRatePerInterval),
        telephonyBillingIntervalSec: Number(form.telephonyBillingIntervalSec),
        roundingMode: form.roundingMode,
        minimumBillableSec: Number(form.minimumBillableSec),
        numberRentalMonthly: 0,
        additionalChargePerCall: Number(form.additionalChargePerCall),
        taxPercent: Number(form.taxPercent),
      })
      onSuccess('Pricing saved.')
      setForm(EMPTY_PRICE)
      load()
    } catch (err) {
      onError(apiErrorMessage(err, 'Failed to save pricing.'))
    }
  }

  const handleEstimate = async (row: VoiceCostConfiguration) => {
    try {
      setEstimate(await estimateCost(row.id, Number(seconds)))
    } catch (err) {
      onError(apiErrorMessage(err, 'Estimate failed.'))
    }
  }

  const set = (k: keyof typeof EMPTY_PRICE) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) =>
    setForm((f) => ({ ...f, [k]: e.target.value }))

  return (
    <div style={s.pricing}>
      {loading ? <p style={s.msg}>Loading pricing…</p> : rows.length === 0 ? (
        <p style={{ fontSize: 13, color: '#64748b', margin: '0 0 12px' }}>No pricing yet. Costs can’t be estimated until you add the provider’s rates.</p>
      ) : (
        <div style={{ marginBottom: 14 }}>
          {rows.map((r) => (
            <div key={r.id} style={s.priceRow}>
              <div style={{ fontSize: 13 }}>
                <strong>From {r.effectiveFrom}{r.effectiveTo ? ` to ${r.effectiveTo}` : ''}</strong>
                <div style={{ color: '#64748b', marginTop: 2 }}>
                  AI {r.currency} {r.aiRatePerMinute}/min, billed per {r.aiBillingIntervalSec}s ·
                  Telephony {r.currency} {r.telephonyRatePerInterval} per {r.telephonyBillingIntervalSec}s ·
                  Rounding {r.roundingMode.toLowerCase()} · Tax {r.taxPercent}%
                </div>
              </div>
              <div style={{ display: 'flex', gap: 6, alignItems: 'center' }}>
                <input style={{ ...s.input, width: 70 }} type="number" min={0} value={seconds} onChange={(e) => setSeconds(e.target.value)} aria-label="Call length in seconds" />
                <span style={{ fontSize: 12, color: '#64748b' }}>sec</span>
                <button style={s.secondaryBtn} onClick={() => handleEstimate(r)}>Estimate</button>
                <button style={s.deleteBtn} onClick={async () => {
                  if (!confirm('Delete this pricing entry?')) return
                  try { await deleteCostConfig(r.id); onSuccess('Pricing deleted.'); load() } catch (err) { onError(apiErrorMessage(err, 'Delete failed.')) }
                }}>Delete</button>
              </div>
            </div>
          ))}
          {estimate && (
            <div style={s.readyBox}>
              A {estimate.durationSeconds}-second call is billed as {estimate.aiBillableSeconds}s of AI time and {estimate.telephonyBillableSeconds}s of
              telephony: <strong>{estimate.currency} {Number(estimate.total).toFixed(2)}</strong> including {estimate.currency} {Number(estimate.tax).toFixed(2)} tax.
            </div>
          )}
        </div>
      )}

      <form onSubmit={handleAdd}>
        <div style={s.formTitleSmall}>Add pricing</div>
        <div style={s.priceGrid}>
          <Field label="Effective from *"><input style={s.input} type="date" required value={form.effectiveFrom} onChange={set('effectiveFrom')} /></Field>
          <Field label="Currency *"><input style={s.input} required maxLength={3} value={form.currency} onChange={set('currency')} /></Field>
          <Field label="AI rate per minute *"><input style={s.input} type="number" step="0.0001" min={0} required value={form.aiRatePerMinute} onChange={set('aiRatePerMinute')} /></Field>
          <Field label="AI billing interval (sec) *"><input style={s.input} type="number" min={1} required value={form.aiBillingIntervalSec} onChange={set('aiBillingIntervalSec')} /></Field>
          <Field label="Telephony rate per interval *"><input style={s.input} type="number" step="0.0001" min={0} required value={form.telephonyRatePerInterval} onChange={set('telephonyRatePerInterval')} /></Field>
          <Field label="Telephony interval (sec) *"><input style={s.input} type="number" min={1} required value={form.telephonyBillingIntervalSec} onChange={set('telephonyBillingIntervalSec')} /></Field>
          <Field label="Rounding">
            <select style={s.input} value={form.roundingMode} onChange={set('roundingMode')}>
              <option value="UP">Round up (any started interval billed)</option>
              <option value="NEAREST">Round to nearest interval</option>
              <option value="EXACT">Per second</option>
            </select>
          </Field>
          <Field label="Minimum billable (sec)"><input style={s.input} type="number" min={0} value={form.minimumBillableSec} onChange={set('minimumBillableSec')} /></Field>
          <Field label="Extra charge per call"><input style={s.input} type="number" step="0.0001" min={0} value={form.additionalChargePerCall} onChange={set('additionalChargePerCall')} /></Field>
          <Field label="Tax %"><input style={s.input} type="number" step="0.01" min={0} max={100} value={form.taxPercent} onChange={set('taxPercent')} /></Field>
        </div>
        <button style={{ ...s.primaryBtn, marginTop: 12 }} type="submit">Save pricing</button>
      </form>
    </div>
  )
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <div>
      <label style={s.label}>{label}</label>
      {children}
    </div>
  )
}

function Fact({ label, value }: { label: string; value: string }) {
  return (
    <div>
      <div style={{ fontSize: 11, color: '#94a3b8', fontWeight: 600, textTransform: 'uppercase', letterSpacing: 0.4 }}>{label}</div>
      <div style={{ fontSize: 13, color: '#334155', marginTop: 2, wordBreak: 'break-word' }}>{value}</div>
    </div>
  )
}

const BADGE_COLORS: Record<string, React.CSSProperties> = {
  green: { background: '#dcfce7', color: '#166534' },
  amber: { background: '#fef3c7', color: '#92400e' },
  blue:  { background: '#dbeafe', color: '#1e40af' },
  gray:  { background: '#f1f5f9', color: '#475569' },
}

function Badge({ color, children }: { color: keyof typeof BADGE_COLORS; children: React.ReactNode }) {
  return <span style={{ ...BADGE_COLORS[color], padding: '3px 8px', borderRadius: 999, fontSize: 11, fontWeight: 600, whiteSpace: 'nowrap' }}>{children}</span>
}

const s: Record<string, React.CSSProperties> = {
  page:         { padding: '32px 40px', maxWidth: 1200 },
  header:       { display: 'flex', justifyContent: 'space-between', alignItems: 'center', marginBottom: 16, gap: 12, flexWrap: 'wrap' },
  eyebrow:      { fontSize: 12, fontWeight: 600, color: '#3b82f6', textTransform: 'uppercase', letterSpacing: 0.6 },
  heading:      { margin: '2px 0 0', fontSize: 24, fontWeight: 700, color: '#1e293b' },
  sectionTitle: { margin: '28px 0 12px', fontSize: 16, fontWeight: 700, color: '#1e293b' },
  form:         { background: '#fff', borderRadius: 10, padding: 24, marginBottom: 8, boxShadow: '0 1px 8px rgba(0,0,0,0.08)' },
  formTitle:    { margin: '0 0 16px', fontSize: 16, fontWeight: 700 },
  formTitleSmall: { fontSize: 13, fontWeight: 700, color: '#1e293b', marginBottom: 10 },
  formGrid:     { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(240px, 1fr))', gap: 14 },
  priceGrid:    { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(180px, 1fr))', gap: 12 },
  label:        { display: 'block', fontSize: 12, fontWeight: 600, color: '#64748b', marginBottom: 4 },
  input:        { width: '100%', padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 13, boxSizing: 'border-box', background: '#fff' },
  check:        { fontSize: 13, color: '#334155', display: 'flex', gap: 6, alignItems: 'center' },
  primaryBtn:   { padding: '9px 18px', background: '#3b82f6', color: '#fff', border: 'none', borderRadius: 6, fontSize: 13, fontWeight: 600, cursor: 'pointer' },
  secondaryBtn: { padding: '6px 12px', background: '#fff', border: '1px solid #d1d5db', color: '#334155', borderRadius: 6, fontSize: 12, fontWeight: 600, cursor: 'pointer' },
  deleteBtn:    { padding: '6px 12px', background: 'none', border: '1px solid #fca5a5', color: '#b91c1c', borderRadius: 6, fontSize: 12, cursor: 'pointer' },
  list:         { display: 'flex', flexDirection: 'column', gap: 14 },
  card:         { background: '#fff', borderRadius: 10, padding: '18px 20px', boxShadow: '0 1px 6px rgba(0,0,0,0.06)' },
  cardHead:     { display: 'flex', justifyContent: 'space-between', alignItems: 'flex-start', gap: 12 },
  cardTitle:    { fontWeight: 700, fontSize: 16, color: '#1e293b' },
  cardSub:      { fontSize: 13, color: '#64748b', marginTop: 2 },
  facts:        { display: 'grid', gridTemplateColumns: 'repeat(auto-fit, minmax(200px, 1fr))', gap: 12, marginTop: 14 },
  actions:      { display: 'flex', gap: 8, flexWrap: 'wrap', marginTop: 14 },
  readyBox:     { background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '10px 14px', borderRadius: 8, marginTop: 12, fontSize: 13 },
  notReadyBox:  { background: '#fffbeb', border: '1px solid #fcd34d', color: '#92400e', padding: '10px 14px', borderRadius: 8, marginTop: 12, fontSize: 13 },
  warnNote:     { background: '#fffbeb', border: '1px solid #fcd34d', color: '#92400e', padding: '8px 12px', borderRadius: 6, fontSize: 12 },
  pricing:      { borderTop: '1px solid #e2e8f0', marginTop: 16, paddingTop: 16 },
  priceRow:     { display: 'flex', justifyContent: 'space-between', alignItems: 'center', gap: 12, flexWrap: 'wrap', padding: '10px 0', borderBottom: '1px solid #f1f5f9' },
  tableWrap:    { background: '#fff', borderRadius: 10, boxShadow: '0 1px 6px rgba(0,0,0,0.06)', overflowX: 'auto' },
  table:        { width: '100%', borderCollapse: 'collapse', fontSize: 13 },
  th:           { textAlign: 'left', padding: '10px 14px', fontSize: 12, color: '#64748b', borderBottom: '1px solid #e2e8f0', background: '#f8fafc' },
  td:           { padding: '10px 14px', borderBottom: '1px solid #f1f5f9', verticalAlign: 'top' },
  link:         { color: '#3b82f6', fontSize: 12 },
  infoBanner:   { background: '#eff6ff', border: '1px solid #bfdbfe', color: '#1e3a8a', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13, lineHeight: 1.5 },
  successBanner:{ background: '#f0fdf4', border: '1px solid #86efac', color: '#166534', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  errorBanner:  { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '12px 16px', borderRadius: 8, marginBottom: 14, fontSize: 13 },
  empty:        { background: '#fff', borderRadius: 10, padding: '40px', textAlign: 'center', color: '#64748b', fontSize: 14 },
  msg:          { textAlign: 'center', color: '#64748b', padding: 24 },
}
