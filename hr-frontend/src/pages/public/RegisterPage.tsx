import { useEffect, useMemo, useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router-dom'
import PublicLayout from './PublicLayout'
import { publicStyles as p } from './publicStyles'
import {
  apiMessage, formatPrice, getPlans, getRegistration, register,
  type Plan, type RegistrationResponse,
} from '../../api/publicApi'

const COUNTRIES: Record<string, string> = {
  India: 'INR', 'United States': 'USD', 'United Kingdom': 'GBP', 'United Arab Emirates': 'AED', Australia: 'AUD',
  Canada: 'CAD', Singapore: 'SGD', Germany: 'EUR', France: 'EUR', Ireland: 'EUR', Netherlands: 'EUR',
  'Saudi Arabia': 'SAR', 'South Africa': 'ZAR', 'New Zealand': 'NZD',
}
const CURRENCIES = ['INR', 'USD', 'EUR', 'GBP', 'AED', 'AUD', 'CAD', 'SGD', 'SAR', 'ZAR', 'NZD']

function timeZones(): string[] {
  const intl = Intl as unknown as { supportedValuesOf?: (key: string) => string[] }
  return intl.supportedValuesOf ? intl.supportedValuesOf('timeZone') : ['UTC', 'Asia/Kolkata', 'Europe/London', 'America/New_York']
}

function newKey() {
  return typeof crypto !== 'undefined' && 'randomUUID' in crypto
    ? crypto.randomUUID()
    : `${Date.now().toString(36)}-${Math.random().toString(36).slice(2)}-${Math.random().toString(36).slice(2)}`
}

export default function RegisterPage() {
  const [params] = useSearchParams()
  const [plans, setPlans] = useState<Plan[]>([])
  const [registrationKey] = useState(newKey)   // one per form, so a second click is the same sign-up
  const zones = useMemo(timeZones, [])
  const [form, setForm] = useState({
    companyName: '', firstName: '', lastName: '', email: '', phone: '',
    country: 'India', timezone: Intl.DateTimeFormat().resolvedOptions().timeZone || 'UTC', currency: 'INR',
    plan: (params.get('plan') ?? '') as Plan['code'] | '', acceptTerms: false, website: '',
  })
  const [error, setError] = useState('')
  const [sending, setSending] = useState(false)
  const [result, setResult] = useState<RegistrationResponse | null>(null)

  useEffect(() => {
    getPlans().then(all => {
      const sellable = all.filter(pl => pl.selfService)
      setPlans(sellable)
      setForm(f => sellable.some(pl => pl.code === f.plan) ? f
        : { ...f, plan: (sellable.find(pl => pl.highlighted) ?? sellable[0])?.code ?? '' })
    }).catch(() => setError('Plans could not be loaded. Please refresh the page.'))
  }, [])

  // still being set up: look again every few seconds
  useEffect(() => {
    if (result?.status !== 'SETTING_UP') return
    const timer = setTimeout(() => getRegistration(registrationKey).then(setResult).catch(() => undefined), 3000)
    return () => clearTimeout(timer)
  }, [result, registrationKey])

  const set = (key: keyof typeof form) => (e: React.ChangeEvent<HTMLInputElement | HTMLSelectElement>) => {
    const value = e.target.type === 'checkbox' ? (e.target as HTMLInputElement).checked : e.target.value
    setForm(f => {
      const next = { ...f, [key]: value }
      if (key === 'country' && COUNTRIES[value as string]) next.currency = COUNTRIES[value as string]
      return next
    })
  }

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    if (!form.plan) return
    setError('')
    setSending(true)
    try {
      setResult(await register({ ...form, plan: form.plan, registrationKey }))
    } catch (err) {
      setError(apiMessage(err, 'Registration did not go through. Please try again.'))
    } finally {
      setSending(false)
    }
  }

  if (result) {
    return (
      <PublicLayout>
        <section style={{ ...p.section, maxWidth: 620 }}>
          <div style={p.card}>
            {result.status === 'SETTING_UP' && <>
              <h1 style={{ ...p.h2 }}>Setting up {result.companyName}…</h1>
              <p style={p.muted}>This takes a few seconds. You can keep this page open.</p>
            </>}
            {result.status === 'READY' && <>
              <h1 style={{ ...p.h2 }}>Check your email</h1>
              <p style={p.muted}>
                We sent an activation link to <strong>{result.email}</strong>. Open it to confirm your address and
                choose your password. Your {result.trialDays}-day free trial starts now.
              </p>
              <p style={p.muted}>No email after a few minutes? Check your spam folder.</p>
            </>}
            {result.status === 'DELAYED' && <>
              <h1 style={{ ...p.h2 }}>Almost there</h1>
              <p style={p.muted}>
                Setting up {result.companyName} is taking longer than usual. Our team has been told and will finish it;
                we will email <strong>{result.email}</strong> as soon as your account is ready. You don’t need to
                register again.
              </p>
            </>}
          </div>
        </section>
      </PublicLayout>
    )
  }

  const chosen = plans.find(pl => pl.code === form.plan)

  return (
    <PublicLayout>
      <section style={{ ...p.section, maxWidth: 620 }}>
        <h1 style={{ ...p.h2, fontSize: 30 }}>Register your agency</h1>
        <p style={p.muted}>
          Start a free trial. You will choose your password from the activation email.
          Already registered? <Link to="/login">Sign in</Link>.
        </p>
        {error && <div style={s.error}>{error}</div>}
        <form onSubmit={submit} style={{ ...p.card, display: 'grid', gap: 14 }}>
          <Field label="Plan">
            <select style={s.input} value={form.plan} onChange={set('plan')} required>
              {plans.map(pl => <option key={pl.code} value={pl.code}>{pl.name} · {formatPrice(pl)}{pl.monthlyPrice != null ? ' / month' : ''}</option>)}
            </select>
            {chosen && <span style={s.hint}>{chosen.description} <Link to="/pricing">Compare plans</Link></span>}
          </Field>
          <Field label="Company name">
            <input style={s.input} value={form.companyName} onChange={set('companyName')} maxLength={120} required autoFocus />
          </Field>
          <div style={s.row}>
            <Field label="First name">
              <input style={s.input} value={form.firstName} onChange={set('firstName')} maxLength={100} required autoComplete="given-name" />
            </Field>
            <Field label="Last name">
              <input style={s.input} value={form.lastName} onChange={set('lastName')} maxLength={100} required autoComplete="family-name" />
            </Field>
          </div>
          <Field label="Business email">
            <input style={s.input} type="email" value={form.email} onChange={set('email')} maxLength={255} required autoComplete="email" />
          </Field>
          <Field label="Mobile number">
            <input style={s.input} type="tel" value={form.phone} onChange={set('phone')} maxLength={30} required
                   pattern="[+0-9 ()\-]{6,30}" placeholder="+91 98765 43210" autoComplete="tel" />
          </Field>
          <div style={s.row}>
            <Field label="Country">
              <input style={s.input} list="countries" value={form.country} onChange={set('country')} maxLength={60} required autoComplete="country-name" />
              <datalist id="countries">{Object.keys(COUNTRIES).map(c => <option key={c} value={c} />)}</datalist>
            </Field>
            <Field label="Currency">
              <select style={s.input} value={form.currency} onChange={set('currency')}>
                {CURRENCIES.map(c => <option key={c}>{c}</option>)}
              </select>
            </Field>
          </div>
          <Field label="Time zone">
            <select style={s.input} value={form.timezone} onChange={set('timezone')}>
              {zones.map(z => <option key={z}>{z}</option>)}
            </select>
          </Field>
          {/* honeypot: hidden from people; bots that fill it in are ignored */}
          <div aria-hidden="true" style={{ position: 'absolute', left: -10000, width: 1, height: 1, overflow: 'hidden' }}>
            <label>Website <input tabIndex={-1} autoComplete="off" value={form.website} onChange={set('website')} /></label>
          </div>
          <label style={{ display: 'flex', gap: 8, alignItems: 'flex-start', fontSize: 14, color: '#334155' }}>
            <input type="checkbox" checked={form.acceptTerms} onChange={set('acceptTerms')} required style={{ marginTop: 3 }} />
            <span>I accept the <Link to="/terms" target="_blank">terms of service</Link> and the{' '}
              <Link to="/privacy" target="_blank">privacy policy</Link>.</span>
          </label>
          <button type="submit" style={{ ...p.primary, opacity: sending ? 0.7 : 1 }} disabled={sending || !form.plan}>
            {sending ? 'Setting up your agency…' : 'Create my agency'}
          </button>
        </form>
      </section>
    </PublicLayout>
  )
}

function Field({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <label style={{ display: 'grid', gap: 6, fontSize: 13, fontWeight: 500, color: '#374151', flex: 1, minWidth: 0 }}>
      {label}
      {children}
    </label>
  )
}

const s: Record<string, React.CSSProperties> = {
  input: { padding: '10px 12px', border: '1px solid #d1d5db', borderRadius: 6, fontSize: 14, width: '100%', boxSizing: 'border-box', fontWeight: 400 },
  row: { display: 'flex', gap: 12, flexWrap: 'wrap' },
  hint: { fontSize: 12, color: '#64748b', fontWeight: 400 },
  error: { background: '#fef2f2', border: '1px solid #fca5a5', color: '#b91c1c', padding: '10px 14px', borderRadius: 6, margin: '12px 0' },
}
