import { useEffect, useState } from 'react'
import QRCode from 'qrcode'
import { useAuth } from '../../../context/AuthContext'
import { useAccess } from '../../../auth/AccessContext'
import { apiError } from '../../../api/accountApi'
import { getPlans, type Plan } from '../../../api/publicApi'
import {
  cancelSubscription, choosePlan, day, downloadInvoice, getBillingOverview, getInvoices, money, reportPayment,
  getUsage, resumeSubscription, STATUS_LABEL, type BillingOverview, type InvoiceView, type UsageMeter,
} from '../../../api/billingApi'

/** The agency's billing: subscription, choosing a plan, paying by UPI, invoices. */
export default function BillingPage() {
  const { user } = useAuth()
  const { can } = useAccess()
  const canPay = can('BILLING_MANAGE')
  const isOwner = user?.role === 'TENANT_OWNER'
  const [overview, setOverview] = useState<BillingOverview | null>(null)
  const [invoices, setInvoices] = useState<InvoiceView[]>([])
  const [plans, setPlans] = useState<Plan[]>([])
  const [usage, setUsage] = useState<UsageMeter[]>([])
  const [cycle, setCycle] = useState<'MONTHLY' | 'ANNUAL'>('MONTHLY')
  const [error, setError] = useState('')
  const [busy, setBusy] = useState(false)

  const load = () => Promise.all([getBillingOverview(), getInvoices()])
    .then(([o, i]) => { setOverview(o); setInvoices(i) })
    .catch(e => setError(apiError(e, 'Could not load billing.')))
  useEffect(() => { load(); getUsage().then(setUsage).catch(() => setUsage([])); getPlans().then(setPlans).catch(() => setPlans([])) }, [])

  const act = async (fn: () => Promise<unknown>) => {
    setError(''); setBusy(true)
    try { await fn(); await load() } catch (e) { setError(apiError(e, 'That did not work.')) } finally { setBusy(false) }
  }

  if (!overview) return <div style={s.page}>{error ? <div style={s.error}>{error}</div> : <p style={s.muted}>Loading…</p>}</div>
  const sub = overview.subscription

  return (
    <div style={s.page}>
      <h2 style={s.heading}>Billing</h2>
      {error && <div style={s.error}>{error}</div>}
      {sub.message && <div style={sub.writable ? s.warn : s.error}>{sub.message}</div>}

      <div style={s.card}>
        <div style={{ display: 'flex', gap: 32, flexWrap: 'wrap' }}>
          <Item label="Plan" value={`${sub.planName}${sub.status === 'TRIAL' ? '' : ` (${sub.billingCycle.toLowerCase()})`}`} />
          <Item label="Status" value={STATUS_LABEL[sub.status]} />
          <Item label={sub.status === 'TRIAL' ? 'Trial ends' : 'Paid until'} value={day(sub.accessEndsAt)} />
          {sub.graceEndsAt && <Item label="Pay by" value={day(sub.graceEndsAt)} />}
        </div>
        {isOwner && (sub.status === 'CANCELLED'
          ? <button style={s.secondary} disabled={busy} onClick={() => act(resumeSubscription)}>Resume subscription</button>
          : ['TRIAL', 'ACTIVE', 'PAST_DUE', 'GRACE_PERIOD'].includes(sub.status) &&
            <button style={s.link} disabled={busy} onClick={() => {
              if (window.confirm('Cancel? You keep full access until ' + day(sub.accessEndsAt) + ', then the account becomes read-only.')) act(cancelSubscription)
            }}>Cancel subscription</button>)}
      </div>

      {usage.length > 0 && (
        <div style={s.card}>
          <strong>Usage</strong>
          {usage.filter(m => m.limit !== null || m.used > 0).map(m => (
            <div key={m.key} style={{ display: 'grid', gap: 4 }}>
              <div style={{ display: 'flex', justifyContent: 'space-between', fontSize: 14 }}>
                <span>{m.label}</span>
                <span style={{ color: m.warning ? '#b45309' : '#334155', fontWeight: m.warning ? 600 : 400 }}>
                  {m.used}{m.limit !== null ? ` of ${m.limit}` : ' (no limit)'}
                </span>
              </div>
              {m.limit !== null && (
                <div style={{ height: 6, background: '#e2e8f0', borderRadius: 3 }}>
                  <div style={{ width: `${Math.min(100, m.percent ?? 0)}%`, height: 6, borderRadius: 3,
                                background: (m.percent ?? 0) >= 100 ? '#dc2626' : m.warning ? '#f59e0b' : '#2563eb' }} />
                </div>
              )}
            </div>
          ))}
          {usage.some(m => m.warning) && <p style={s.muted}>You are close to a limit of your plan. Choose a bigger plan below to add more.</p>}
        </div>
      )}

      {overview.openInvoice && overview.instructions && (
        <PayInvoice overview={overview} canPay={canPay} busy={busy}
                    onReport={(ref, date) => act(() => reportPayment(overview.openInvoice!.id, ref, date))} />
      )}

      {canPay && (
        <div style={s.card}>
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center', flexWrap: 'wrap', gap: 8 }}>
            <strong>{sub.status === 'ACTIVE' ? 'Change or renew your plan' : 'Choose a plan'}</strong>
            <div>
              {(['MONTHLY', 'ANNUAL'] as const).map(c => (
                <button key={c} style={{ ...s.toggle, ...(cycle === c ? s.toggleOn : {}) }} onClick={() => setCycle(c)}>
                  {c === 'MONTHLY' ? 'Monthly' : 'Yearly'}
                </button>
              ))}
            </div>
          </div>
          <div style={s.grid}>
            {plans.filter(p => p.selfService).map(p => {
              const price = cycle === 'ANNUAL' ? (p.annualPrice ?? (p.monthlyPrice ?? 0) * 12) : p.monthlyPrice
              return (
                <div key={p.code} style={{ ...s.plan, ...(p.code === sub.planCode ? s.planCurrent : {}) }}>
                  <strong>{p.name}</strong>
                  <div style={{ fontSize: 20, fontWeight: 700, margin: '6px 0' }}>
                    {price == null ? 'Contact us' : money(p.currency, price)}
                    <span style={s.muted}> / {cycle === 'ANNUAL' ? 'year' : 'month'} + tax</span>
                  </div>
                  <ul style={{ margin: '4px 0 10px', paddingLeft: 18, fontSize: 13 }}>
                    {p.features.slice(0, 4).map(f => <li key={f}>{f}</li>)}
                  </ul>
                  <button style={s.primary} disabled={busy || price == null}
                          onClick={() => act(() => choosePlan(p.code, cycle))}>
                    {p.code === sub.planCode && sub.status === 'ACTIVE' ? 'Renew' : 'Choose'}
                  </button>
                </div>
              )
            })}
          </div>
          <p style={s.muted}>Choosing a plan issues an invoice; the new plan starts when the payment is confirmed.</p>
        </div>
      )}

      <div style={s.card}>
        <strong>Invoices</strong>
        {invoices.length === 0 && <p style={s.muted}>No invoices yet.</p>}
        {invoices.map(i => (
          <div key={i.id} style={s.row}>
            <div style={{ flex: 1 }}>
              <div><strong>{i.number}</strong> · {i.planName} · {money(i.currency, i.total)}</div>
              <div style={s.muted}>Issued {day(i.issuedAt)} · {i.status.replace('_', ' ').toLowerCase()}
                {i.paidAt ? ` on ${day(i.paidAt)}` : ''}</div>
            </div>
            <button style={s.secondary} onClick={() => downloadInvoice(i).catch(e => setError(apiError(e, 'Could not download.')))}>PDF</button>
          </div>
        ))}
      </div>
    </div>
  )
}

function PayInvoice({ overview, canPay, busy, onReport }: {
  overview: BillingOverview; canPay: boolean; busy: boolean; onReport: (reference: string, paidOn: string) => void
}) {
  const invoice = overview.openInvoice!
  const ins = overview.instructions!
  const [qr, setQr] = useState('')
  const [reference, setReference] = useState('')
  const [paidOn, setPaidOn] = useState(localToday)
  useEffect(() => {
    if (ins.showQr && ins.paymentLink) QRCode.toDataURL(ins.paymentLink, { width: 220, margin: 1 }).then(setQr).catch(() => setQr(''))
  }, [ins.paymentLink, ins.showQr])
  const pending = overview.pendingPayment

  return (
    <div style={{ ...s.card, borderColor: '#93c5fd' }}>
      <strong>Invoice {invoice.number}: {money(invoice.currency, invoice.total)} to pay</strong>
      <div style={s.muted}>
        {invoice.planName}, {invoice.billingCycle.toLowerCase()} · {money(invoice.currency, invoice.subtotal)}
        {invoice.discount > 0 ? ` − ${money(invoice.currency, invoice.discount)}` : ''}
        {invoice.taxName ? ` + ${invoice.taxName} ${invoice.taxRate}% ${money(invoice.currency, invoice.taxAmount)}` : ''}
        {invoice.dueAt ? ` · due ${day(invoice.dueAt)}` : ''}
      </div>
      {pending ? (
        <div style={{ ...s.warn, marginTop: 12 }}>
          We are checking your payment (transaction id {pending.reference}, reported {day(pending.submittedAt)}). You keep full
          access meanwhile and get an email once it is confirmed.
        </div>
      ) : (
        <div style={{ display: 'flex', gap: 24, flexWrap: 'wrap', marginTop: 12 }}>
          {qr && <img src={qr} alt="UPI QR code" width={220} height={220} style={{ border: '1px solid #e2e8f0', borderRadius: 8 }} />}
          <div style={{ flex: 1, minWidth: 240, display: 'grid', gap: 8, alignContent: 'start' }}>
            <div style={{ fontSize: 14 }}>{ins.note}</div>
            {ins.payee && <div style={{ fontSize: 14 }}>UPI id: <strong>{ins.payee}</strong>{ins.payeeName ? ` (${ins.payeeName})` : ''}</div>}
            {ins.paymentLink && <a href={ins.paymentLink} style={{ fontSize: 14 }}>Open in a UPI app</a>}
            {canPay && ins.paymentLink && (
              <form style={{ display: 'grid', gap: 8, marginTop: 8 }}
                    onSubmit={e => { e.preventDefault(); onReport(reference, paidOn) }}>
                <label style={s.label}>UPI transaction id (UTR, 12 digits)
                  <input style={s.input} value={reference} inputMode="numeric" required maxLength={20}
                         onChange={e => setReference(e.target.value)} placeholder="e.g. 412345678901" />
                </label>
                <label style={s.label}>Paid on
                  <input style={s.input} type="date" value={paidOn} required onChange={e => setPaidOn(e.target.value)} />
                </label>
                <button style={s.primary} disabled={busy}>I have paid</button>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  )
}

/** Today in the browser's own time zone, as yyyy-mm-dd. */
function localToday() {
  const d = new Date()
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`
}

function Item({ label, value }: { label: string; value: string }) {
  return <div><div style={s.label}>{label}</div><div style={{ fontWeight: 600, fontSize: 16 }}>{value}</div></div>
}

const s: Record<string, React.CSSProperties> = {
  page: { padding: 32, maxWidth: 1000 },
  heading: { margin: '0 0 16px', fontSize: 24, color: '#1e293b' },
  card: { background: '#fff', borderRadius: 10, padding: 20, border: '1px solid #e2e8f0', marginBottom: 16, display: 'grid', gap: 8 },
  grid: { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(220px, 1fr))', gap: 12, marginTop: 8 },
  plan: { border: '1px solid #e2e8f0', borderRadius: 8, padding: 14 },
  planCurrent: { borderColor: '#2563eb', background: '#eff6ff' },
  label: { fontSize: 12, color: '#64748b', display: 'grid', gap: 4 },
  muted: { fontSize: 13, color: '#64748b' },
  input: { padding: '9px 11px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, color: '#0f172a' },
  primary: { background: '#2563eb', color: '#fff', border: 'none', borderRadius: 6, padding: '9px 16px', fontWeight: 600, cursor: 'pointer', justifySelf: 'start' },
  secondary: { background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, padding: '6px 12px', cursor: 'pointer', justifySelf: 'start' },
  link: { background: 'none', border: 'none', color: '#b91c1c', cursor: 'pointer', padding: 0, justifySelf: 'start', fontSize: 13 },
  toggle: { background: '#fff', border: '1px solid #cbd5e1', padding: '5px 12px', cursor: 'pointer', fontSize: 13 },
  toggleOn: { background: '#1d4ed8', color: '#fff', borderColor: '#1d4ed8' },
  row: { display: 'flex', gap: 12, alignItems: 'center', padding: '10px 0', borderTop: '1px solid #f1f5f9' },
  error: { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '10px 12px', borderRadius: 6, fontSize: 14, marginBottom: 12 },
  warn: { background: '#fef3c7', border: '1px solid #fcd34d', color: '#92400e', padding: '10px 12px', borderRadius: 6, fontSize: 14, marginBottom: 12 },
}
