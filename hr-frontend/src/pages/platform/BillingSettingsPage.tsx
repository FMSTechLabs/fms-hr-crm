import { useEffect, useState } from 'react'
import { apiError } from '../../api/accountApi'
import { getBillingSettings, getTaxRules, saveBillingSettings, saveTaxRules, type BillingSettings, type TaxRule } from '../../api/billingApi'

/** Where customers pay (UPI), the grace policy, the seller on invoices, and tax by country. */
export default function BillingSettingsPage() {
  const [settings, setSettings] = useState<BillingSettings | null>(null)
  const [rules, setRules] = useState<TaxRule[]>([])
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')

  useEffect(() => {
    getBillingSettings().then(setSettings).catch(e => setError(apiError(e, 'Could not load settings.')))
    getTaxRules().then(setRules).catch(() => setRules([]))
  }, [])

  const save = async () => {
    if (!settings) return
    setError(''); setNotice('')
    try {
      setSettings(await saveBillingSettings(settings))
      setRules(await saveTaxRules(rules.filter(r => r.country.trim() !== '')))
      setNotice('Saved.')
    } catch (e) { setError(apiError(e, 'Could not save.')) }
  }

  if (!settings) return <div style={{ padding: 32 }}>{error || 'Loading…'}</div>
  const text = (k: keyof BillingSettings, label: string, hint?: string) => (
    <label style={field}>{label}
      <input style={input} value={(settings[k] as string | null) ?? ''} onChange={e => setSettings({ ...settings, [k]: e.target.value })} />
      {hint && <span style={muted}>{hint}</span>}
    </label>
  )
  const num = (k: keyof BillingSettings, label: string) => (
    <label style={field}>{label}
      <input style={input} type="number" min={0} value={settings[k] as number}
             onChange={e => setSettings({ ...settings, [k]: Number(e.target.value) })} />
    </label>
  )

  return (
    <div style={{ padding: 32, maxWidth: 900, display: 'grid', gap: 16 }}>
      <h2 style={{ margin: 0, color: '#1e293b' }}>Billing settings</h2>
      {error && <div style={{ color: '#b91c1c' }}>{error}</div>}
      {notice && <div style={{ color: '#166534' }}>{notice}</div>}
      <section style={card}>
        <strong>UPI payments</strong>
        <div style={grid}>
          {text('upiId', 'UPI id', 'Where customers pay, e.g. name@bank')}
          {text('payeeName', 'Payee name', 'Shown in the customer\'s UPI app')}
        </div>
        <label style={{ fontSize: 14 }}><input type="checkbox" checked={settings.qrEnabled}
          onChange={e => setSettings({ ...settings, qrEnabled: e.target.checked })} /> Show a QR code on the billing page</label>
      </section>
      <section style={card}>
        <strong>When a payment is late</strong>
        <div style={grid}>
          {num('graceDays', 'Grace days (full access after the trial or period ends)')}
          {num('expireAfterDays', 'Days read-only before the subscription ends')}
          {num('renewalNoticeDays', 'Days before the period ends to issue the renewal invoice')}
          {num('trialNoticeDays', 'Days before the trial ends to remind the customer')}
        </div>
      </section>
      <section style={card}>
        <strong>On invoices</strong>
        <div style={grid}>
          {text('invoicePrefix', 'Invoice number prefix')}
          {text('sellerName', 'Seller name')}
          {text('sellerTaxId', 'Seller tax id (GSTIN)')}
          {text('sellerAddress', 'Seller address')}
        </div>
      </section>
      <section style={card}>
        <strong>Tax by customer country</strong>
        <span style={muted}>Prices exclude tax. A country without a rule pays no tax. Use the country name customers enter at sign-up.</span>
        {rules.map((r, i) => (
          <div key={i} style={{ display: 'flex', gap: 8 }}>
            <input style={input} placeholder="Country" value={r.country} onChange={e => setRules(rules.map((x, j) => j === i ? { ...x, country: e.target.value } : x))} />
            <input style={input} placeholder="Tax name" value={r.taxName} onChange={e => setRules(rules.map((x, j) => j === i ? { ...x, taxName: e.target.value } : x))} />
            <input style={{ ...input, width: 90 }} type="number" step="0.01" placeholder="%" value={r.rate}
                   onChange={e => setRules(rules.map((x, j) => j === i ? { ...x, rate: Number(e.target.value) } : x))} />
            <button style={secondary} onClick={() => setRules(rules.filter((_, j) => j !== i))}>Remove</button>
          </div>
        ))}
        <button style={secondary} onClick={() => setRules([...rules, { country: '', taxName: '', rate: 0 }])}>Add a country</button>
      </section>
      <button style={primary} onClick={save}>Save</button>
    </div>
  )
}

const card: React.CSSProperties = { background: '#fff', border: '1px solid #e2e8f0', borderRadius: 10, padding: 16, display: 'grid', gap: 10 }
const grid: React.CSSProperties = { display: 'grid', gridTemplateColumns: 'repeat(auto-fill, minmax(260px, 1fr))', gap: 10 }
const field: React.CSSProperties = { display: 'grid', gap: 4, fontSize: 12, color: '#475569' }
const input: React.CSSProperties = { padding: '8px 10px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14 }
const muted: React.CSSProperties = { fontSize: 12, color: '#64748b' }
const primary: React.CSSProperties = { background: '#2563eb', color: '#fff', border: 'none', borderRadius: 6, padding: '10px 18px', fontWeight: 600, cursor: 'pointer', justifySelf: 'start' }
const secondary: React.CSSProperties = { background: '#fff', color: '#334155', border: '1px solid #cbd5e1', borderRadius: 6, padding: '7px 12px', cursor: 'pointer', justifySelf: 'start' }
