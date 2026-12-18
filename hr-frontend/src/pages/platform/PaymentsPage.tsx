import { useEffect, useState } from 'react'
import { apiError } from '../../api/accountApi'
import {
  confirmPayment, day, downloadPlatformInvoice, getPlatformInvoices, getPlatformPayments, getPlatformSubscriptions,
  getUsageReport, money, rejectPayment, runDailyBilling, STATUS_LABEL, type UsageRow,
  type PlatformInvoiceView, type PlatformPaymentView, type PlatformSubscriptionView,
} from '../../api/billingApi'

type Tab = 'verify' | 'subscriptions' | 'invoices' | 'usage'

/** Platform billing: payments to verify against the bank statement, subscriptions, invoices. */
export default function PaymentsPage() {
  const [tab, setTab] = useState<Tab>('verify')
  const [payments, setPayments] = useState<PlatformPaymentView[]>([])
  const [subs, setSubs] = useState<PlatformSubscriptionView[]>([])
  const [invoices, setInvoices] = useState<PlatformInvoiceView[]>([])
  const [usage, setUsage] = useState<UsageRow[]>([])
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  const load = () => {
    setError('')
    const fail = (e: unknown) => setError(apiError(e, 'Could not load.'))
    if (tab === 'verify') getPlatformPayments().then(setPayments).catch(fail)
    if (tab === 'subscriptions') getPlatformSubscriptions().then(setSubs).catch(fail)
    if (tab === 'invoices') getPlatformInvoices().then(setInvoices).catch(fail)
    if (tab === 'usage') getUsageReport().then(setUsage).catch(fail)
  }
  useEffect(load, [tab]) // eslint-disable-line react-hooks/exhaustive-deps

  const act = async (fn: () => Promise<unknown>, done: string) => {
    setError(''); setNotice('')
    try { await fn(); setNotice(done); load() } catch (e) { setError(apiError(e, 'That did not work.')) }
  }

  return (
    <div style={{ padding: 32, maxWidth: 1100 }}>
      <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
        <h2 style={{ margin: 0, color: '#1e293b' }}>Billing</h2>
        <button style={secondary} onClick={() => act(runDailyBilling, 'Daily billing run done.')}>Run daily billing now</button>
      </div>
      <div style={{ display: 'flex', gap: 4, borderBottom: '1px solid #e2e8f0', margin: '16px 0' }}>
        {([['verify', 'Payments to verify'], ['subscriptions', 'Subscriptions'], ['invoices', 'Invoices'], ['usage', 'Usage']] as [Tab, string][]).map(([id, label]) => (
          <button key={id} onClick={() => setTab(id)}
                  style={{ background: 'none', border: 'none', padding: '10px 14px', cursor: 'pointer',
                           borderBottom: tab === id ? '2px solid #1d4ed8' : '2px solid transparent',
                           color: tab === id ? '#1d4ed8' : '#475569', fontWeight: tab === id ? 600 : 400 }}>{label}</button>
        ))}
      </div>
      {error && <div style={errorBox}>{error}</div>}
      {notice && <div style={okBox}>{notice}</div>}

      {tab === 'verify' && (
        <>
          <p style={muted}>Find each UPI transaction id in the bank statement for the same amount, then confirm it. Confirming
            activates the customer's plan and emails the paid invoice.</p>
          {payments.length === 0 && <p style={muted}>Nothing to verify.</p>}
          {payments.map(({ tenantName, payment: p }) => (
            <div key={p.id} style={card}>
              <div style={{ display: 'flex', justifyContent: 'space-between', flexWrap: 'wrap', gap: 8 }}>
                <div>
                  <strong>{money(p.currency, p.amount)}</strong> · {tenantName} · invoice {p.invoiceNumber}
                  <div style={muted}>UTR <strong style={{ color: '#0f172a', fontFamily: 'monospace' }}>{p.reference}</strong>
                    {' '}· paid on {day(p.paidOn)} · reported {day(p.submittedAt)} by {p.submittedBy}</div>
                </div>
                <div style={{ display: 'flex', gap: 8 }}>
                  <button style={{ ...secondary, background: '#16a34a', color: '#fff', border: 'none' }}
                          onClick={() => window.confirm(`Confirm ${money(p.currency, p.amount)} from ${tenantName}?`) &&
                            act(() => confirmPayment(p.id), 'Payment confirmed.')}>Confirm</button>
                  <button style={secondary} onClick={() => {
                    const reason = window.prompt('Why? The customer sees this.', 'No payment with this transaction id in our statement')
                    if (reason) act(() => rejectPayment(p.id, reason), 'Payment rejected.')
                  }}>Reject</button>
                </div>
              </div>
            </div>
          ))}
        </>
      )}

      {tab === 'subscriptions' && (
        <table style={{ width: '100%', borderCollapse: 'collapse', background: '#fff', fontSize: 14 }}>
          <thead><tr style={{ textAlign: 'left', color: '#64748b' }}>
            <th style={th}>Agency</th><th style={th}>Plan</th><th style={th}>Status</th><th style={th}>Access until</th><th style={th}>Pay by</th>
          </tr></thead>
          <tbody>
            {subs.map(({ tenantId, tenantName, subscription: s }) => (
              <tr key={tenantId} style={{ borderTop: '1px solid #f1f5f9' }}>
                <td style={td}>{tenantName}</td><td style={td}>{s.planName}</td>
                <td style={td}>{STATUS_LABEL[s.status]}</td><td style={td}>{day(s.accessEndsAt)}</td><td style={td}>{day(s.graceEndsAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}

      {tab === 'usage' && (
        <>
          <p style={muted}>{usage.length ? `Recorded ${day(usage[0].date)} by the daily billing run. ` : 'Nothing recorded yet: run daily billing. '}
            AI figures are for the calendar month so far.</p>
          <table style={{ width: '100%', borderCollapse: 'collapse', background: '#fff', fontSize: 14 }}>
            <thead><tr style={{ textAlign: 'left', color: '#64748b' }}>
              <th style={th}>Agency</th><th style={th}>Plan</th><th style={th}>Users</th><th style={th}>Teams</th>
              <th style={th}>AI minutes</th><th style={th}>AI calls</th>
            </tr></thead>
            <tbody>
              {usage.map(u => (
                <tr key={u.tenantId} style={{ borderTop: '1px solid #f1f5f9' }}>
                  <td style={td}>{u.tenantName}</td><td style={td}>{u.planCode ?? '–'}</td>
                  <td style={td}>{of(u.users, u.limits.maxUsers)}</td><td style={td}>{of(u.teams, u.limits.maxTeams)}</td>
                  <td style={td}>{of(u.aiMinutes, u.limits.aiMinutesPerMonth)}</td><td style={td}>{of(u.aiCalls, u.limits.aiCallsPerMonth)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </>
      )}

      {tab === 'invoices' && invoices.map(({ invoice: i, voidReason }) => (
        <div key={i.id} style={{ ...card, display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
          <div>
            <strong>{i.number}</strong> · {i.customerName} · {i.planName} · {money(i.currency, i.total)}
            <div style={muted}>{day(i.issuedAt)} · {i.status.replace('_', ' ').toLowerCase()}{voidReason ? ` (${voidReason})` : ''}</div>
          </div>
          <button style={secondary} onClick={() => downloadPlatformInvoice(i).catch(e => setError(apiError(e, 'Could not download.')))}>PDF</button>
        </div>
      ))}
    </div>
  )
}

const of = (used: number, limit: number | null) => (limit === null ? `${used}` : `${used} / ${limit}`)
const card: React.CSSProperties = { background: '#fff', border: '1px solid #e2e8f0', borderRadius: 10, padding: 14, marginBottom: 10 }
const muted: React.CSSProperties = { fontSize: 13, color: '#64748b' }
const th: React.CSSProperties = { padding: '10px 12px', fontWeight: 500 }
const td: React.CSSProperties = { padding: '10px 12px' }
const secondary: React.CSSProperties = { background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, padding: '7px 14px', cursor: 'pointer' }
const errorBox: React.CSSProperties = { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '8px 12px', borderRadius: 6, fontSize: 13, marginBottom: 12 }
const okBox: React.CSSProperties = { background: '#dcfce7', color: '#166534', padding: '8px 12px', borderRadius: 6, fontSize: 13, marginBottom: 12 }
